package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link MappingLookupMain}：只读成员名查询入口的契约。
 *
 * <p>三条判据写死在这里，因为它们都是「看起来在跑、其实答错」的形态：
 *
 * <ol>
 *   <li><b>行数守恒</b>：每个非空入参行恰好一行输出。少了行就是「静默没答」，脚本那边会把它读成「没有这一条」；</li>
 *   <li><b>同一输入逐字节相同</b>：输出里不许有时间戳/绝对路径/哈希顺序；</li>
 *   <li><b>CLI 与库 API 同答案</b>：两个入口必须在同一输入上给出同一结论——否则生成器与产品会各信一套。</li>
 * </ol>
 */
class MappingLookupMainTest {

    private static final String TABLE = "srg-intermediary-0badf00d.tiny";

    private static final String TABLE_BODY = String.join("\n",
            "tiny\t2\t0\tsrg\tintermediary",
            "c\tnet/minecraft/src/C_1_\tnet/minecraft/class_1",
            "\tm\t()V\tf_1_\tmethod_1",
            "\tf\tI\tf_2_\tfield_2",
            "\tm\t()V\tf_dup_\tmethod_1",
            "c\tnet/minecraft/src/C_2_\tnet/minecraft/class_2",
            "\tm\t(I)V\tf_3_\tmethod_3",
            "\tm\t()V\tf_dup_\tmethod_9",
            "\tf\tLnet/minecraft/src/C_1_;\tf_4_\tfield_4",
            "");

    private String previousRepoRoot;

    /**
     * 在 {@code @BeforeEach} 里记下构建系统转发的 {@code unimute.repoRoot}：放到 {@link #isolate(Path)} 里记，
     * 第二次调用就把假路径当成「上一个值」，{@code @AfterEach} 便用它覆盖真值——同一 JVM 里后面的用例
     * 于是找不到随仓表（批次 361d 上 {@code BareNameSrgProjectionTest} 的那三条红就这么来的）。
     */
    @BeforeEach
    void captureRepoRoot() {
        previousRepoRoot = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
    }

    @AfterEach
    void reset() {
        MappingTables.resetForTest();
        System.clearProperty(MappingTables.DIR_PROPERTY);
        if (previousRepoRoot == null) {
            System.clearProperty(MappingTables.REPO_ROOT_PROPERTY);
        } else {
            System.setProperty(MappingTables.REPO_ROOT_PROPERTY, previousRepoRoot);
        }
    }

    @Test
    void everyInputLineGetsExactlyOneAnswerAndItMatchesTheLibraryApi(@TempDir Path directory) throws IOException {
        Path maps = maps(directory);
        Path lookup = directory.resolve("lookup.tsv");
        List<String> queries = List.of(
                "net/minecraft/src/C_1_\tf_1_\t()V",
                "net/minecraft/src/C_1_\tf_dup_\t()V",
                "net/minecraft/src/C_2_\tf_dup_\t()V",
                "net/minecraft/src/C_2_\tf_3_\t(I)V",
                "net/minecraft/src/C_1_\tf_2_\tI",
                "net/minecraft/src/C_2_\tf_4_\tLnet/minecraft/src/C_1_;",
                "net/minecraft/src/C_1_\tf_404_\t()V",
                "f_1_\t()V",
                "f_dup_\t()V",
                "f_404_\t()V");
        Files.write(lookup, queries, StandardCharsets.UTF_8);

        Run run = run(maps, "--lookup-file", lookup.toString());

        assertEquals(MappingLookupMain.EXIT_ANSWERED, run.code(), "全部有答案（含 ABSENT）时退出码是 0");
        assertEquals(queries.size(), run.lines().size(),
                "行数必须守恒：入参 " + queries.size() + " 行 → 输出 " + run.lines().size() + " 行（ABSENT 也是判定）");

        MappingLibrary library = MappingLibrary.openDeclared("srg", "intermediary");
        List<String> expected = new ArrayList<>();
        expected.add("net/minecraft/src/C_1_\tf_1_\t()V\tmethod_1");
        expected.add("net/minecraft/src/C_1_\tf_dup_\t()V\tmethod_1");
        expected.add("net/minecraft/src/C_2_\tf_dup_\t()V\tmethod_9");
        expected.add("net/minecraft/src/C_2_\tf_3_\t(I)V\tmethod_3");
        expected.add("net/minecraft/src/C_1_\tf_2_\tI\tfield_2");
        expected.add("net/minecraft/src/C_2_\tf_4_\tLnet/minecraft/src/C_1_;\tfield_4");
        expected.add("net/minecraft/src/C_1_\tf_404_\t()V\tABSENT");
        expected.add("f_1_\t()V\tmethod_1");
        expected.add("f_dup_\t()V\tAMBIGUOUS:2:method_1;method_9");
        expected.add("f_404_\t()V\tABSENT");
        assertEquals(expected, run.lines(), "答案本体：三列按 owner+名字+描述符精确查，两列只在全表唯一时回答");

        // CLI 与库 API 同答案：同一输入分别问两个入口，逐条比对（这就是「两个入口必须同答案」那条规矩）。
        for (int index = 0; index < queries.size(); index++) {
            String fromCli = run.lines().get(index).substring(run.lines().get(index).lastIndexOf('\t') + 1);
            String fromApi = MappingLookupMain.answer(library, "srg", "intermediary", queries.get(index))
                    .substring(MappingLookupMain.answer(library, "srg", "intermediary", queries.get(index))
                            .lastIndexOf('\t') + 1);
            assertEquals(fromApi, fromCli, "CLI 与库 API 对同一行给出不同答案：" + queries.get(index));
        }
    }

