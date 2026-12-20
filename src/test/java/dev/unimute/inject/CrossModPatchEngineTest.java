package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 三组夹具在<b>注入引擎</b>这一层跑一遍：解析 → 归位 → 跨模组判据 → 改写。
 *
 * <p>为什么还有这一份、而不是只留 {@code host/CrossModPatchWiringTest}：那一份走装配层（
 * {@code InjectionWiring.apply}），在 CI 上跑；本机只允许 {@code javac} + JUnit 直跑，而装配层会在注入前
 * 读内置钩子的字节自证，本地 harness 编不出那一包（{@code net/minecraftforge/**} 垫片在本地 classpath 上
 * 缺依赖）。两份夹具用的是<b>同一条判据</b>（引擎里那一次 {@code CrossModPatch.decide}），
 * 区别只在入口：这一份能离线复算，那一份证明装配层把事实与拒绝接上了。
 */
class CrossModPatchEngineTest {

    private static final String TARGET_INTERNAL = "com/example/owner/Widget";
    private static final String HOST_INTERNAL = "net/minecraft/client/MinecraftClient";

    private static final String FIRST_MIXIN = "com.example.first.FirstMixin";
    private static final String SECOND_MIXIN = "com.example.second.SecondMixin";
    private static final String ACCESSOR_MIXIN = "com.example.first.AccessorMixin";

    private static CrossModPatch.Facts facts() {
        return new CrossModPatch.Facts(
                Map.of(TARGET_INTERNAL, "owner"),
                Map.of(FIRST_MIXIN, "first", SECOND_MIXIN, "second", ACCESSOR_MIXIN, "first"),
                Map.of("owner", "Owner Mod", "first", "First Mod", "second", "Second Mod"));
    }

    private static InjectionEngine.Outcome run(InjectionEngine.MixinSource... mixins) {
        return InjectionEngine.applyPerSourceWithChoices(
                List.of(mixins),
                new InjectionEngine.Targets(Map.of(HOST_INTERNAL, hostClass()), Map.of(TARGET_INTERNAL, widgetClass()))
                        .withModClassSink(true)
                        .withCrossModFacts(facts()),
                false, Map.of());
    }

    private static InjectionEngine.MixinSource source(String className, byte[] bytes) {
        return new InjectionEngine.MixinSource(className, bytes, 0, true, InjectionEngine.Ordering.unknown());
    }

    @Test
    void anExtensionAloneIsAppliedAndLedgered() {
        InjectionEngine.Outcome outcome = run(source(ACCESSOR_MIXIN,
                MixinFixture.of(ACCESSOR_MIXIN).targets(TARGET_INTERNAL)
                        .handler("getValue", "()I", MixinFixture.ACCESSOR, elements -> elements.value("value"))
                        .build()));

        assertTrue(outcome.crossModRefusal().isEmpty(), "只加成员不是冲突（R1）");
        assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "加成员要真的落地: " + outcome.ledger());
        assertTrue(outcome.crossModLines().get(0).contains("r1-extend=1"), outcome.crossModLines().toString());
        assertTrue(outcome.crossModLines().stream().noneMatch(line -> line.contains("照常加载")),
                "只有一家改的时候不该有通知行: " + outcome.crossModLines());
    }

    @Test
    void twoModsOnTheSameLandingAreRefusedBeforeAnyByteIsWritten() {
        InjectionEngine.Outcome outcome = run(
                source(FIRST_MIXIN, MixinFixture.of(FIRST_MIXIN).targets(TARGET_INTERNAL)
                        .handler("onReturn", "()V", MixinFixture.INJECT,
                                elements -> elements.selectors("tick()V").at("RETURN"))
                        .build()),
                source(SECOND_MIXIN, MixinFixture.of(SECOND_MIXIN).targets(TARGET_INTERNAL)
                        .handler("tick", "()V", MixinFixture.OVERWRITE, elements -> { })
                        .build()));

        CrossModPatch.Refusal refusal = outcome.crossModRefusal().orElseThrow(
                () -> new AssertionError("同落点两家改必须拒绝并停止: " + outcome.ledger()));
        assertEquals(dev.unimute.failure.Refusals.CROSS_MOD_PATCH_COLLISION, refusal.code(),
                "拒绝码是登记过的那一枚: " + refusal.why());
        assertEquals(0, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "判在变换之前，所以一条 APPLIED 都产不出来: " + outcome.ledger());
        assertTrue(outcome.transformedClasses().isEmpty(), "被拒的那一轮不许交出任何字节");
        assertEquals(2, outcome.of(InjectionEngine.Status.REFUSED).size(),
                "两方各落一条拒绝行: " + outcome.ledger());
        outcome.of(InjectionEngine.Status.REFUSED).forEach(entry ->
                assertTrue(entry.detail().contains("来源1=") && entry.detail().contains("来源2="),
                        "每条拒绝都带同一份可重算见证: " + entry.detail()));
        assertTrue(outcome.crossModLines().get(0).contains("r3-collision=1"), outcome.crossModLines().toString());
        assertTrue(refusal.why().contains("First Mod") && refusal.why().contains("Second Mod"),
                "玩家那一行点名两个模组的可读名: " + refusal.why());
    }

    @Test
    void twoModsOnDifferentLandingsAreBothAppliedWithOneNotice() {
        InjectionEngine.Outcome outcome = run(
                source(FIRST_MIXIN, MixinFixture.of(FIRST_MIXIN).targets(TARGET_INTERNAL)
                        .handler("onTick", "()V", MixinFixture.INJECT,
                                elements -> elements.selectors("tick()V").at("RETURN"))
                        .build()),
                source(SECOND_MIXIN, MixinFixture.of(SECOND_MIXIN).targets(TARGET_INTERNAL)
                        .handler("onSpin", "()V", MixinFixture.INJECT,
                                elements -> elements.selectors("spin()V").at("HEAD"))
                        .build()));

        assertTrue(outcome.crossModRefusal().isEmpty(), "落点不同不是冲突（R4）: " + outcome.ledger());
        assertEquals(2, outcome.of(InjectionEngine.Status.APPLIED).size(),
                "两处不同的落点都要落地: " + outcome.ledger());
        List<String> notices = outcome.crossModLines().stream()
                .filter(line -> line.contains("照常加载")).toList();
        assertEquals(1, notices.size(), "同一个宿主只许一条通知行: " + outcome.crossModLines());
        String notice = notices.get(0);
        assertTrue(notice.contains("First Mod") && notice.contains("Second Mod") && notice.contains("Owner Mod"),
                "通知行要点名两个模组与被改的那个模组: " + notice);
        assertTrue(notice.contains("Widget.tick") && notice.contains("Widget.spin"),
                "改的是哪些成员要说清: " + notice);
        assertFalse(outcome.ledger().stream()
                        .anyMatch(entry -> dev.unimute.failure.Refusals.CROSS_MOD_PATCH_COLLISION.equals(entry.code())),
                "R4 不许带拒绝码");
    }

    @Test
    void aLandingOnAHostClassIsNotJudgedHere() {
        InjectionEngine.Outcome outcome = run(
                source(FIRST_MIXIN, MixinFixture.of(FIRST_MIXIN).targets(HOST_INTERNAL)
                        .handler("onTick", "()V", MixinFixture.INJECT,
                                elements -> elements.selectors("tick()V").at("RETURN"))
                        .build()),
                source(SECOND_MIXIN, MixinFixture.of(SECOND_MIXIN).targets(HOST_INTERNAL)
                        .handler("onTickAgain", "()V", MixinFixture.INJECT,
                                elements -> elements.selectors("tick()V").at("RETURN"))
                        .build()));

        assertTrue(outcome.crossModRefusal().isEmpty(),
                "原版的同一个成员被两家注入不是冲突（渲染组就是那个形态），不归这一层判");
        String evidence = outcome.crossModLines().get(0);
        assertTrue(evidence.contains("scoped-out=2"), "跳过的条数必须落在自证行上: " + evidence);
    }

    // ────────────────────────────── 夹具 ──────────────────────────────

    private static byte[] widgetClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET_INTERNAL, null, "java/lang/Object",
                null);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, "value", "I", null, null);
        field.visitEnd();
        constructor(writer);
        simpleMethod(writer, "tick");
        simpleMethod(writer, "spin");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] hostClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL, null, "java/lang/Object",
                null);
        simpleMethod(writer, "tick");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void constructor(ClassWriter writer) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
    }

    private static void simpleMethod(ClassWriter writer, String name) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
    }
}
