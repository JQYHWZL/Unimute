package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 补丁成员档（第二类垫片）的判据用例：正例与反例逐条对着，码表与产出点对账。
 *
 * <p>核心两件事：① 源侧补丁台账里的成员必须被认出来，不能落到 {@code MOD_DEFECT}；
 * ② 目标两侧都查不到时候落 {@code PATCH_UNMAPPABLE}（无解，不是模组缺陷）。
 */
class PatchMemberTierTest {

    private static final String HOST = "net/minecraft/class_310";
    private static final String MEMBER = "method_1550";
    private static final String DESCRIPTOR = "()V";
    private static final String FROM = "1.20.1";
    private static final String TO = "1.21.1";
    private static final String PREFIX = "net/minecraft/";

    @TempDir
    Path temp;

    @Test
    void sourcePatchMemberWithExactTargetPatchIsCarry() throws IOException {
        TierVerdict verdict = classify(pair("carry", List.of(), List.of()), List.of(sourceRow(MEMBER, DESCRIPTOR)),
                List.of(targetRow(MEMBER, DESCRIPTOR)));
        assertEquals(PatchTierCodes.PATCH_CARRY, verdict.tier());
        assertEquals(PatchTierCodes.PATCH_CARRY, verdict.code());
        assertNotEquals(TierCodes.MOD_DEFECT, verdict.tier(),
                "补丁成员绝不能因为原版表没有就被判成模组缺陷");
        assertTrue(verdict.evidence().contains("canonical_patch_id=CP-0001"),
                "证据里要带 UNIM-418 的规范补丁 id：" + verdict.evidence());
    }

    @Test
    void sourcePatchMemberMissingInTargetIsUnmappableNotModDefect() throws IOException {
        TierVerdict verdict = classify(pair("gone", List.of(), List.of()), List.of(sourceRow(MEMBER, DESCRIPTOR)),
                List.of());
        assertEquals(PatchTierCodes.PATCH_UNMAPPABLE, verdict.tier());
        assertEquals(TierCodes.NO_VANILLA_ROW, verdict.code());
        assertNotEquals(TierCodes.MOD_DEFECT, verdict.tier());
    }

    @Test
    void sourcePatchMemberAbsorbedByVanillaIsNowVanilla() throws IOException {
        Path dir = pair("vanilla", List.of(), List.of(method(HOST, MEMBER, DESCRIPTOR)));
        TierVerdict verdict = classify(dir, List.of(sourceRow(MEMBER, DESCRIPTOR)), List.of());
        assertEquals(PatchTierCodes.PATCH_NOW_VANILLA, verdict.tier());
    }

    @Test
    void sourcePatchMemberRenamedInTargetIsIncrement() throws IOException {
        Path dir = pair("increment", List.of(), List.of());
        TierVerdict verdict = classify(dir, List.of(sourceRow(MEMBER, DESCRIPTOR)),
                List.of(targetRow("method_9999", DESCRIPTOR)));
        assertEquals(PatchTierCodes.PATCH_INCREMENT, verdict.tier());
        assertEquals(HOST + "#method_9999" + DESCRIPTOR, verdict.target());
    }

    @Test
    void missingSourcePatchLedgerIsUncoveredNotModDefect() throws IOException {
        Path dir = pair("source-uncovered", List.of(), List.of());
        VersionTables set = VersionTables.load(dir);
        TierInputs inputs = TierInputs.of(set.table(FROM, "intermediary").table(),
                set.table(TO, "intermediary").table(), null, null,
                PatchLedger.read(writeLedger("target", List.of(targetRow(MEMBER, DESCRIPTOR)))));
        TierVerdict verdict = new ConversionTierJudge(inputs).classify(demand());
        assertEquals(PatchTierCodes.PATCH_SOURCE_UNCOVERED, verdict.tier());
        assertNotEquals(TierCodes.MOD_DEFECT, verdict.tier());
    }