    @Test
    void theSameInputProducesByteIdenticalOutputTwice(@TempDir Path directory) throws IOException {
        Path maps = maps(directory);
        Path lookup = directory.resolve("lookup.tsv");
        Files.write(lookup, List.of(
                "net/minecraft/src/C_1_\tf_1_\t()V",
                "net/minecraft/src/C_2_\tf_3_\t(I)V",
                "f_404_\t()V"), StandardCharsets.UTF_8);

        Run first = run(maps, "--lookup-file", lookup.toString());
        Run second = run(maps, "--lookup-file", lookup.toString());

        assertEquals(first.stdout(), second.stdout(), "同一输入两次运行必须逐字节相同（不许时间戳、绝对路径、哈希顺序）");
        assertTrue(first.stdout().indexOf(directory.toString()) < 0,
                "输出里不许出现绝对路径：" + first.stdout());
    }

    @Test
    void anAbsentTableIsRefusedWithItsRegisteredCode(@TempDir Path directory) throws IOException {
        Path empty = directory.resolve("no-maps");
        Files.createDirectories(empty);
        isolate(directory);

        Run run = run(empty, "--lookup-file", directory.resolve("whatever.tsv").toString());

        assertEquals(MappingLookupMain.EXIT_REFUSED, run.code(), "表不可用是拒绝，不是「全部 ABSENT」");
        assertEquals(MappingTables.ABSENT_CODE, codeOf(run.lines().get(0)), "必须带登记过的码出去");
    }

    private Path maps(Path directory) throws IOException {
        Path maps = directory.resolve("maps");
        Files.createDirectories(maps);
        Files.writeString(maps.resolve(TABLE), TABLE_BODY, StandardCharsets.UTF_8);
        String sha = MappingTables.sha256(TABLE_BODY.getBytes(StandardCharsets.UTF_8));
        String manifest = """
                {
                  "formatVersion": 1,
                  "tables": [
                    {"file": "%s",
                     "sha256": "%s",
                     "version": "1.20.1",
                     "namespaces": ["srg", "intermediary"],
                     "from": "srg",
                     "to": "intermediary",
                     "coverage": ["net/minecraft/"],
                     "rows": {"classes": 2, "members": 5},
                     "source": {"generator": "test"}}
                  ]
                }
                """.formatted(TABLE, sha);
        Files.writeString(maps.resolve(MappingLibrary.MANIFEST_FILE), manifest, StandardCharsets.UTF_8);
        isolate(directory);
        return maps;
    }

    /** 把仓库根指到不存在的目录：产品默认入口就不会去读本仓的 `libs/maps`，用例只看到自己那份夹具。 */
    private void isolate(Path directory) {
        System.setProperty(MappingTables.REPO_ROOT_PROPERTY, directory.resolve("no-repo").toString());
        MappingTables.resetForTest();
    }

    private record Run(int code, String stdout) {

        List<String> lines() {
            return stdout.lines().toList();
        }
    }

    private static Run run(Path maps, String... extra) {
        List<String> args = new ArrayList<>(List.of("--from", "srg", "--to", "intermediary",
                "--maps-dir", maps.toString()));
        args.addAll(List.of(extra));
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(stdout, true, StandardCharsets.UTF_8);
                PrintStream err = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
            code = MappingLookupMain.run(args.toArray(new String[0]), out, err);
        }
        return new Run(code, stdout.toString(StandardCharsets.UTF_8));
    }

    private static String codeOf(String refusedLine) {
        String head = refusedLine.startsWith("REFUSED ") ? refusedLine.substring("REFUSED ".length()) : refusedLine;
        int colon = head.indexOf(':');
        return colon < 0 ? head : head.substring(0, colon);
    }
}
