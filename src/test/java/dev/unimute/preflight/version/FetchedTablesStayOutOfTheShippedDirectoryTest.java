package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 现场生成的表与随仓的表**不许住同一个目录**。
 *
 * <p>这条边界是 2026-12-16 实测换来的：`scripts/fetch-mojang-inputs.sh` 曾把生成的表写进
 * `libs/version-tables/`，而清单把其中 53 张显式声明为 {@code absent}（不随仓）。
 * `VersionTables.recordAbsent` 的判据是「声明没随仓就不许有文件」——于是 CI 那一步之后
 * **任何消费方都拒绝**，而此前的掩盖方式是生成器顺手把 {@code absent} 抹掉（治理声明被数据生成器改掉，更糟）。
 *
 * <p>三件事各一条，缺一条都会退回那种「本地绿、CI 红」：
 *
 * <ol>
 *   <li>脚本的默认落点是构建目录，且脚本里不再出现「写 `libs/version-tables`」的痕迹；</li>
 *   <li>随仓目录里没有任何「清单声明未随仓」的文件（跑过生成步骤之后也要成立）；</li>
 *   <li>生成物能从**显式路径**被读成一张可用的表（CI 会先跑生成步骤，这里只断言它真能读）。</li>
 * </ol>
 */
class FetchedTablesStayOutOfTheShippedDirectoryTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));

    @Test
    void fetchScriptGeneratesIntoTheBuildDirectoryNotTheShippedOne() throws IOException {
        String script = Files.readString(ROOT.resolve("scripts/fetch-mojang-inputs.sh"), StandardCharsets.UTF_8);

        assertTrue(script.contains("\"build\", \"fetched-tables\""),
                "现场生成的表必须落 build/fetched-tables：环境里有张表 ≠ 我们声明用哪张表");
        assertFalse(script.contains("--out-dir libs/version-tables"),
                "脚本里不许再出现「生成进 libs/version-tables」的用法提示（那会让下一个人照着写回去）");
    }

    @Test
    void shippedDirectoryHasNoFileForAnEntryDeclaredAbsent() throws IOException {
        Path tablesDir = ROOT.resolve("libs/version-tables");
        VersionTables tables = VersionTables.load(tablesDir);

        List<String> offenders;
        try (Stream<Path> listing = Files.list(tablesDir)) {
            offenders = listing.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".tsv") || name.endsWith(".tsv.gz"))
                    .filter(name -> {
                        for (var entry : tables.absentTables().keySet()) {
                            if (name.startsWith(entry.replace('/', '-'))) {
                                return true;
                            }
                        }
                        return false;
                    })
                    .sorted()
                    .toList();
        }

        assertEquals(List.of(), offenders,
                "这些表在清单里声明「未随仓」，磁盘上却有文件：跑过生成步骤之后这条也要成立");
    }

    @Test
    void generatedTableIsReadableThroughItsExplicitPath() throws IOException {
        Path fetched = ROOT.resolve("build/fetched-tables");
        Path manifest = fetched.resolve("manifest.json");
        // 本地没跑生成步骤时这一条无从谈起——那是「这次没有输入」，不是「这条判据不成立」。
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(manifest),
                "本机没跑过 scripts/fetch-mojang-inputs.sh：跳过（CI 的 build 第一步会跑它）");

        VersionTables tables = VersionTables.load(fetched);
        String name = "1.20.1";
        String namespace = "mojmap";
        assertTrue(tables.hasTable(name, namespace), "生成目录里的清单必须能读出这一张表");
        assertEquals(32979, tables.table(name, namespace).table().classCount(),
                "读到的必须是那份 7436 类 + 25543 条库类名字行的表");
    }
}
