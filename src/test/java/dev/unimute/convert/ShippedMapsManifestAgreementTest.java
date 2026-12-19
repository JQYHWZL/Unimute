package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingTables;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * 打包那一步与读表那一步必须说同一件事：同一个资源路径、同一份指纹清单文件名、同一套跳过口径。
 *
 * <p>为什么需要这条用例：读侧（{@link MappingTables}）的常量与 `build.gradle` 里的字面量是**两份**，
 * 改一处不会有编译错误——改名之后发行件里的表会被读侧认成「没有表」，而构建照样绿、日志干干净净。
 * 这正是 P0-4 的原样：表在仓里、读侧在仓里、中间那一步不在。所以把「两处一致」钉成一条可执行的用例，
 * 而不是靠注释提醒。
 *
 * <p>它只读 `build.gradle`（构建脚本的形态是数据，不是行为），不启动 gradle。
 */
class ShippedMapsManifestAgreementTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));

    private static String buildScript() throws IOException {
        Path script = ROOT.resolve("build.gradle");
        assertTrue(Files.isRegularFile(script), () -> "取不到构建脚本: " + script.toAbsolutePath());
        return Files.readString(script, StandardCharsets.UTF_8);
    }

    @Test
    void buildScriptUsesTheReadersResourcePaths() throws IOException {
        String build = buildScript();
        String mapsDir = MappingTables.MAPS_RESOURCE.substring(0, MappingTables.MAPS_RESOURCE.length() - 1);

        assertTrue(
                build.contains("'" + mapsDir + "'"),
                () -> "build.gradle 里必须出现读侧的目录字面量 " + mapsDir + "（读侧常量 = "
                        + MappingTables.MAPS_RESOURCE + "），否则表打进去了也读不到");
        assertTrue(
                build.contains("'" + MappingTables.MANIFEST_RESOURCE + "'"),
                () -> "build.gradle 里必须出现指纹清单的文件名 " + MappingTables.MANIFEST_RESOURCE);
        assertTrue(
                build.contains("'" + MappingTables.MANIFEST_FILE + "'"),
                () -> "指纹清单的 jar 内路径由读者按 " + MappingTables.MANIFEST_RESOURCE
                        + " 决定，打包侧必须写到同一处");
    }

    @Test
    void packagingWiringIsPresent() throws IOException {
        String build = buildScript();

        assertTrue(build.contains("tasks.register('generateMapsManifest')"), "清单必须由构建生成，不许手工写一份");
        assertTrue(
                build.contains("dependsOn 'generateMapsManifest'"),
                "processResources 必须先生成清单，否则打进去的是一份没有登记的指纹清单");
        assertTrue(
                build.contains("verifyShippedMapsTask") && build.contains("verifyShippedMaps("),
                "jar 里必须有一道核对：清单条数 == 打进 jar 的表文件数，且每份 sha256 相符");
    }

    @Test
    void shippedTableSelectionMatchesTheDistributionPolicy() throws IOException {
        String build = buildScript();
        String distribution = Files.readString(ROOT.resolve("scripts/loader-dist.sh"), StandardCharsets.UTF_8);

        // 两份产物（gradle 的 build/libs 与 scripts/loader-dist.sh 的 build/loader-dist）跳过同一批表：
        // 口径不一致时，同一个版本打出来的两个产物会在「有没有表」这件事上不同。
        for (String prefix : new String[] {"official-srg-", "mojmap-intermediary-"}) {
            assertTrue(
                    build.contains("'" + prefix + "'"),
                    () -> "build.gradle 必须跳过 " + prefix + "（没有运行期读者），与 loader-dist 同一口径");
            assertTrue(
                    distribution.contains(prefix), () -> "loader-dist 里那条跳过规则没了？" + prefix);
        }
        assertEquals(
                1,
                buildScript().split("def skippedMapTablePrefixes", -1).length - 1,
                "跳过口径只能有一处定义（skippedMapTablePrefixes）：两处各写一份时，清单与资源过滤迟早不同步");
    }
}
