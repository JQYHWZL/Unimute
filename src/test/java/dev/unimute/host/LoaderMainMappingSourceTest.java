package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code --mappings} 那张表的**来历**必须写在判决行里：三档各自一句话，一个布尔都不够。
 *
 * <p>为什么：{@code --mappings} 收的是玩家自己的表（Fabric 安装目录里的 {@code mappings.tiny}），
 * 它的字节永远不会等于我们随仓的那份。拿它去对档案 sha 等于把「玩家用自己表」判成错误——那是误杀；
 * 但也不能让它静默进来，否则「给错表不报错」那条裂缝又开了。四档结局：
 *
 * <ul>
 *   <li>我们声明的那份（字节一致）→ {@code mappings-source=declared}；</li>
 *   <li>外部表 → {@code mappings-source=external code=MAPPING_TABLE_UNPINNED}，**判定继续**；</li>
 *   <li>名字是我们的、字节不是 → {@code REFUSED MAPPING_TABLE_SHA_MISMATCH}（退出码 1）；</li>
 *   <li>一条都没给 → {@code mappings-source=none}。</li>
 * </ul>
 */
class LoaderMainMappingSourceTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();

    /** 一张随仓、且在清单里登记过的表：拿它当「声明表」那一档的正样本。 */
    private static final String DECLARED_TABLE = "srg-intermediary-a11f5271.tiny";

    private static final String PLAYER_TABLE = String.join("\n",
            "tiny\t2\t0\tmojmap\tintermediary",
            "c\tnet/minecraft/client/Minecraft\tnet/minecraft/class_310",
            "");

    @Test
    void aTableWeDeclaredIsReportedAsDeclared(@TempDir Path directory) throws IOException {
        Path table = directory.resolve(DECLARED_TABLE);
        Files.copy(REPOSITORY_ROOT.resolve(Path.of("libs", "maps", DECLARED_TABLE)), table);

        Run run = run(directory, "--mappings", table.toString());

        String line = lineStartingWith(run, "mappings-source=");
        assertTrue(line.startsWith("mappings-source=declared file=" + DECLARED_TABLE),
                "字节与清单一致时必须说「这就是我们声明的那份」：" + line);
        assertTrue(line.contains("sha256="), "判决行要带指纹，读的人才能对账：" + line);
    }

    @Test
    void anExternalTableIsReportedWithItsCodeAndTheRunContinues(@TempDir Path directory) throws IOException {
        Path table = directory.resolve("player-mappings.tiny");
        Files.writeString(table, PLAYER_TABLE, StandardCharsets.UTF_8);

        Run run = run(directory, "--mappings", table.toString());

        String line = lineStartingWith(run, "mappings-source=");
        assertTrue(line.startsWith("mappings-source=external code=MAPPING_TABLE_UNPINNED"),
                "外部表要带码点名「未经我们声明的快照核验」：" + line);
        assertTrue(line.contains("file=player-mappings.tiny"), "要点名是哪个文件：" + line);
        assertNotEquals(LoaderMain.EXIT_REFUSED, run.code(),
                "外部表不许因为「没核过」就被当成错误：判定要继续");
        assertTrue(run.stdout().contains("host-index target-namespace"),
                "继续的证据：它走到了下一步（建索引前的命名空间自述行）\n" + run.stdout());
    }

    @Test
    void aTableNamedLikeOursButWithDifferentBytesIsRefused(@TempDir Path directory) throws IOException {
        Path table = directory.resolve(DECLARED_TABLE);
        Files.writeString(table, "tiny\t2\t0\tsrg\tintermediary\n# 被换过的表\n", StandardCharsets.UTF_8);

        Run run = run(directory, "--mappings", table.toString());

        assertEquals(LoaderMain.EXIT_REFUSED, run.code(),
                "名字是我们的、字节不是：按它算出来的名字一条都不成立，必须拒绝");
        String line = lineStartingWith(run, "REFUSED ");
        assertTrue(line.startsWith("REFUSED MAPPING_TABLE_SHA_MISMATCH"),
                "码必须是登记过的那个，且要能区分「核过了、不符」与「没核过」：" + line);
        assertTrue(line.contains("声明 sha256=") && line.contains("实际 sha256="),
                "判决行要同时给期望与实际两个值：" + line);
    }

    @Test
    void aRunWithoutAnyTableSaysSo(@TempDir Path directory) throws IOException {
        Run run = run(directory);

        assertTrue(lineStartingWith(run, "mappings-source=").startsWith("mappings-source=none"),
                "一条都没给也要留一行：「没有表」与「表不对」在日志里不能长得一样");
    }

    private record Run(int code, String stdout, String stderr) {}

    /** 只喂「表 + 宿主 jar 路径」：本用例关心的是表来历那一步，后面的失败不影响它的判决行。 */
    private static Run run(Path directory, String... leading) throws IOException {
        Path hostJar = directory.resolve("host.jar");
        if (!Files.exists(hostJar)) {
            // 真 zip：`verifyReadable` 会真的打开它，手搓一个空 EOCD 过不去（LIBRARY_JAR_UNUSABLE）。
            try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(hostJar))) {
                zip.putNextEntry(new java.util.zip.ZipEntry("META-INF/MANIFEST.MF"));
                zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        Path versionJson = directory.resolve("version.json");
        Files.writeString(versionJson, "{}", StandardCharsets.UTF_8);
        List<String> args = new ArrayList<>(List.of(leading));
        args.addAll(List.of("--version-json", versionJson.toString(), hostJar.toString()));
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(stdout, true, StandardCharsets.UTF_8);
                PrintStream err = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
            try {
                code = LoaderMain.run(args.toArray(new String[0]), out, err);
            } catch (RuntimeException unableToFinish) {
                // 本用例只关心「表来历」那一步；后面的步骤在空宿主上失败是预期的，判决行已经在 stdout 里。
                code = LoaderMain.EXIT_ERROR;
            }
        }
        return new Run(code, stdout.toString(StandardCharsets.UTF_8), stderr.toString(StandardCharsets.UTF_8));
    }

    private static String lineStartingWith(Run run, String prefix) {
        return run.stdout().lines().filter(line -> line.startsWith(prefix)).findFirst()
                .orElseThrow(() -> new AssertionError(
                        "stdout 里没有以 " + prefix + " 开头的行：\n" + run.stdout() + "\nstderr:\n" + run.stderr()));
    }
}
