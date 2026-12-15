package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.WrittenBytecodeVerification.WrittenBytecodeInvalid;
import dev.unimute.ir.UmIr;
import dev.unimute.plan.MemberAddition;
import dev.unimute.plan.MemberKey;
import dev.unimute.plan.PlanCodes;
import dev.unimute.preflight.MixinPreflight;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * P5 改名的**事实门**：只有本次「至少有一条被接受的注入计划」的宿主类上的成员才进改名表。
 *
 * <p>来由（2026-12-16 真机崩）：`gate-probes/mixinprobz.jar` 的 `@Inject(method="tick")` 是裸 mojmap 名且该
 * 探针没有 refmap，选择器没解析成计划；`MixinMerge` 又是由计划驱动的，于是 `@Unique int probe` **根本没被合进**
 * `class_310`。P5 却按 IR 的 `uniqueMembers` 排了改名，`MemberNamespace.verify` 随后抛
 * `MEMBER_NAMESPACE_DECLARATION_ABSENT` 并让整件加载失败——「拿声明当已发生」。
 *
 * <p>本类的第一条用例是那道门；第二条是它的证伪：门一旦关掉（把改名表按事实原样装进去），
 * 同一条码必须立刻复现——安全网留着，不许因为有了门就把它删掉。
 */
class MemberNamespacePlanGateTest {

    private static final String HOST_WITH_PLAN = "net/minecraft/class_310";

    private static final String HOST_WITHOUT_PLAN = "net/minecraft/class_661";

    @AfterEach
    void reset() {
        MemberNamespace.reset();
    }

    /** 正例：有已接受计划的宿主类成员留下，没有计划的被挡掉，并且挡掉这件事留一行说明。 */
    @Test
    void factsOnAHostClassWithoutAnAcceptedPlanAreDropped() {
        List<MemberAddition> facts = List.of(
                fact(HOST_WITH_PLAN, "probe", "I", MemberKey.Kind.FIELD),
                fact(HOST_WITHOUT_PLAN, "probe", "I", MemberKey.Kind.FIELD));
        MixinPreflight.Plan plan = planWithOneClaimOn(HOST_WITH_PLAN);

        LoaderPipeline pipeline = new LoaderPipeline();
        List<MemberAddition> gated = pipeline.gatedByAcceptedPlans(facts, plan);

        assertEquals(1, gated.size(), "只有 class_310 上有已接受计划，另一条必须被挡掉: " + gated);
        assertEquals(HOST_WITH_PLAN, gated.get(0).key().owner(), "留下来的必须是有计划的那个宿主类");
        assertTrue(
                pipeline.formatNotes().stream().anyMatch(line -> line.startsWith("member-namespace gate=no-accepted-plan")
                        && line.contains(HOST_WITHOUT_PLAN)),
                () -> "被挡掉的事实必须留一行说明（哪几个宿主类、几条），不许静默少算: " + pipeline.formatNotes());
    }

    /**
     * 一条都没挡掉时，门这一行**也必须出现**（{@code hosts-dropped=0 facts-dropped=0}）。
     *
     * <p>为什么要钉：{@code renamed=… facts=gated/total} 只有在读者知道它隐含 {@code gated == total} 时才够用，
     * 而下一个读日志的人不会知道。判据在日志里自证，不靠推理——所以空集这一行不许被「没东西可报」省掉。
     */
    @Test
    void theGateLineIsPrintedEvenWhenNothingWasDropped() {
        List<MemberAddition> facts = List.of(fact(HOST_WITH_PLAN, "probe", "I", MemberKey.Kind.FIELD));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated =
                pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(HOST_WITH_PLAN));

