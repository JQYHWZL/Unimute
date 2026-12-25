package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 四档的判据用例：<b>每一档一条正例 + 一条反例</b>，外加输入白名单与账本的拒绝面。
 *
 * <h2>为什么反例与正例一样重要</h2>
 *
 * <p>只验正例会放过「什么时候都判同一档」的实现：那种实现上，所有正例都是绿的，而没有一条会红。
 * 所以每一档都配一条**必须不落本档**的用例，并且把「为什么不该落」写在断言消息里——读失败消息的人
 * 不需要翻文档就知道错在哪。
 *
 * <h2>为什么每条用例都只翻一个变量</h2>
 *
 * <p>同一份源表、同一张目标表，只有目标侧那一格不同（改名 / 多候选 / 搬父类 / 换描述符 / 消失）。
 * 差一个变量才证明判据认的是那个变量，而不是别的什么。
 *
 * <p>{@code everyRegisteredTierCodeHasAProducer} 是「登记一个码就要有产出点」的执行版本：
 * 用例少一个，{@link TierCodes#all()} 与实产出的差集就会红并点名是哪个码。
 */
class ConversionTierJudgeTest {

    private static final String HOST = "net/minecraft/class_310";
    private static final String SUPER = "net/minecraft/class_SUPER";
    private static final String MEMBER = "method_1550";
    private static final String DESCRIPTOR = "()V";
    private static final String FROM = "1.20.1";
    private static final String TO = "1.21.1";
    private static final String PREFIX = "net/minecraft/";

    @TempDir
    Path temp;

    // ---------------------------------------------------------------- 四档：正例 / 反例

    @Test
    void eachTierHasOnePositiveAndOneNegativeCase() throws IOException {
        assertEquals(TierCodes.INCREMENT, increment().tier(),
                "增量：目标类里同签名唯一改名候选，必须判增量");
        assertNotEquals(TierCodes.INCREMENT, notUnique().tier(),
                "反例：同签名有两个候选时不许判增量——挑一个就是把错误钉进读数");

        assertEquals(TierCodes.SEMI_INCREMENT_MECHANICAL, moved().tier(),
                "半增量：声明处搬到父类，名字与描述符不变，必须判半增量（机械适配）");
        assertNotEquals(TierCodes.SEMI_INCREMENT_MECHANICAL, unsigned().tier(),
                "反例：描述符变了、又没有签字行时不许判半增量——新参数填什么必须有人签字");

        assertEquals(TierCodes.VANILLA_CHANGE, vanillaChange().tier(),
                "可映射：目标里没有，但原版改动账对上了一条，必须判可映射");
        assertNotEquals(TierCodes.VANILLA_CHANGE, noVanillaRow().tier(),
                "反例：账本里没有这一条时不许判可映射——那与猜没有区别");

        assertEquals(TierCodes.UNMAPPABLE, noVanillaRow().tier(),
                "不可映射：源侧有、目标侧没有、账本也没有，就是无解");
        assertNotEquals(TierCodes.UNMAPPABLE, modDefect().tier(),
                "反例：源侧本来就没有时是模组缺陷，不是无解——这两档混起来就把责任推给了模组");
    }

    @Test
    void carryWhenTargetStillHasItUnchanged() throws IOException {
        TierVerdict verdict = classify(inputs(pair("carry",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)))));
        assertEquals(TierCodes.CARRY, verdict.tier());
        assertFalse(verdict.hasTarget(), "沿用的档位不该给出新目标");
    }

    @Test
    void vanillaChangeCarriesMappingSourceWithFingerprint() throws IOException {
        TierVerdict verdict = vanillaChange();
        assertTrue(verdict.mappingSource().contains("sha256="),
                "可映射这一档必须写出映射表来源的指纹：" + verdict.mappingSource());
        assertTrue(verdict.mappingSource().contains(FROM + "->" + TO),
                "来源要写明是哪一版到哪一版：" + verdict.mappingSource());
        assertTrue(verdict.hasTarget(), "可映射要给出替代目标");
    }

    /** 真实数据：随仓的两张表 + 随仓的第一份原版更改账，T3 必须真的产出一次。 */
    @Test
    void vanillaChangeOnShippedTablesAndShippedLedger() throws IOException {
        VersionTables set = VersionTables.load(Path.of("libs/version-tables"));
        SymbolTable source = set.table("1.20.1", "mojmap").table();
        SymbolTable target = set.table("1.21.1", "mojmap").table();
        VanillaChangeLedger ledger = VanillaChangeLedger.read(
                Path.of("libs/version-tables/vanilla-changes/1.20.1__1.21.1/rows.tsv"));
        ConversionTierJudge judge = new ConversionTierJudge(TierInputs.of(source, target, ledger));
        TierVerdict verdict = judge.classify(new ConversionTierJudge.Demand(
                ArtifactScan.KIND_METHOD,
                "net/minecraft/world/entity/Entity",
                "getEyeHeight",
                "(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F",
                "test#run()V"));
        assertEquals(TierCodes.VANILLA_CHANGE, verdict.tier(),
                "1.21.1 里三参 getEyeHeight 没了，账本指到单参重载：这一档必须真的能产出");
        assertTrue(verdict.mappingSource().contains("OFFICIAL_MAPPINGS"),
                "来源要写出证据种类：" + verdict.mappingSource());
        assertTrue(verdict.mappingSource().contains("f9cb15c8"),
                "来源要写出证据文件的指纹前缀：" + verdict.mappingSource());
    }

    // ---------------------------------------------------------------- 视野

    @Test
    void sourcePrefixNotCoveredIsUnprovenNotADefect() throws IOException {
        TierVerdict verdict = classify(inputs(pair("source-uncovered",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST)), "com/example/", PREFIX)));
        assertEquals(TierCodes.UNPROVEN, verdict.tier(), "源侧核不到时只能记未证");
        assertEquals(TierCodes.SOURCE_UNCOVERED, verdict.code());
    }

    @Test
    void targetPrefixNotCoveredIsUnprovenNotAbsent() throws IOException {
        Path dir = temp.resolve("target-uncovered");
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, FROM, TO);
        ArrayNode tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(dir, FROM,
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)), PREFIX));
        tables.add(TestTables.tableEntry(dir, TO, List.of(TestTables.Row.type(HOST)), "com/example/"));
        TestTables.writeManifest(dir, manifest);
        TierVerdict verdict = classify(inputs(dir));
        assertEquals(TierCodes.UNPROVEN, verdict.tier(), "目标侧核不到时不许说「不存在」");
        assertEquals(TierCodes.TARGET_UNCOVERED, verdict.code());
    }

    // ---------------------------------------------------------------- 输入白名单（执行器）

    @Test
    void corpusInputIsRejectedWithACode() throws IOException {
        TierInputs pair = inputs(pair("whitelist",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR))));
        TierInputs.Input corpus = new TierInputs.Input("corpus references", TierInputs.Source.CORPUS_REFERENCES,
                "scripts/corpus-1201.tsv", "0".repeat(64));
        String code = rejectionCode(() -> TierInputs.from(List.of(corpus), pair.source(), pair.target(), null));
        assertEquals(TierCodes.INPUT_NOT_WHITELISTED, code,
                "白名单外的输入必须带码拒绝，不许静默放行");
    }

    @Test
    void incompleteInputsAreRejected() throws IOException {
        TierInputs pair = inputs(pair("incomplete",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR))));
        assertEquals(TierCodes.INPUT_INCOMPLETE,
                rejectionCode(() -> TierInputs.from(List.of(), pair.source(), null, null)));
        assertEquals(TierCodes.INPUT_INCOMPLETE,
                rejectionCode(() -> TierInputs.of(pair.source(), pair.source(), null)),
                "源表与目标表是同一张时也不许判四档");
    }

    // ---------------------------------------------------------------- 账本的拒绝面

    @Test
    void malformedLedgerRowIsRejected() throws IOException {
        Path dir = temp.resolve("ledger-malformed");
        Files.createDirectories(dir);
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger, "METHOD\t" + HOST + "\t" + MEMBER + "\n", StandardCharsets.UTF_8);
        assertEquals(TierCodes.LEDGER_REJECTED, rejectionCode(() -> VanillaChangeLedger.read(ledger)),
                "列数不对的账本要整份拒，不许跳过坏行");
    }

    @Test
    void ledgerWithWrongEvidenceFingerprintIsRejected() throws IOException {
        Path dir = temp.resolve("ledger-stale");
        Files.createDirectories(dir);
        Path evidence = dir.resolve("evidence.diff");
        Files.writeString(evidence, "real bytes", StandardCharsets.UTF_8);
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger, row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "renamed", DESCRIPTOR,
                "0".repeat(64), "evidence.diff"), StandardCharsets.UTF_8);
        assertEquals(TierCodes.LEDGER_STALE, rejectionCode(() -> VanillaChangeLedger.read(ledger)),
                "证据指纹对不上时必须中止：拿着被换掉的证据作答比没有证据更坏");
    }

    @Test
    void ledgerWithTwoTargetsForOneSourceIsRejected() throws IOException {
        Path dir = temp.resolve("ledger-conflict");
        Files.createDirectories(dir);
        Path evidence = dir.resolve("evidence.diff");
        Files.writeString(evidence, "real bytes", StandardCharsets.UTF_8);
        String sha = VersionTables.sha256(Files.readAllBytes(evidence));
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger,
                row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "alpha", DESCRIPTOR, sha, "evidence.diff")
                        + row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "beta", DESCRIPTOR, sha, "evidence.diff"),
                StandardCharsets.UTF_8);
        assertEquals(TierCodes.ROW_CONFLICT, rejectionCode(() -> VanillaChangeLedger.read(ledger)),
                "同一个源符号两条不同目标时不许挑一条");
    }

    @Test
    void ledgerRowPointingAtAMissingTargetIsRejectedAtClassify() throws IOException {
        Path dir = pair("ledger-dangling",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST)));
        Path evidence = dir.resolve("evidence.diff");
        Files.writeString(evidence, "real bytes", StandardCharsets.UTF_8);
        String sha = VersionTables.sha256(Files.readAllBytes(evidence));
        Path ledgerFile = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledgerFile,
                row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "nowhere", DESCRIPTOR, sha, "evidence.diff"),
                StandardCharsets.UTF_8);
        VanillaChangeLedger ledger = VanillaChangeLedger.read(ledgerFile);
        TierInputs inputs = inputs(dir, ledger);
        assertEquals(TierCodes.LEDGER_STALE,
                rejectionCode(() -> classify(inputs)),
                "账本指向的目标在目标表里不存在时，是我们自己的账坏了（LOADER_DEFECT），不许降级成「无解」");
    }

    // ---------------------------------------------------------------- 覆盖：登记即产出

    @Test
    void everyRegisteredTierCodeHasAProducer() throws IOException {
        TreeSet<String> produced = new TreeSet<>();
        note(produced, carry());
        note(produced, increment());
        note(produced, notUnique());
        note(produced, moved());
        note(produced, unsigned());
        note(produced, vanillaChange());
        note(produced, noVanillaRow());
        note(produced, modDefect());
        note(produced, sourceUncovered());
        note(produced, targetUncovered());
        TierInputs pair = inputs(pair("codes",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR))));
        TierInputs.Input corpus = new TierInputs.Input("corpus", TierInputs.Source.CORPUS_REFERENCES,
                "corpus.tsv", "0".repeat(64));
        produced.add(rejectionCode(() -> TierInputs.from(List.of(corpus), pair.source(), pair.target(), null)));
        produced.add(rejectionCode(() -> TierInputs.from(List.of(), pair.source(), null, null)));
        produced.add(malformedLedgerCode());
        produced.add(staleLedgerCode());
        produced.add(conflictLedgerCode());
        assertEquals(TierCodes.all(), produced,
                "码表与产出点对不上：缺的是 " + difference(TierCodes.all(), produced)
                        + "，多出来的是 " + difference(produced, TierCodes.all()));
    }

    /** 一条结论同时登记它的档与它的码（同一族里两者可能是不同的常量，例如 UNMAPPABLE 的成因码）。 */
    private static void note(TreeSet<String> produced, TierVerdict verdict) {
        produced.add(verdict.tier());
        if (verdict.code().startsWith("XV_TIER_")) {
            produced.add(verdict.code());
        }
    }

    // ---------------------------------------------------------------- 夹具

    private TierVerdict carry() throws IOException {
        return classify(inputs(pair("carry-case",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)))));
    }

    /** 正例：目标类里同签名唯一改名候选。 */
    private TierVerdict increment() throws IOException {
        return classify(inputs(pair("increment",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method("renamed", DESCRIPTOR)))));
    }

    /** 反例：同签名两个候选。 */
    private TierVerdict notUnique() throws IOException {
        return classify(inputs(pair("not-unique",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method("alpha", DESCRIPTOR), method("beta", DESCRIPTOR)))));
    }

    /** 正例：声明处搬到了父类，名字与描述符不变。 */
    private TierVerdict moved() throws IOException {
        return classify(inputs(pair("moved",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.classWith(HOST, SUPER, "-"), TestTables.Row.type(SUPER),
                        method(SUPER, MEMBER, DESCRIPTOR)))));
    }

    /** 反例：同名但描述符变了，没有签字行。 */
    private TierVerdict unsigned() throws IOException {
        return classify(inputs(pair("unsigned",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method(MEMBER, "(I)V")))));
    }

    /** 正例：账本对上一条替代目标（证据文件与指纹都真）。 */
    private TierVerdict vanillaChange() throws IOException {
        Path dir = pair("vanilla-change",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST), method("replacement", DESCRIPTOR)));
        Path evidence = dir.resolve("evidence.diff");
        Files.writeString(evidence, "client jar diff bytes", StandardCharsets.UTF_8);
        String sha = VersionTables.sha256(Files.readAllBytes(evidence));
        Path ledgerFile = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledgerFile,
                row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "replacement", DESCRIPTOR, sha, "evidence.diff"),
                StandardCharsets.UTF_8);
        return classify(inputs(dir, VanillaChangeLedger.read(ledgerFile)));
    }

    /** 正例（不可映射）：账本在，但没有这一条。 */
    private TierVerdict noVanillaRow() throws IOException {
        Path dir = pair("no-vanilla-row",
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                List.of(TestTables.Row.type(HOST)));
        Path evidence = dir.resolve("evidence.diff");
        Files.writeString(evidence, "bytes", StandardCharsets.UTF_8);
        String sha = VersionTables.sha256(Files.readAllBytes(evidence));
        Path ledgerFile = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledgerFile,
                row("METHOD", HOST, "other_member", "()V", "METHOD", HOST, "other_member2", "()V", sha, "evidence.diff"),
                StandardCharsets.UTF_8);
        return classify(inputs(dir, VanillaChangeLedger.read(ledgerFile)));
    }

    /** 反例（不可映射）：源侧本来就没有。 */
    private TierVerdict modDefect() throws IOException {
        return classify(inputs(pair("mod-defect",
                List.of(TestTables.Row.type(HOST)),
                List.of(TestTables.Row.type(HOST)))));
    }

    private TierVerdict sourceUncovered() throws IOException {
        Path dir = temp.resolve("source-uncovered-case");
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, FROM, TO);
        ArrayNode tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(dir, FROM, List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)),
                "com/example/"));
        tables.add(TestTables.tableEntry(dir, TO, List.of(TestTables.Row.type(HOST)), PREFIX));
        TestTables.writeManifest(dir, manifest);
        return classify(inputs(dir));
    }

    private TierVerdict targetUncovered() throws IOException {
        Path dir = temp.resolve("target-uncovered-case");
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, FROM, TO);
        ArrayNode tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(dir, FROM,
                List.of(TestTables.Row.type(HOST), method(MEMBER, DESCRIPTOR)), PREFIX));
        tables.add(TestTables.tableEntry(dir, TO, List.of(TestTables.Row.type(HOST)), "com/example/"));
        TestTables.writeManifest(dir, manifest);
        return classify(inputs(dir));
    }

    private String malformedLedgerCode() throws IOException {
        Path dir = temp.resolve("ledger-malformed-case");
        Files.createDirectories(dir);
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger, "METHOD\t" + HOST + "\n", StandardCharsets.UTF_8);
        return rejectionCode(() -> VanillaChangeLedger.read(ledger));
    }

    private String staleLedgerCode() throws IOException {
        Path dir = temp.resolve("ledger-stale-case");
        Files.createDirectories(dir);
        Path evidence = dir.resolve("evidence2.diff");
        Files.writeString(evidence, "real bytes", StandardCharsets.UTF_8);
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger,
                row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "renamed", DESCRIPTOR,
                        "1".repeat(64), "evidence2.diff"),
                StandardCharsets.UTF_8);
        return rejectionCode(() -> VanillaChangeLedger.read(ledger));
    }

    private String conflictLedgerCode() throws IOException {
        Path dir = temp.resolve("ledger-conflict-case");
        Files.createDirectories(dir);
        Path evidence = dir.resolve("evidence3.diff");
        Files.writeString(evidence, "real bytes", StandardCharsets.UTF_8);
        String sha = VersionTables.sha256(Files.readAllBytes(evidence));
        Path ledger = dir.resolve("vanilla-changes.tsv");
        Files.writeString(ledger,
                row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "alpha", DESCRIPTOR, sha, "evidence3.diff")
                        + row("METHOD", HOST, MEMBER, DESCRIPTOR, "METHOD", HOST, "beta", DESCRIPTOR, sha, "evidence3.diff"),
                StandardCharsets.UTF_8);
        return rejectionCode(() -> VanillaChangeLedger.read(ledger));
    }

    // ---------------------------------------------------------------- 工具

    private static TestTables.Row method(String name, String descriptor) {
        return TestTables.Row.method(HOST, name, descriptor, 1);
    }

    private static TestTables.Row method(String owner, String name, String descriptor) {
        return TestTables.Row.method(owner, name, descriptor, 1);
    }

    private Path pair(String name, List<TestTables.Row> sourceRows, List<TestTables.Row> targetRows,
            String... prefixes) throws IOException {
        Path dir = temp.resolve(name);
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, FROM, TO);
        ArrayNode tables = manifest.putArray("tables");
        String sourcePrefix = prefixes.length > 0 ? prefixes[0] : PREFIX;
        String targetPrefix = prefixes.length > 1 ? prefixes[1] : PREFIX;
        tables.add(TestTables.tableEntry(dir, FROM, sourceRows, sourcePrefix));
        tables.add(TestTables.tableEntry(dir, TO, targetRows, targetPrefix));
        TestTables.writeManifest(dir, manifest);
        return dir;
    }

    private TierInputs inputs(Path directory) throws IOException {
        return inputs(directory, null);
    }

    private TierInputs inputs(Path directory, VanillaChangeLedger ledger) throws IOException {
        VersionTables set = VersionTables.load(directory);
        return TierInputs.of(set.table(FROM, "intermediary").table(), set.table(TO, "intermediary").table(), ledger);
    }

    private TierVerdict classify(TierInputs inputs) {
        return new ConversionTierJudge(inputs).classify(
                new ConversionTierJudge.Demand(ArtifactScan.KIND_METHOD, HOST, MEMBER, DESCRIPTOR, "test#run()V"));
    }

    /** 账本一行（13 列）。 */
    private static String row(String fromKind, String fromOwner, String fromName, String fromDescriptor,
            String toKind, String toOwner, String toName, String toDescriptor, String sha, String artifact) {
        return String.join("\t", fromKind, fromOwner, fromName, fromDescriptor,
                toKind, toOwner, toName, toDescriptor, "CLIENT_JAR_DIFF", artifact, sha, FROM, TO) + "\n";
    }

    /** 拒绝面的动作：{@code VanillaChangeLedger#read} 会抛 {@code IOException}，所以这个接口允许它。 */
    @FunctionalInterface
    private interface CheckedAction {
        void run() throws IOException;
    }

    /**
     * 跑一步、取它的拒绝码。
     *
     * <p>{@code IOException} **不在这里捕获**：读不到文件是「测试环境/输入有问题」，与「判据给错了码」
     * 是两件事；把它折成断言失败会把前者误报成后者，而这正是本仓记过的错法。
     */
    private static String rejectionCode(CheckedAction action) throws IOException {
        try {
            action.run();
        } catch (TierInputs.Rejected rejected) {
            return rejected.code();
        }
        throw new AssertionError("这一步本该被拒绝，却通过了");
    }

    private static List<String> difference(java.util.Set<String> left, java.util.Set<String> right) {
        TreeSet<String> copy = new TreeSet<>(left);
        copy.removeAll(right);
        return List.copyOf(copy);
    }
}
