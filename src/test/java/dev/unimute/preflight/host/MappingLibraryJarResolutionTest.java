package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * **从 jar 内读到表并答对**：发行物的真实形态是 `unimute-loader.jar` 里带 {@code META-INF/unimute/maps/}，
 * 而开发树里表在 {@code libs/maps/}。这两条路读到的必须是同一份字节、给出同一个答案。
 *
 * <p>为什么不能只验「文件在包里」：那回答的是打包脚本有没有 `cp`，不回答读的人能不能打开它。
 * 所以这里**造一个真 jar**（与 {@code scripts/loader-dist.sh} 同一布局：语义清单 + 表 + 指纹清单），
 * 然后让产品入口自己去读——`MappingLibrary` 读表、`MappingLookupMain` 答名字，两边都要与仓内那份一致。
 *
 * <p>还有一条：发行物按策略只打一部分表（`loader-dist.sh` 明确跳过零运行期读者的两份）。
 * 于是「清单首选那份没在包里」是**常态**而不是异常——选表必须退到同版本里另一张真的在的表，
 * 并把这件事印出来（见第三个用例）。
 */
class MappingLibraryJarResolutionTest {

    private static final Path REPOSITORY_ROOT = ClauseRegistry.resolveRepositoryRoot();

    private static final Path REPO_MAPS = REPOSITORY_ROOT.resolve(Path.of("libs", "maps"));

    /** 一份随仓表：拿它的真字节进 jar，答案才能与仓内那份逐字相同。 */
    private static final String TABLE = "srg-intermediary-a11f5271.tiny";

    /** 三列表：发行物里另有一条「同版本、含 mojmap+intermediary」的路，用来验退路。 */
    private static final String WIDE_TABLE = "official-mojmap-intermediary-d725f882.tiny";

    private String previousJar;

    private String previousRepoRoot;

    private String previousDir;

    @BeforeEach
    void captureProperties() {
        MappingLibrary.resetNoticesForTest();
        // 进程内全局属性一律在这里存、在 @AfterEach 里还原：放夹具里会在第二次调用时把假路径当上一个值。
        previousJar = System.getProperty(MappingTables.JAR_PROPERTY);
        previousRepoRoot = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        previousDir = System.getProperty(MappingTables.DIR_PROPERTY);
    }

    @AfterEach
    void reset() {
        MappingTables.resetForTest();
        MappingLibrary.resetNoticesForTest();
        restore(MappingTables.JAR_PROPERTY, previousJar);
        restore(MappingTables.REPO_ROOT_PROPERTY, previousRepoRoot);
        restore(MappingTables.DIR_PROPERTY, previousDir);
    }

    @Test
    void theTableIsReadFromInsideTheJarAndCarriesTheSameBytes(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, List.of(TABLE));

        MappingLibrary library = openFromJar(directory, jar, "srg", "intermediary");

