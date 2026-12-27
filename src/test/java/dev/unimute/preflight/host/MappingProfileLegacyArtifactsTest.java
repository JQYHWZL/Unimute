package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 去混淆版本（{@code clientMappings=absent}）也可以声明旧命名空间的制品：
 * 只要每个非运行期命名空间都有一张以运行期命名空间为目标的 sources 表、且 runtimeRemap=required。
 *
 * <p>反方向同时钉住：没有来源表 / 把 runtimeRemap 写成 identity 仍然要拒，不能因为放宽而对旧命名空间
 * 静默走 identity。
 */
final class MappingProfileLegacyArtifactsTest {

    @Test
    void legacyArtifactsWithChainTablesAreAllowed() {
        MappingProfile profile = profile(
                MappingProfile.RuntimeRemap.REQUIRED,
                Map.of("fabric", "intermediary", "forge", "mojmap"),
                Map.of("intermediary->mojmap",
                        new MappingProfile.MappingSource("tiny-v2", "libs/version-tables/1.26.1/maps/x.tiny")));

        assertDoesNotThrow(profile::assertProjectionAllowed);
    }

    @Test
    void legacyArtifactsWithoutASourceTableAreRefused() {
        IllegalArgumentException thrown = assertThrows(
                IllegalArgumentException.class,
                () -> profile(
                        MappingProfile.RuntimeRemap.REQUIRED,
                        Map.of("fabric", "intermediary", "forge", "mojmap"),
                        Map.of()));
        org.junit.jupiter.api.Assertions.assertTrue(thrown.getMessage().contains("映射表"), thrown.getMessage());
    }

    @Test
    void legacyArtifactsWithIdentityRemapAreRefused() {
        IllegalArgumentException thrown = assertThrows(
                IllegalArgumentException.class,
                () -> profile(
                        MappingProfile.RuntimeRemap.IDENTITY,
                        Map.of("fabric", "intermediary", "forge", "mojmap"),
                        Map.of("intermediary->mojmap",
                                new MappingProfile.MappingSource("tiny-v2", "libs/version-tables/1.26.1/maps/x.tiny"))));
        org.junit.jupiter.api.Assertions.assertTrue(thrown.getMessage().contains("runtimeRemap"), thrown.getMessage());
    }

    private static MappingProfile profile(
            MappingProfile.RuntimeRemap remap,
            Map<String, String> namespaces,
            Map<String, MappingProfile.MappingSource> sources) {
        Map<String, MappingProfile.ArtifactFormat> formats = new LinkedHashMap<>();
        for (String format : namespaces.keySet()) {
            formats.put(
                    format,
                    new MappingProfile.ArtifactFormat(
                            format,
                            Set.of(format.equals("fabric") ? "fabric.mod.json" : "META-INF/mods.toml"),
                            Set.of("net/fabricmc/"),
                            Set.of()));
        }
        return new MappingProfile(
                "26.3-snapshot-2",
                "26.3-snapshot-2",
                namespaces,
                "mojmap",
                remap,
                MappingProfile.ClientMappings.ABSENT,
                sources,
                Set.of("mojmap"),
                List.of(MappingProfile.TIER_FORMAT),
                List.of(),
                formats);
    }
}