        assertEquals(1, gated.size(), "有已接受计划的宿主类成员必须留下");
        assertTrue(
                pipeline.formatNotes().stream().anyMatch(line -> line.startsWith("member-namespace gate=accepted-plan")
                        && line.contains("hosts-dropped=0") && line.contains("facts-dropped=0")),
                () -> "一条没挡也要打一行（带上 facts-dropped=0），否则读者分不清「没挡」与「日志里没有门」: "
                        + pipeline.formatNotes());
    }

    /** 反向：全都没有计划时改名表为空——这正是「探针不再自拒」的那一半。 */
    @Test
    void withoutAnyAcceptedPlanNoRenameIsInstalled() {
        List<MemberAddition> facts = List.of(fact(HOST_WITH_PLAN, "probe", "I", MemberKey.Kind.FIELD));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated = pipeline.gatedByAcceptedPlans(facts, new MixinPreflight.Plan(Map.of()));

        assertTrue(gated.isEmpty(), "没有任何已接受计划时不许有改名事实: " + gated);
    }

    /**
     * 证伪：把门关掉（改名表仍按事实排、宿主字节里却没有这条声明）⇒ 安全网必须原样抛
     * {@code MEMBER_NAMESPACE_DECLARATION_ABSENT}。
     *
     * <p>这条钉住的是「有了门也不许把安全网拆掉」：真出现「计划要改名、字节里没有」时那份类是半改的，放行才是错的。
     */
    @Test
    void withTheGateOffTheSafetyNetStillFires() {
        byte[] hostWithoutProbe = classWithoutProbe();
        MemberNamespace.install(Map.of(
                new MemberKey(HOST_WITH_PLAN, "probe", "I", MemberKey.Kind.FIELD), "mixinprobz$probe"));

        WrittenBytecodeInvalid refused = assertThrows(
                WrittenBytecodeInvalid.class,
                () -> MemberNamespace.rewrite(HOST_WITH_PLAN.replace('/', '.'), hostWithoutProbe, line -> {}),
                "宿主字节里没有这条声明时，改名必须被安全网拒掉");
        assertInstanceOf(WrittenBytecodeInvalid.class, refused);
        assertTrue(
                refused.detail().contains(PlanCodes.MEMBER_NAMESPACE_DECLARATION_ABSENT),
                "必须是登记过的那枚码: " + refused.detail());
    }

    /**
     * 缓存语义：同一个 {@code LoaderPipeline} 上 {@code preflight} 被再调（缺口轮次会这样）时，P5 **只裁定一次**。
     *
     * <p>为什么必须钉住：顺序重排后这道缓存是最容易静默坏掉的地方——裁定跑第二遍就会把同一批事实再排一次改名，
     * 而字节层已经按上一轮的结论改过名（历史上「两层前缀」就是这么叠出来的）。断言用「决策摘要行只出现一次」，
     * 而不是「没抛异常」——后者在重算时同样成立。
     */
    @Test
    void theSamePipelineJudgesOnceAcrossRoundsAndAFreshOneJudgesAgain(@org.junit.jupiter.api.io.TempDir Path dir)
            throws java.io.IOException {
        java.nio.file.Path hostJar = dev.unimute.testsupport.ModJarBuilder.write(
                dir, "host.jar", Map.of(HOST_WITH_PLAN + ".class", classWithoutProbe()));
        LoaderPipeline pipeline = new LoaderPipeline();

        pipeline.preflight(List.of(), dev.unimute.preflight.host.JarInjectionTargetRegistry.fromHostJar(hostJar));
        long firstRound = pipeline.formatNotes().stream()
                .filter(line -> line.startsWith("member-namespace renamed="))
                .count();
        pipeline.preflight(List.of(), dev.unimute.preflight.host.JarInjectionTargetRegistry.fromHostJar(hostJar));
        long secondRound = pipeline.formatNotes().stream()
                .filter(line -> line.startsWith("member-namespace renamed="))
                .count();

        assertEquals(1, firstRound, "第一轮必须留下一条决策摘要: " + pipeline.formatNotes());
        assertEquals(1, secondRound, "同一实例再调一轮不许重算（重算会出现第二条摘要）: " + pipeline.formatNotes());

        LoaderPipeline fresh = new LoaderPipeline();
        fresh.preflight(List.of(), dev.unimute.preflight.host.JarInjectionTargetRegistry.fromHostJar(hostJar));
        assertEquals(
                1,
                fresh.formatNotes().stream().filter(line -> line.startsWith("member-namespace renamed=")).count(),
                "新实例必须重新裁定（决策不是静态的）: " + fresh.formatNotes());
    }

    private static MemberAddition fact(String owner, String name, String descriptor, MemberKey.Kind kind) {
        return new MemberAddition("unit-a", "probe.jar", "probe@1.0.0#deadbeefcafe", 0,
                new MemberKey(owner, name, descriptor, kind), "com/example/mixin/MixinProbe#" + name + descriptor, true);
    }

    /** 一份只有一条被接受计划的 {@link MixinPreflight.Plan}：宿主类 = {@code targetClass}。 */
    private static MixinPreflight.Plan planWithOneClaimOn(String targetClass) {
        MixinPreflight.SlotClaim claim = new MixinPreflight.SlotClaim(
                "probe", targetClass, "tick()V", UmIr.InjectionStrategy.INJECT, UmIr.Side.BOTH,
                new UmIr.Origin("fabric", "mixinprobe.mixins.json", "mixins[0]"),
                "com/example/mixin/MixinProbe");
        return new MixinPreflight.Plan(Map.of(targetClass + "|tick()V", List.of(claim)));
    }

    private static byte[] classWithoutProbe() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HOST_WITH_PLAN, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
