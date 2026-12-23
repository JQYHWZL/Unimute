package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.preflight.version.CompatibilityJudge.Judgement;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「模组写错了」与「我们映射不出」必须是两个结论——这条用例守的就是那条分界线。
 *
 * <h2>判据只有一条</h2>
 *
 * <p>同一个制品、同一张目标表，**只翻源表那一格**：
 *
 * <ul>
 *   <li>源版本里有这个成员 → 跨版本无解（{@code XV_UNMAPPABLE_*}/观察类），<b>不许</b>记 {@code XV_CALL_MEMBER_ABSENT}；</li>
 *   <li>源版本里也没有 → 它在自己声明的版本里就写了个不存在的东西，{@code XV_CALL_MEMBER_ABSENT}（模组缺陷）；</li>
 *   <li>源版本这一格核不到（只收了类名）→ 只许「未证」，两个结论都不许下。</li>
 * </ul>
 *
 * <p>第二条是分界线的**反向断言**：只验第一条的话，一个「什么时候都判不可映射」的实现也能全绿。
 *
 * <h2>为什么还要两条 CLI 断言</h2>
 *
 * <p>{@code --from} 是新增开关，它对既有调用的影响必须是「零」：不给它时输出里不许出现任何源侧字段；
 * 给了但与目标同版本时输出必须与不给时<b>逐字节相同</b>（同版本之间没有跨版本可言）。
 */
class SourceSideExistenceTest {

    private static final String HOST = "net/minecraft/class_310";
    private static final String ABSENT_METHOD = "method_7777";
    private static final String SOURCE_VERSION = "1.20.1";
    private static final String TARGET_VERSION = "1.21.1";

    @TempDir
    Path temp;

    @Test
    void sourceHasItTargetDoesNotIsUnmappableNotModDefect() throws IOException {
        Path jar = callsAbsentMethod();
        Judgement calls = calls(tables(List.of(
                TestTables.Row.type(HOST),
                TestTables.Row.method(HOST, ABSENT_METHOD, "()V", 1))), jar);

        assertEquals(XVersionCodes.UNMAPPABLE_ONLY, calls.verdict(),
                "源版本里有、目标版本里没有：这是跨版本无解，不是它写错了");
        assertEquals(XVersionCodes.UNMAPPABLE_MEMBER_ABSENT, calls.findings().get(0).code());
        assertFalse(codes(calls).contains(XVersionCodes.CALL_MEMBER_ABSENT),
                "同一条证据不许同时记成「模组缺陷」：" + calls.findings());
        assertTrue(calls.findings().get(0).evidence().contains(SOURCE_VERSION),
                "证据行要点名源版本，否则读者无法复核：" + calls.findings().get(0).evidence());
    }

    @Test
    void sourceLacksItIsModDefect() throws IOException {
        Path jar = callsAbsentMethod();
        Judgement calls = calls(tables(List.of(TestTables.Row.type(HOST))), jar);

        assertEquals(XVersionCodes.CALLS_ABSENT_SYMBOL, calls.verdict(),
                "源版本里也没有：它在自己声明的版本里就写了个不存在的东西，这才是模组缺陷");
        assertEquals(XVersionCodes.CALL_MEMBER_ABSENT, calls.findings().get(0).code());
    }

    @Test
    void sourceNamesOnlyIsUnprovenNotADefect() throws IOException {
        Path jar = callsAbsentMethod();
        Judgement calls = calls(tables(List.of(TestTables.Row.namesOnly(HOST))), jar);

        assertEquals(XVersionCodes.CALLS_NO_ABSENT_UNPROVEN, calls.verdict(),
                "源版本这一格核不到时，唯一合法的结论是「未证」");
        assertEquals(XVersionCodes.SOURCE_UNCOVERED, calls.findings().get(0).code());
        assertNotEquals(XVersionCodes.CALLS_ABSENT_SYMBOL, calls.verdict(), "不许拿视野缺口指控制品");
        assertNotEquals(XVersionCodes.UNMAPPABLE_ONLY, calls.verdict(), "也不许凭空说「无解」");
    }

    @Test
    void withoutFromAddsNoSourceFields() throws IOException {
        Path tables = tables(List.of(TestTables.Row.type(HOST), TestTables.Row.method(HOST, ABSENT_METHOD, "()V", 1)));
        String stdout = runCli(callsAbsentMethod(), tables, null);
        assertFalse(stdout.contains(" from="), "不给 --from 时判决行不许出现源侧字段：" + stdout);
        assertFalse(stdout.contains("source=checked"), "不给 --from 时汇总行不许出现源侧计数：" + stdout);
    }

    @Test
    void sameVersionFromIsIgnored() throws IOException {
        Path tables = tables(List.of(TestTables.Row.type(HOST), TestTables.Row.method(HOST, ABSENT_METHOD, "()V", 1)));
        Path jar = callsAbsentMethod();
        assertEquals(runCli(jar, tables, null), runCli(jar, tables, TARGET_VERSION),
                "源版本与目标版本相同就没有跨版本可言：这个开关不许改变一个字节");
    }

    // ---------------------------------------------------------------- 夹具

    private Path callsAbsentMethod() throws IOException {
        return FixtureJars.jar(temp.resolve("jars"), "absent-member.jar",
                Map.of("com/example/Calls", FixtureJars.spec("com/example/Calls")
                        .call("run", new FixtureJars.Call(HOST, ABSENT_METHOD, "()V")).bytes()));
    }

    /** 一个目录里放两张表：源版本的自述由调用方给，目标版本只有那个类、没有那个成员。 */
    private Path tables(List<TestTables.Row> sourceRows) throws IOException {
        Path directory = temp.resolve("tables-" + Integer.toHexString(sourceRows.hashCode()));
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, SOURCE_VERSION, TARGET_VERSION);
        ArrayNode tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(directory, SOURCE_VERSION, sourceRows, "net/minecraft/"));
        tables.add(TestTables.tableEntry(directory, TARGET_VERSION,
                List.of(TestTables.Row.type(HOST)), "net/minecraft/"));
        TestTables.writeManifest(directory, manifest);
        return directory;
    }

    private Judgement calls(Path tables, Path jar) throws IOException {
        VersionTables set = VersionTables.load(tables);
        SymbolTable target = set.table(TARGET_VERSION, "intermediary").table();
        SymbolTable source = set.table(SOURCE_VERSION, "intermediary").table();
        return new CompatibilityJudge(target, source).judge(ArtifactScan.scan(jar)).stream()
                .filter(judgement -> judgement.id().equals(CompatibilityJudge.JUDGEMENT_CALLS))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("CALLS 判定不存在"));
    }

    private static List<String> codes(Judgement judgement) {
        List<String> codes = new ArrayList<>();
        judgement.findings().forEach(finding -> codes.add(finding.code()));
        return codes;
    }

    private String runCli(Path jar, Path tables, String from) {
        List<String> args = new ArrayList<>(List.of(
                "--artifact", jar.toString(),
                "--target", TARGET_VERSION,
                "--namespace", "intermediary",
                "--tables", tables.toString()));
        if (from != null) {
            args.add("--from");
            args.add(from);
        }
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            XVersionMain.run(args.toArray(new String[0]));
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
