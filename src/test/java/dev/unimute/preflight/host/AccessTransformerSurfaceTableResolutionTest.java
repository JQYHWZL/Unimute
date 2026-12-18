package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 承载面工具**按版本目录**取映射表：`libs/version-tables/<版本>/maps/manifest.json`。
 *
 * <p>为什么钉它：这个布局在一天里换过一次名（`maps-1.21.1/` → `1.21.1/maps/`），而工具是按路径去找表的——
 * 路径一错，工具**不会报错**，只会退化成「只装一张表」，于是 SRG 写的规则整批落「表翻不过去」，
 * 读数看起来像「这一版的规则大半失效」。那正是本仓记过多次的「假缺口」形态，所以布局本身要有用例看着。
 *
 * <p>只断言可事实化的三件：能选出一张 `official → intermediary`、它真的在盘上、并且同目录里还有配套表
 * （配套表不在同目录时 `ModProjectionTables.assemble` 装不上，两跳那条链就断在第一跳）。
 */
class AccessTransformerSurfaceTableResolutionTest {

    @Test
    void aVersionDirectoryDeclaresItsOwnProjectionSet() throws IOException {
        Optional<Path> table = AccessTransformerSurfaceMain.versionDirectoryTable("1.21.1");

        assertTrue(table.isPresent(), "libs/version-tables/1.21.1/maps/manifest.json 必须能选出一张表");
        assertTrue(table.get().getFileName().toString().startsWith("official-mojmap-intermediary-"),
                "首选应该是最靠近运行期的那一对（official → intermediary），实际：" + table.get());
        assertTrue(Files.isRegularFile(table.get()), "选出来的表必须真的在盘上：" + table.get());
    }

    @Test
    void theCompanionTablesSitInTheSameDirectory() throws IOException {
        Path table = AccessTransformerSurfaceMain.versionDirectoryTable("1.21.1")
                .orElseThrow(() -> new IllegalStateException("1.21.1 版本目录里没选出表"));

        try (var listing = Files.list(table.toAbsolutePath().getParent())) {
            List<String> tiny = listing.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".tiny"))
                    .toList();
            assertTrue(tiny.stream().anyMatch(name -> name.startsWith("srg-intermediary-")),
                    "配套的 srg → intermediary 必须与主表同目录，否则两跳断在第一跳：" + tiny);
            assertTrue(tiny.stream().anyMatch(name -> name.startsWith("mojmap-srg-")),
                    "拼写表（mojmap → srg）同理：" + tiny);
        }
    }

    @Test
    void aVersionWithoutADirectoryYieldsNothingInsteadOfGuessing() {
        assertEquals(Optional.empty(), AccessTransformerSurfaceMain.versionDirectoryTable("9.9.9"),
                "没有版本目录时必须返回空，让调用方按「只有一张表」或带码拒绝处理；不许去别处猜一张");
    }
}
