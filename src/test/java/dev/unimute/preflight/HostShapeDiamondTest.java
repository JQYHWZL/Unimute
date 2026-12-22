package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 「成员只存在于补丁后的宿主」这一档：两条证据（逐行表 / 三来源 surface）的四种组合都要判对。
 *
 * <p><b>这条用例在证什么</b>（审② E3）：此前判据写成 {@code (表命中 && surface 空)} /
 * {@code (表空 && surface 命中)} 两条边，把「表命中 **且** surface 也命中」这一格漏掉了——两条证据
 * 互相印证，本该是最硬的一档，却掉进了下面的「成员未解析」，于是把最确凿的宿主形状差异记成模组侧缺口。
 * 修法把四种组合收成一个判据，这里逐格钉死，缺哪一格都会红。
 */
class HostShapeDiamondTest {

    @Test
    void onlyTheRowTableIsHostShape() {
        Optional<String> why = MixinPreflight.hostShapeAbsentEvidence(Optional.of(entry()), Optional.empty());
        assertTrue(why.isPresent(), "逐行表命中就是宿主形状差异");
        assertTrue(why.get().contains("Forge 打在"), "逐行表命中时要带上游补丁原文：" + why.get());
    }

    @Test
    void onlyTheSurfaceTableIsHostShape() {
        Optional<String> why =
                MixinPreflight.hostShapeAbsentEvidence(Optional.empty(), Optional.of("补丁面记作「追加、来源未标出」"));
        assertTrue(why.isPresent(), "surface 表命中也是宿主形状差异");
        assertTrue(why.get().contains("补丁后的宿主"), "surface 那一路要说清它只在补丁后的宿主里：" + why.get());
    }

    @Test
    void bothTablesTogetherAreStillHostShape() {
        Optional<String> why = MixinPreflight.hostShapeAbsentEvidence(
                Optional.of(entry()), Optional.of("补丁面记作「追加、来源未标出」"));
        assertTrue(why.isPresent(),
                "两条证据都命中时不许漏判——那是最硬的一档宿主形状差异（此前被两条 `&&` 边漏成「成员未解析」）");
        assertTrue(why.get().contains("Forge 打在"), "两条都在时优先用带原文的逐行表：" + why.get());
    }

    @Test
    void neitherTableMeansNotHostShape() {
        assertTrue(
                MixinPreflight.hostShapeAbsentEvidence(Optional.empty(), Optional.empty()).isEmpty(),
                "两条证据都没有时不许揽成宿主形状差异——那样任何成员都会被我们判成自己的债");
    }

    private static ForgeVanillaPatchTable.Entry entry() {
        return ForgeVanillaPatchTable.patchedMember("net.minecraft.class_1297", "getCapability")
                .orElseThrow(() -> new AssertionError("夹具依赖逐行表里的 class_1297#getCapability 这一行"));
    }
}
