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
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * P5 改名的**事实门**：只有「这条 mixin 对这一宿主类」本次有被接受的注入计划，它声明的成员才进改名表。
 *
 * <p>来由（2026-12-16 真机崩两次）：`gate-probes/mixinprobz.jar` 的 `@Inject(method="tick")` 是裸 mojmap 名
 * 且该探针没有 refmap，选择器没解析成计划；`MixinMerge` 由计划驱动，于是 `@Unique int probe` 根本没被合进
 * `class_310`。第一次修法把门开在**宿主类**上——结果被「同一宿主上另一个有计划的 mixin」撑开（同批里 fabric-api
 * 的客户端 mixin 在 `class_310` 上有计划），同一个码原样复现。所以判据粒度必须是 **(mixin, 宿主类) 这一对**。
 *
 * <p>三条必须同时成立的钉子：①同宿主异 mixin 不放行；②同 mixin 异宿主不放行；③门结论**在任何拒绝之前
 * 落到 stdout**——崩在 `InjectionWiring` 时摘要从未生成，只在 `formatNotes` 里写等于事故现场没有证据。
 */
class MemberNamespacePlanGateTest {

    private static final String HOST = "net/minecraft/class_310";

    private static final String HOST_OTHER = "net/minecraft/class_661";

    /** 声明探针成员的那个 mixin（没有计划）。 */
    private static final String MIXIN_NO_PLAN = "com/example/mixin/MixinProbe";

    /** 同一宿主上另一个 mixin（有计划），它就是「替别人开门」的那个角色。 */
    private static final String MIXIN_WITH_PLAN = "net/fabricmc/fabric/mixin/client/MinecraftClientMixin";

    @AfterEach
    void reset() {
        MemberNamespace.reset();
    }

