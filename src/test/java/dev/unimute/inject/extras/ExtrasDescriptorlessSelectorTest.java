package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Opcodes;

/**
 * 裸名选择器（{@code method = "tick"}，没有描述符）的唯一名解析：在目标类（含父类与接口的继承链）
 * 的成员表里按名字找，恰好一个候选才接受——用那个候选的真实描述符继续走既有判据。
 *
 * <p>四态各有用例，混在一个断言里就分不出谁在起作用：
 *
 * <ol>
 *   <li><b>唯一命中</b>：接受，落点写解析出的 {@code name+descriptor}；</li>
 *   <li><b>含父类链</b>：子类覆写了父类的同名同描述符方法时，候选集（含父类链）里只有一条
 *       {@code name+descriptor}——覆写不算歧义，接受并真的落地；</li>
 *   <li><b>歧义</b>（在 {@code ExtrasRefusalsTest}）：≥ 2 个候选拒绝，理由列出全部候选；</li>
 *   <li><b>SRG 名</b>：{@code m_104399_} 先过 mojmap/intermediary 投影表，投影后的名字唯一才接受。</li>
 * </ol>
 *
 * <p>0 候选拒绝（{@code TARGET_METHOD_ABSENT}）与 ≥ 2 候选拒绝（{@code TARGET_MEMBER_AMBIGUOUS}）
 * 的反例在 {@code ExtrasRefusalsTest}，这里不重复。
 */
class ExtrasDescriptorlessSelectorTest {

    private static final String HOST = "bench/BareHost";
    private static final String MIXIN = "bench/BareMixin";

