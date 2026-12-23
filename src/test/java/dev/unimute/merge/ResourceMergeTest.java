package dev.unimute.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 资源合并：同名路径的结局由上游读法决定，记录里必须说清谁盖了谁。
 *
 * <p>口径依据见 {@link ResourceMerge}：单资源查询后胜、标签与语言是并集、{@code data/**} 同 id 先到，
 * 每件制品自己的 {@code pack.mcmeta} 不参与合并。
 */
class ResourceMergeTest {

    @Test
    void sameAssetPathNamesEveryProviderInsteadOfSilentlyOverriding() {
        ResourceMerge.Result result = ResourceMerge.merge(List.of(
                new ResourceMerge.Claim("alpha.jar", "alpha", "assets/minecraft/textures/gui/icons.png"),
                new ResourceMerge.Claim("beta.jar", "beta", "assets/minecraft/textures/gui/icons.png")));

        assertEquals(1, result.overrides().size());
        ResourceMerge.PathOverride override = result.overrides().get(0);
        assertEquals(ResourceMerge.Disposition.SHADOWED, override.disposition());
        assertEquals(List.of("alpha.jar", "beta.jar"), override.providers(),
                "两个提供者都要写出来：玩家据此才知道该卸哪一件");
        assertTrue(override.line().contains("beta.jar"));
    }

    @Test
    void tagFilesAreMergedNotShadowed() {
        ResourceMerge.Result result = ResourceMerge.merge(List.of(
                new ResourceMerge.Claim("alpha.jar", "alpha", "data/alpha/tags/items/planks.json"),
                new ResourceMerge.Claim("beta.jar", "beta", "data/alpha/tags/items/planks.json")));

        assertTrue(result.overrides().isEmpty(), "标签走 listResources，多包并集，不是覆盖");
        assertEquals(1, result.merged().size());
        assertEquals(ResourceMerge.Disposition.MERGED_TAGS, result.merged().get(0).disposition());
    }

    @Test
    void sameModTwoLoaderEditionsAreNotAMergeConflict() {
        ResourceMerge.Result result = ResourceMerge.merge(List.of(
                new ResourceMerge.Claim("create-forge.jar", "create", "assets/create/models/item/cog.json"),
                new ResourceMerge.Claim("create-fabric.jar", "create", "assets/create/models/item/cog.json")));

        assertTrue(result.overrides().isEmpty(), "同一个模组的两个加载器版本互斥，归「重复模组」");
        assertTrue(result.notes().stream().anyMatch(note -> note.contains("重复模组")),
                "不出记录也要说一句，否则读的人不知道这一条为什么没算");
    }

    @Test
    void distinctPathsAndPerArtifactDescriptorsProduceNoOverrides() {
        ResourceMerge.Result result = ResourceMerge.merge(List.of(
                new ResourceMerge.Claim("alpha.jar", "alpha", "assets/alpha/lang/en_us.json"),
                new ResourceMerge.Claim("beta.jar", "beta", "assets/beta/lang/en_us.json"),
                new ResourceMerge.Claim("alpha.jar", "alpha", "pack.mcmeta"),
                new ResourceMerge.Claim("beta.jar", "beta", "pack.mcmeta")));

        assertTrue(result.overrides().isEmpty());
        assertTrue(result.notes().stream().anyMatch(note -> note.contains("pack.mcmeta")),
                "pack.mcmeta 是每件制品自己的，必须说清它为什么不参与合并");
    }
}