    /** 正例：有计划的那一对留下，另一对被挡掉，并且挡掉这件事留一行说明。 */
    @Test
    void factsOnAHostClassWithoutAnAcceptedPlanAreDropped() {
        List<MemberAddition> facts = List.of(
                fact(MIXIN_WITH_PLAN, HOST, "probe", "I"),
                fact(MIXIN_NO_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated = pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(MIXIN_WITH_PLAN, HOST));

        assertEquals(1, gated.size(), "只有有计划的那一对能留下: " + gated);
        assertEquals(MIXIN_WITH_PLAN, LoaderPipeline.mixinOf(gated.get(0).sourceRef()),
                "留下来的必须是有计划的那个 mixin");
        assertTrue(
                pipeline.formatNotes().stream().anyMatch(line -> line.startsWith("member-namespace gate=no-accepted-plan")
                        && line.contains(MIXIN_NO_PLAN + "|" + HOST)),
                () -> "被挡掉的那一对必须留一行说明（不许静默少算）: " + pipeline.formatNotes());
    }

    /**
     * **今天这个 bug 的正向反例**：同一宿主上另一个 mixin 有计划，不许替没有计划的那个开门。
     *
     * <p>只按宿主类判（上一版的写法）时这条会红——`class_310` 只要出现在任何一条 `SlotClaim` 里就整类放行。
     */
    @Test
    void anotherMixinWithAPlanOnTheSameHostDoesNotOpenTheDoor() {
        List<MemberAddition> facts = List.of(fact(MIXIN_NO_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated = pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(MIXIN_WITH_PLAN, HOST));

        assertTrue(gated.isEmpty(),
                "同一宿主、另一个 mixin 有计划，不许把这条事实放行（按宿主类判就会放行）: " + gated);
    }

    /**
     * 全都没有计划时改名事实为空——这正是「探针不再自拒」的那一半。
     *
     * <p>（方法名沿用第一批冻结时登记的名字；判据已从「宿主类」收窄成「(mixin, 宿主类)」，语义仍成立。）
     */
    @Test
    void withoutAnyAcceptedPlanNoRenameIsInstalled() {
        List<MemberAddition> facts = List.of(fact(MIXIN_NO_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated = pipeline.gatedByAcceptedPlans(facts, new MixinPreflight.Plan(Map.of()));

        assertTrue(gated.isEmpty(), "没有任何已接受计划时不许有改名事实: " + gated);
    }

    /** 反向：同一 mixin 的计划在别的宿主类上，也不许放行。 */
    @Test
    void theSameMixinWithAPlanOnAnotherHostDoesNotOpenTheDoor() {
        List<MemberAddition> facts = List.of(fact(MIXIN_NO_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated =
                pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(MIXIN_NO_PLAN, HOST_OTHER));

        assertTrue(gated.isEmpty(), "同一 mixin 的计划挂在别的宿主类上，不许放行: " + gated);
    }

    /** 空集也要打一行（带 `facts-dropped=0`），否则读者分不清「没挡」与「日志里没有门」。 */
    @Test
    void theGateLineIsPrintedEvenWhenNothingWasDropped() {
        List<MemberAddition> facts = List.of(fact(MIXIN_WITH_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();

        List<MemberAddition> gated =
                pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(MIXIN_WITH_PLAN, HOST));

        assertEquals(1, gated.size(), "有计划的那一对必须留下");
        assertTrue(
                pipeline.formatNotes().stream().anyMatch(line -> line.startsWith("member-namespace gate=accepted-plan")
                        && line.contains("pairs-dropped=0") && line.contains("facts-dropped=0")),
                () -> "一条没挡也要打一行（带 facts-dropped=0）: " + pipeline.formatNotes());
    }

    /**
     * 门结论必须**在任何拒绝之前**落到 stdout，而不是只躺在 `formatNotes`/堆栈里。
     *
     * <p>红在：把这一行改成只进 `formatNotes`（2026-12-16 事故现场就是那样——崩在 `InjectionWiring`，
     * 摘要从未生成，日志里 grep 不到任何 `gate=`）。
     */
    @Test
    void theGateLineReachesStdoutBeforeAnyRefusal() {
        List<MemberAddition> facts = List.of(fact(MIXIN_NO_PLAN, HOST, "probe", "I"));
        LoaderPipeline pipeline = new LoaderPipeline();
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            pipeline.gatedByAcceptedPlans(facts, planWithOneClaimOn(MIXIN_WITH_PLAN, HOST));
        } finally {
            System.setOut(original);
        }

        String stdout = captured.toString(StandardCharsets.UTF_8);
        assertTrue(stdout.contains("MEMBER_NAMESPACE gate=no-accepted-plan"),
                () -> "门的结论必须写到 stdout（事故现场只有 stdout 是可 grep 的）: " + stdout);
        assertTrue(stdout.contains("facts-dropped=1"), () -> "stdout 那行要带条数: " + stdout);
    }

    /** 没有计划时改名事实为空、... 且安全网保留：按事实原样装表时仍必须抛同一枚码。 */
    @Test
    void withTheGateOffTheSafetyNetStillFires() {
        byte[] hostWithoutProbe = classWithoutProbe();
        MemberNamespace.install(Map.of(
                new MemberKey(HOST, "probe", "I", MemberKey.Kind.FIELD), "mixinprobz$probe"));

        WrittenBytecodeInvalid refused = assertThrows(
                WrittenBytecodeInvalid.class,
                () -> MemberNamespace.rewrite(HOST.replace('/', '.'), hostWithoutProbe, line -> {}),
                "宿主字节里没有这条声明时，改名必须被安全网拒掉");
        assertInstanceOf(WrittenBytecodeInvalid.class, refused);
        assertTrue(
                refused.detail().contains(PlanCodes.MEMBER_NAMESPACE_DECLARATION_ABSENT),
                "必须是登记过的那枚码: " + refused.detail());
    }

    /** 缓存语义：同一实例两轮只裁定一次，新实例重新裁定。 */
    @Test
    void theSamePipelineJudgesOnceAcrossRoundsAndAFreshOneJudgesAgain(@TempDir Path dir) throws java.io.IOException {
        Path hostJar = dev.unimute.testsupport.ModJarBuilder.write(
                dir, "host.jar", Map.of(HOST + ".class", classWithoutProbe()));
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
        assertEquals(1, secondRound, "同一实例再调一轮不许重算: " + pipeline.formatNotes());

        LoaderPipeline fresh = new LoaderPipeline();
        fresh.preflight(List.of(), dev.unimute.preflight.host.JarInjectionTargetRegistry.fromHostJar(hostJar));
        assertEquals(
                1,
                fresh.formatNotes().stream().filter(line -> line.startsWith("member-namespace renamed=")).count(),
                "新实例必须重新裁定: " + fresh.formatNotes());
    }

    private static MemberAddition fact(String mixinClass, String owner, String name, String descriptor) {
        return new MemberAddition("unit-a", "probe.jar", "probe@1.0.0#deadbeefcafe", 0,
                new MemberKey(owner, name, descriptor, MemberKey.Kind.FIELD),
                mixinClass + "#" + name + descriptor, true);
    }

    /** 一份只有一条被接受计划的 {@link MixinPreflight.Plan}：宿主类 = {@code targetClass}，声明者 = {@code mixin}。 */
    private static MixinPreflight.Plan planWithOneClaimOn(String mixin, String targetClass) {
        MixinPreflight.SlotClaim claim = new MixinPreflight.SlotClaim(
                "probe", targetClass, "tick()V", UmIr.InjectionStrategy.INJECT, UmIr.Side.BOTH,
                new UmIr.Origin("fabric", "mixinprobe.mixins.json", "mixins[0]"),
                mixin);
        return new MixinPreflight.Plan(Map.of(targetClass + "|tick()V", List.of(claim)));
    }

    private static byte[] classWithoutProbe() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