    @Test
    void aUniqueBareNameResolvesToItsOnlyOverload() {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, fixtureHost(HOST).build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixinFor(HOST, "compute").build())),
                InjectionEngine.Targets.ofHosts(hosts));

        Optional<InjectionEngine.LedgerEntry> row = outcome.ledger().stream()
                .filter(entry -> entry.status() == InjectionEngine.Status.APPLIED
                        && ExtrasKind.MODIFY_EXPRESSION_VALUE.name().equals(entry.kind()))
                .findFirst();
        assertTrue(row.isPresent(), "裸名在成员表里只有一个候选时必须落地：" + outcome.ledger());
        assertEquals("compute(I)I", row.get().targetMember(),
                "落点必须是解析出的 name+descriptor，记录表能看出这是按名字推出的：" + row.get().describe());
        assertFalse(outcome.transformedClasses().isEmpty(), "唯一命中要真的写出字节");
    }

    /**
     * 候选集含父类链，但**覆写不算歧义**：子类与父类都有 {@code compute(I)I} 时，
     * 同一条 {@code name+descriptor} 在成员表（Set）里去重成一条——唯一，接受并落地。
     * 若把父类链上的覆写当成第二个候选，真实语料里最普通的「子类覆写 + 裸名选择器」会被整批误杀。
     */
    @Test
    void aBareNameOverriddenDownTheChainIsStillUnique() {
        String parent = "bench/BareParent";
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(parent, fixtureHost(parent).build());
        hosts.put(HOST, ExtrasFixture.host(HOST)
                .extending(parent)
                .method("<init>", "()V", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ALOAD, 0);
                    body.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
                    body.visitInsn(Opcodes.RETURN);
                })
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixinFor(HOST, "compute").build())),
                InjectionEngine.Targets.ofHosts(hosts));

        assertTrue(outcome.ledger().stream()
                        .filter(entry -> ExtrasKind.MODIFY_EXPRESSION_VALUE.name().equals(entry.kind()))
                        .allMatch(entry -> entry.status() == InjectionEngine.Status.APPLIED),
                "覆写去重后唯一候选必须照常落地，不许按歧义拒绝：" + outcome.ledger());
    }

    /**
     * 唯一候选声明在父类上：解析层接受（候选集含父类链，这是任务判据），描述符推给下游判据——
     * 目标类自己的字节里没有这份声明时，改写期按 {@code TARGET_METHOD_ABSENT_IN_CLASS} 带码拒绝。
     * 关键断言是「原判据原样继续走」：裸名不再在解析层被 {@code SELECTOR_WITHOUT_DESCRIPTOR} 判死，
     * 也不产生静默的假成功。
     */
    @Test
    void aBareNameDeclaredOnlyOnAParentPassesResolutionAndKeepsTheDownstreamCriteria() {
        String parent = "bench/BareParent";
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(parent, fixtureHost(parent).build());
        hosts.put(HOST, ExtrasFixture.host(HOST)
                .extending(parent)
                .method("<init>", "()V", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ALOAD, 0);
                    body.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
                    body.visitInsn(Opcodes.RETURN);
                })
                .build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixinFor(HOST, "compute").build())),
                InjectionEngine.Targets.ofHosts(hosts));

        assertTrue(outcome.ledger().stream().noneMatch(entry ->
                        LedgerCodes.SELECTOR_WITHOUT_DESCRIPTOR.equals(entry.code())),
                "唯一候选在父类上时不再按「缺描述符」拒绝：" + outcome.ledger());
        assertTrue(outcome.ledger().stream().anyMatch(entry ->
                        LedgerCodes.TARGET_METHOD_ABSENT_IN_CLASS.equals(entry.code())
                                && "compute(I)I".equals(entry.targetMember())),
                "解析层的唯一命中交给了下游判据：成员不在目标类自己的字节里，改写期带码拒绝："
                        + outcome.ledger());
    }

    /**
     * SRG 形态的裸名（{@code m_104399_}）先过投影表翻到宿主名（{@code method_456}），
     * 再对投影后的名字做唯一性判定——「无描述符 + SRG 名」这条组合也要走通。
     */
    @Test
    void anSrgBareNameResolvesThroughTheProjectionTable(@TempDir Path dir) throws IOException {
        String host = "net/minecraft/class_123";
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(host, ExtrasFixture.host(host)
                .method("helper", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("method_456", "(I)V", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, host, "helper", "(I)I", false);
                    body.visitInsn(Opcodes.POP);
                    body.visitInsn(Opcodes.RETURN);
                })
                .build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, ExtrasFixture.mixin(MIXIN)
                        .target(host)
                        .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                                annotation -> annotation.strings("method", "m_104399_")
                                        .at("INVOKE", "L" + host + ";helper(I)I"),
                                ExtrasValueInjectorsTestSupport.identityInt())
                        .build())),
                InjectionEngine.Targets.ofHosts(hosts).withTranslation(srgProjection(dir)));

        Optional<InjectionEngine.LedgerEntry> row = outcome.ledger().stream()
                .filter(entry -> entry.status() == InjectionEngine.Status.APPLIED
                        && ExtrasKind.MODIFY_EXPRESSION_VALUE.name().equals(entry.kind()))
                .findFirst();
        assertTrue(row.isPresent(), "SRG 裸名经投影表唯一命中后必须落地：" + outcome.ledger());
        assertEquals("method_456(I)V", row.get().targetMember(),
                "落点是投影后的宿主名 + 它的真实描述符：" + row.get().describe());
    }

    // ------------------------------------------------------------------ 夹具

    /** {@code compute(int x) { return bump(x) * 10; }}，{@code bump(v) = v}；类名由调用方给。 */
    private static ExtrasFixture.Host fixtureHost(String internalName) {
        return ExtrasFixture.hostWithConstructor(internalName)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, internalName, "bump", "(I)I", false);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                });
    }

    private static ExtrasFixture.Mixin mixinFor(String target, String bareSelector) {
        return ExtrasFixture.mixin(MIXIN)
                .target(target)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", bareSelector)
                                .at("INVOKE", "L" + target + ";bump(I)I"),
                        ExtrasValueInjectorsTestSupport.identityInt());
    }

    /** 一张最小 SRG → intermediary 表：SRG 方法名全局唯一，投影只按名字那一列走。 */
    private static TargetNameTranslation srgProjection(Path dir) throws IOException {
        Path tiny = dir.resolve("srg-intermediary.tiny");
        Files.writeString(tiny, String.join("\n",
                "tiny\t2\t0\tsrg\tintermediary",
                "c\tcom/example/Dummy\tnet/minecraft/class_999",
                "\tm\t(I)V\tm_104399_\tmethod_456",
                ""), StandardCharsets.UTF_8);
        return dev.unimute.inject.SrgMemberProjection.ofMemberTables(
                List.of(HostNameMappings.fromTinyV2("intermediary", tiny)));
    }
}
