package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 判据本体：三步定序（归属 → 上游存在性 → 形态证据）与「认不出来记 UNKNOWN」。
 *
 * <p>这一条用例只钉判据表，不碰预检与报表——表和消费点各有各的用例，混在一起时
 * 「表错了」与「接线错了」在红的样子上分不开。
 */
class SoftProbeShapesTest {

    @Test
    void familyFollowsNamespaceNotShape() {
        assertEquals(SoftProbe.Family.GAME, SoftProbeShapes.familyOf("net.minecraft.world.level.Level", Set.of()));
        assertEquals(SoftProbe.Family.LOADER_SHIM,
                SoftProbeShapes.familyOf("net/minecraftforge/fluids/FluidStack", Set.of()));
        assertEquals(SoftProbe.Family.OTHER_MOD,
                SoftProbeShapes.familyOf("com.simibubi.create.content.kinetics.base.KineticBlockEntity", Set.of()));
        assertEquals(SoftProbe.Family.SELF,
                SoftProbeShapes.familyOf("vazkii.patchouli.common.base.PatchouliAPIImpl", Set.of("vazkii.patchouli")),
                "模组探自己的实现类属于自探，不是「另一个模组」");
        assertEquals(SoftProbe.Family.PLATFORM, SoftProbeShapes.familyOf("java.lang.management.ManagementFactory", Set.of()));
    }

    @Test
    void namesThatAreNotClassNamesAreUnknownNotAbsent() {
        assertEquals(SoftProbe.Family.UNKNOWN, SoftProbeShapes.familyOf("othermod", Set.of()),
                "没有点的名字不是类名：拿它去查索引只会查空，而空会被读成「模组没有这个类」");
        assertEquals(SoftProbe.Family.UNKNOWN,
                SoftProbeShapes.familyOf("META-INF/jars/inner.jar!/com/example/A", Set.of()),
                "嵌套容器路径不是类名");
        assertEquals(SoftProbe.Family.UNKNOWN, SoftProbeShapes.familyOf("", Set.of()));
    }

    @Test
    void onlyOurOwnNamespacesCanTurnAbsenceIntoOurDebt() {
        assertEquals(SoftProbeShapes.Decision.SOFT_PROBE,
                SoftProbeShapes.decideProbe(SoftProbe.Family.OTHER_MOD, SoftProbeShapes.Upstream.NO_EVIDENCE),
                "另一个模组的包：缺了就是没装，跟我们的视野无关");
        assertEquals(SoftProbeShapes.Decision.SOFT_PROBE,
                SoftProbeShapes.decideProbe(SoftProbe.Family.PLATFORM, SoftProbeShapes.Upstream.NO_EVIDENCE));
        assertEquals(SoftProbeShapes.Decision.REAL_GAP,
                SoftProbeShapes.decideProbe(SoftProbe.Family.GAME, SoftProbeShapes.Upstream.PRESENT),
                "原版有它而我们没有：这是我们的翻译/映射错了，必须修");
        assertEquals(SoftProbeShapes.Decision.REAL_GAP,
                SoftProbeShapes.decideProbe(SoftProbe.Family.LOADER_SHIM, SoftProbeShapes.Upstream.PRESENT),
                "我们声称支持的加载器面同理");
        assertEquals(SoftProbeShapes.Decision.SOFT_PROBE,
                SoftProbeShapes.decideProbe(SoftProbe.Family.GAME, SoftProbeShapes.Upstream.ABSENT),
                "上游也没有它：模组探的是本来就不存在的东西，上游同样探不到");
        assertEquals(SoftProbeShapes.Decision.UNKNOWN,
                SoftProbeShapes.decideProbe(SoftProbe.Family.GAME, SoftProbeShapes.Upstream.NO_EVIDENCE),
                "拿不到上游证据时不许默认按我方债，也不许默认当探测");
    }

    @Test
    void probeWithoutEvidenceCannotBeConstructed() {
        assertThrows(IllegalArgumentException.class, () -> new SoftProbe(
                SoftProbe.Shape.MIXIN_PSEUDO_TARGET_ABSENT, SoftProbe.Family.OTHER_MOD,
                "examplemod", "examplemod.jar", "", "com.othermod.Hook#x()V", ""));
        assertThrows(IllegalArgumentException.class, () -> new SoftProbe(
                SoftProbe.Shape.UNRECOGNIZED, SoftProbe.Family.UNKNOWN,
                "examplemod", "examplemod.jar", "", "x", "不知道"));
    }

    @Test
    void lineCarriesEverythingNeededToRecheckIt() {
        String line = new SoftProbe(SoftProbe.Shape.MOD_METADATA_SOFT_DEPENDENCY, SoftProbe.Family.OTHER_MOD,
                "examplemod", "examplemod.jar", "fabric.mod.json", "com.othermod", "软依赖 recommends 里声明，未安装")
                .line();
        assertTrue(line.startsWith("SOFT_PROBE absent "), line);
        for (String field : new String[] {"shape=", "family=", "mod=", "target=", "artifact=", "evidence="}) {
            assertTrue(line.contains(field), "日志行缺字段 " + field + "：" + line);
        }
    }
}
