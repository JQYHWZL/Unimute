package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 总闸：<b>一件制品同时踩满八类未知面，必须仍被判为已加载</b>（{@code gaps=0}，只多观察行）。
 *
 * <p>唯一的例外是「必需 + 上游有」那一条——它必须升级成缺口/拒绝（反向用例在同一文件里）。
 * 这条用例存在的原因：八类产出点分散在八处，任何一处把「判不了」折成「我方债」，
 * 玩家就会看到一件正常模组被判成「部分生效」，而它只是撞上了我们没见过的东西。
 */
class UnknownFaceMasterGateTest {

    /** 八条观察明细（一件制品一次踩满）。 */
    private static List<LoadReport.Detail> eightObservations() {
        List<LoadReport.Detail> details = new ArrayList<>();
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "com.absent.Core#forName",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.REFLECTION_GUARDED,
                "Class.forName 包在 catch(ClassNotFoundException) 里：目标是另一个模组的包"));
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "com.othermod.api.Hook#attach()V",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.SOFT_PROBE,
                "@Pseudo + 目标是另一个模组的包：目标不在就整条不应用"));
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "com.example.Mixin#tick@At",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.UNKNOWN_AT_KIND,
                "@At(\"MARSHAL\") 是我们不解释的种类：那一条注入不落地，带码说出"));
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "net.minecraft.world.Level#foo(I)V",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.MEMBER_SHAPE_HALF_INCREMENTAL,
                "宿主只有 foo(II)V：按半增量适配到新签名，不判模组写错"));
        details.add(new LoadReport.Detail(LoadReport.Kind.SUBSCRIPTION, "com.example.Events#onTick",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.UNKNOWN_EVENT_TYPE,
                "订阅的事件类型不在我们的身份表里：照登记、留观察"));
        details.add(new LoadReport.Detail(LoadReport.Kind.GAP, "examplemod.mixins.json",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.UNKNOWN_METADATA_KEY,
                "mixin 配置里的键 overwrites 我们还不认识：忽略并继续"));
        details.add(new LoadReport.Detail(LoadReport.Kind.ENTRYPOINT, "minecraftVersion",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.DEPENDENCY_RANGE_UNPARSED,
                "区间 [1,) 是我们没实现的写法（合法 Maven 语法）：放行 + 观察"));
        details.add(new LoadReport.Detail(LoadReport.Kind.BUNDLED, "com/example/Broken.class",
                LoadReport.StepStatus.SOFT_PROBE, ObservationCodes.UNREADABLE_CLASS_BYTES,
                "这个条目截断了：按条目记，不当「类不存在」"));
        return details;
    }

    @Test
    void eightUnknownFacesStillLoadTheArtifact() {
        List<LoadReport.Detail> details = new ArrayList<>(eightObservations());
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "tick()V",
                LoadReport.StepStatus.APPLIED, null, null));

        LoadReport.Artifact artifact = new LoadReport.Artifact("examplemod.jar", LoadReport.Loader.FABRIC,
                LoadReport.Artifact.deriveVerdict(details), details);

        assertEquals(LoadReport.Verdict.FULLY_EFFECTIVE, artifact.verdict(),
                "八类未知面全是「带码观察 + 继续」：把任何一条算成负例，正常模组就会被判成我方债");
        String abandoned = String.join("\n", new LoadReport(List.of(artifact)).abandonedLines());
        assertTrue(abandoned.contains("全部生效"), abandoned);
        assertFalse(abandoned.contains("com.absent.Core"), "观察不进「本次放弃了什么」：" + abandoned);
        for (LoadReport.Detail detail : details) {
            if (detail.status() == LoadReport.StepStatus.SOFT_PROBE) {
                assertTrue(ObservationCodes.isObservation(detail.code()),
                        "观察必须带已登记的码（否则报表按码聚合时它落进「其它」）：" + detail.code());
            }
        }
    }

    @Test
    void oneRequiredUpstreamPresentFaceUpgradesAndTheRestStayObservations() {
        List<LoadReport.Detail> details = new ArrayList<>(eightObservations());
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "net.minecraft.world.Level#tick()V",
                LoadReport.StepStatus.REFUSED, CapabilityGapCodes.Code.MIXIN_REQUIRED_TARGET_UNRESOLVED.code(),
                "目标是原版类、上游有它、模组没声明可选：这是我方债（唯一允许升级的一格）"));
        details.add(new LoadReport.Detail(LoadReport.Kind.INJECTION, "tick()V",
                LoadReport.StepStatus.APPLIED, null, null));

        LoadReport.Artifact artifact = new LoadReport.Artifact("examplemod.jar", LoadReport.Loader.FABRIC,
                LoadReport.Artifact.deriveVerdict(details), details);

        assertEquals(LoadReport.Verdict.PARTIALLY_EFFECTIVE, artifact.verdict(),
                "「上游有 + 必需」必须升级：不许被其余七条观察稀释成满效");
        String abandoned = String.join("\n", new LoadReport(List.of(artifact)).abandonedLines());
        assertTrue(abandoned.contains("Level#tick()V"), abandoned);
    }

    @Test
    void decisionMatchesTheFixtureForEveryFace() {
        assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE, UnknownContainment.decide(
                UnknownContainment.Face.REFLECTION, UnknownContainment.Upstream.NO_EVIDENCE,
                UnknownContainment.Requirement.PROBED));
        assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE, UnknownContainment.decide(
                UnknownContainment.Face.OPTIONAL_MIXIN, UnknownContainment.Upstream.PRESENT,
                UnknownContainment.Requirement.PROBED));
        assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE, UnknownContainment.decide(
                UnknownContainment.Face.UNKNOWN_ANNOTATION, UnknownContainment.Upstream.PRESENT,
                UnknownContainment.Requirement.OPTIONAL));
        assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE, UnknownContainment.decide(
                UnknownContainment.Face.UNKNOWN_DEPENDENCY_SYNTAX, UnknownContainment.Upstream.NO_EVIDENCE,
                UnknownContainment.Requirement.REQUIRED));
        assertEquals(UnknownContainment.Outcome.OBSERVE_CONTINUE, UnknownContainment.decide(
                UnknownContainment.Face.UNREADABLE_BYTES, UnknownContainment.Upstream.NO_EVIDENCE,
                UnknownContainment.Requirement.REQUIRED));
    }
}