    @Test
    void missingTargetPatchLedgerIsTargetUncovered() throws IOException {
        Path dir = pair("target-uncovered", List.of(), List.of());
        VersionTables set = VersionTables.load(dir);
        TierInputs inputs = TierInputs.of(set.table(FROM, "intermediary").table(),
                set.table(TO, "intermediary").table(), null,
                PatchLedger.read(writeLedger("source", List.of(sourceRow(MEMBER, DESCRIPTOR)))), null);
        TierVerdict verdict = new ConversionTierJudge(inputs).classify(demand());
        assertEquals(PatchTierCodes.PATCH_TARGET_UNCOVERED, verdict.tier());
    }

    @Test
    void canonicalPatchTableFillsFunctionId() throws IOException {
        Path dir = temp.resolve("canonical");
        Files.createDirectories(dir);
        Path ledger = dir.resolve("patched-ledger-1.20.1.tsv");
        Files.writeString(ledger, "kind\tsubject\nPATCHED_ONLY_MEMBER\t" + HOST + "#" + MEMBER + DESCRIPTOR + "\n",
                StandardCharsets.UTF_8);
        Path canonical = dir.resolve("canonical-patches.tsv");
        Files.writeString(canonical, "function_id\tmc_version\ttarget_class\ttarget_member\ttarget_descriptor\n"
                + "func.sample\t1.20.1\tnet.minecraft.class_310\t" + MEMBER + "\t" + DESCRIPTOR + "\n",
                StandardCharsets.UTF_8);
        PatchLedger.Entry entry = PatchLedger.read(ledger, canonical)
                .member(ArtifactScan.KIND_METHOD, HOST, MEMBER, DESCRIPTOR).orElseThrow();
        assertEquals("func.sample", entry.canonicalPatchId(),
                "UNIM-418 规范补丁表的 function_id 要按四元组补到台账行上");
    }

    @Test
    void malformedPatchLedgerRowIsRejectedWithCode() throws IOException {
        Path ledger = writeLedger("bad", List.of("PATCHED_ONLY_MEMBER\tonly-class-no-member\tCP-0001"));
        String code;
        try {
            PatchLedger.read(ledger);
            code = "";
        } catch (TierInputs.Rejected rejected) {
            code = rejected.code();
        }
        assertEquals(PatchTierCodes.LEDGER_REJECTED, code, "坏行必须带码拒绝，不许跳过");
    }

    @Test
    void everyPatchCodeHasAProducer() throws IOException {
        TreeSet<String> produced = new TreeSet<>();
        Path carryDir = pair("codes-carry", List.of(), List.of());
        note(produced, classify(carryDir, List.of(sourceRow(MEMBER, DESCRIPTOR, "CP-A")),
                List.of(targetRow(MEMBER, DESCRIPTOR, "CP-A"))));
        Path goneDir = pair("codes-gone", List.of(), List.of());
        note(produced, classify(goneDir, List.of(sourceRow(MEMBER, DESCRIPTOR, "CP-B")), List.of()));
        Path vanillaDir = pair("codes-vanilla", List.of(), List.of(method(HOST, MEMBER, DESCRIPTOR)));
        note(produced, classify(vanillaDir, List.of(sourceRow(MEMBER, DESCRIPTOR, "CP-C")), List.of()));
        Path incDir = pair("codes-increment", List.of(), List.of());
        note(produced, classify(incDir, List.of(sourceRow(MEMBER, DESCRIPTOR, "CP-D")),
                List.of(targetRow("method_9998", DESCRIPTOR, "CP-D"))));
        Path srcOnly = pair("codes-source", List.of(), List.of());
        VersionTables set = VersionTables.load(srcOnly);
        note(produced, new ConversionTierJudge(TierInputs.of(set.table(FROM, "intermediary").table(),
                set.table(TO, "intermediary").table(), null, null,
                PatchLedger.read(writeLedger("codes-target", List.of(targetRow(MEMBER, DESCRIPTOR, "CP-E"))))))
                .classify(demand()));
        note(produced, new ConversionTierJudge(TierInputs.of(set.table(FROM, "intermediary").table(),
                set.table(TO, "intermediary").table(), null,
                PatchLedger.read(writeLedger("codes-source", List.of(sourceRow(MEMBER, DESCRIPTOR, "CP-F")))), null))
                .classify(demand()));
        try {
            PatchLedger.read(writeLedger("codes-bad", List.of("PATCHED_ONLY_MEMBER\tbad\tCP-G")));
        } catch (TierInputs.Rejected rejected) {
            produced.add(rejected.code());
        }
        // 原版更改账一档需要一张账本；这里没有现成的账本 —— 只对已登记的补丁码对账，
        // 账本那一档的对照在 XVersionJudgeTest（四档）里已有。
        TreeSet<String> missing = new TreeSet<>(PatchTierCodes.all());
        missing.removeAll(produced);
        missing.remove(PatchTierCodes.PATCH_VANILLA_CHANGE);
        assertTrue(missing.isEmpty(), "码表与产出点对不上，缺的是 " + missing);
    }