        assertEquals(
                sha256(REPO_MAPS.resolve(TABLE)),
                library.table().sha256(),
                "从 jar 里读到的那份必须与仓内同名文件逐字节一致（sha 是唯一判据）");
        assertEquals(List.of("srg", "intermediary"), library.table().namespaces(),
                "命名空间取自表头，不取调用方喂的");
        assertTrue(
                library.project("srg", "intermediary", "net/minecraft/src/C_5264_").isPresent(),
                "从 jar 里读到的表要真的能查：这是「读到了」而不是「文件在包里」");
    }

    @Test
    void theCliAnswersTheSameFromInsideTheJarAsFromTheRepository(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, List.of(TABLE));
        Path lookup = directory.resolve("lookup.tsv");
        List<String> queries = List.of(
                "net/minecraft/src/C_5264_\tf_279569_\tLnet/minecraft/src/C_5264_;",
                "net/minecraft/src/C_5264_\tf_404_\tI");
        Files.write(lookup, queries, StandardCharsets.UTF_8);

        List<String> fromJar = runCli(directory, "--maps-jar", jar.toString(), lookup);
        List<String> fromRepo = runCli(directory, "--repo-root", REPOSITORY_ROOT.toString(), lookup);

        assertEquals(fromRepo, fromJar,
                "同一份表，从 jar 里读与从仓内读必须给出逐字相同的答案：\n jar=" + fromJar + "\nrepo=" + fromRepo);
        assertEquals(queries.size(), fromJar.size(), "行数守恒（ABSENT 也是判定行）");
    }

    @Test
    void aDeclaredTableTheArtifactDoesNotShipFallsBackToAnotherTableOfTheSamePair(@TempDir Path directory)
            throws IOException {
        // 包里**没有** `mojmap-intermediary-*.tiny`（loader-dist 按策略跳过它），只有三列那张。
        Path jar = jar(directory, List.of(WIDE_TABLE));

        MappingLibrary library = openFromJar(directory, jar, "mojmap", "intermediary");

        assertEquals(WIDE_TABLE, library.table().file(),
                "清单首选那份没随包时必须退到同版本里另一张**真的在**、且含同一组命名空间的表（否则 dist 里"
                        + "官方名投影整片失效，症状却是「模组的目标类不存在」）");
        assertEquals(
                library.project("mojmap", "intermediary", "net/minecraft/client/Minecraft").orElse(""),
                "net/minecraft/class_310",
                "退到的那张表也要真的答得对（三列表的 mojmap→intermediary 那一对）");
        List<String> notices = MappingLibrary.fallbackNotices();
        assertEquals(1, notices.size(), "退表要留一条记录给启动摘要：" + notices);
        assertTrue(notices.get(0).contains("reason=declared-but-not-shipped")
                        && notices.get(0).contains("requested=mojmap-intermediary-a577a487.tiny")
                        && notices.get(0).contains("used=" + WIDE_TABLE),
                "记录要点名「首选哪张、用了哪张、为什么」：" + notices);
    }

    private MappingLibrary openFromJar(Path directory, Path jar, String from, String to) throws IOException {
        System.setProperty(MappingTables.JAR_PROPERTY, jar.toString());
        System.setProperty(MappingTables.REPO_ROOT_PROPERTY, directory.resolve("no-repo").toString());
        System.clearProperty(MappingTables.DIR_PROPERTY);
        MappingTables.resetForTest();
        return MappingLibrary.openDeclared(from, to);
    }

    private List<String> runCli(Path directory, String which, String value, Path lookup) {
        if (which.equals("--maps-jar")) {
            System.setProperty(MappingTables.JAR_PROPERTY, value);
            System.setProperty(MappingTables.REPO_ROOT_PROPERTY, directory.resolve("no-repo").toString());
            System.clearProperty(MappingTables.DIR_PROPERTY);
        } else {
            System.clearProperty(MappingTables.JAR_PROPERTY);
            System.setProperty(MappingTables.REPO_ROOT_PROPERTY, value);
            System.clearProperty(MappingTables.DIR_PROPERTY);
        }
        MappingTables.resetForTest();
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        try (PrintStream out = new PrintStream(stdout, true, StandardCharsets.UTF_8);
                PrintStream err = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
            MappingLookupMain.run(new String[] {
                "--from", "srg", "--to", "intermediary", "--version", "1.20.1",
                "--lookup-file", lookup.toString()
            }, out, err);
        }
        return stdout.toString(StandardCharsets.UTF_8).lines().toList();
    }

    /**
     * 造一个与发行物同布局的 jar：`META-INF/unimute/maps/{manifest.json, *.tiny}` + `META-INF/unimute-maps.properties`。
     * 表取**真字节**（从 `libs/maps` 拷），清单也取仓内那份——于是「jar 内答案 == 仓内答案」是可判的。
     */
    private static Path jar(Path directory, List<String> tables) throws IOException {
        Path jar = directory.resolve("unimute-loader.jar");
        String manifest = Files.readString(REPO_MAPS.resolve(MappingLibrary.MANIFEST_FILE), StandardCharsets.UTF_8);
        StringBuilder pins = new StringBuilder("dir=META-INF/unimute/maps/\n");
        pins.append("count=").append(tables.size()).append('\n');
        long total = 0;
        List<String> lines = new ArrayList<>();
        for (String table : tables) {
            byte[] bytes = Files.readAllBytes(REPO_MAPS.resolve(table));
            total += bytes.length;
            lines.add("map." + table + "=" + sha256(REPO_MAPS.resolve(table)) + " " + bytes.length);
        }
        pins.append("total.bytes=").append(total).append('\n');
        lines.forEach(line -> pins.append(line).append('\n'));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            entry(zip, "META-INF/unimute/maps/" + MappingLibrary.MANIFEST_FILE,
                    manifest.getBytes(StandardCharsets.UTF_8));
            for (String table : tables) {
                entry(zip, "META-INF/unimute/maps/" + table, Files.readAllBytes(REPO_MAPS.resolve(table)));
            }
            entry(zip, "META-INF/unimute-maps.properties", pins.toString().getBytes(StandardCharsets.UTF_8));
        }
        return jar;
    }

    private static void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(Path file) throws IOException {
        return MappingTables.sha256(Files.readAllBytes(file));
    }

    private static void restore(String property, String value) {
        if (value == null) {
            System.clearProperty(property);
        } else {
            System.setProperty(property, value);
        }
    }
}