    // ---------------------------------------------------------------- 夹具

    private TierVerdict classify(Path dir, List<String> sourceRows, List<String> targetRows) throws IOException {
        VersionTables set = VersionTables.load(dir);
        TierInputs inputs = TierInputs.of(set.table(FROM, "intermediary").table(),
                set.table(TO, "intermediary").table(), null,
                PatchLedger.read(writeLedger("source", sourceRows)),
                PatchLedger.read(writeLedger("target", targetRows)));
        return new ConversionTierJudge(inputs).classify(demand());
    }

    private static ConversionTierJudge.Demand demand() {
        return new ConversionTierJudge.Demand(ArtifactScan.KIND_METHOD, HOST, MEMBER, DESCRIPTOR, "test#run()V");
    }

    private Path writeLedger(String name, List<String> rows) throws IOException {
        Path file = temp.resolve("patched-ledger-" + name + ".tsv");
        StringBuilder text = new StringBuilder("kind\tsubject\tcanonical_patch_id\n");
        for (String row : rows) {
            text.append(row).append('\n');
        }
        Files.writeString(file, text.toString(), StandardCharsets.UTF_8);
        return file;
    }

    private static String sourceRow(String member, String descriptor) {
        return sourceRow(member, descriptor, "CP-0001");
    }

    private static String sourceRow(String member, String descriptor, String canonical) {
        return "PATCHED_ONLY_MEMBER\t" + HOST + "#" + member + descriptor + "\t" + canonical;
    }

    private static String targetRow(String member, String descriptor) {
        return targetRow(member, descriptor, "CP-0001");
    }

    private static String targetRow(String member, String descriptor, String canonical) {
        return "PATCHED_ONLY_MEMBER\t" + HOST + "#" + member + descriptor + "\t" + canonical;
    }

    private static TestTables.Row method(String owner, String name, String descriptor) {
        return TestTables.Row.method(owner, name, descriptor, 1);
    }

    private Path pair(String name, List<TestTables.Row> sourceRows, List<TestTables.Row> targetRows)
            throws IOException {
        Path dir = temp.resolve(name);
        ObjectNode manifest = TestTables.manifest();
        TestTables.lineage(manifest, FROM, TO);
        ArrayNode tables = manifest.putArray("tables");
        tables.add(TestTables.tableEntry(dir, FROM, withHost(sourceRows), PREFIX));
        tables.add(TestTables.tableEntry(dir, TO, withHost(targetRows), PREFIX));
        TestTables.writeManifest(dir, manifest);
        return dir;
    }

    private static List<TestTables.Row> withHost(List<TestTables.Row> rows) {
        java.util.ArrayList<TestTables.Row> all = new java.util.ArrayList<>();
        all.add(TestTables.Row.type(HOST));
        for (TestTables.Row row : rows) {
            if (!(row.kind().equals("CLASS") && row.owner().equals(HOST))) {
                all.add(row);
            }
        }
        return all;
    }

    private static void note(TreeSet<String> produced, TierVerdict verdict) {
        produced.add(verdict.code());
        produced.add(verdict.tier());
    }
}
