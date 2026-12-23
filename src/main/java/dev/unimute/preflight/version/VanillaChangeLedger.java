package dev.unimute.preflight.version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 原版更改账：回答「这个符号在目标版本里没了，是哪一次原版改动把它弄没的」。
 *
 * <h2>它为什么必须自带证据文件与指纹</h2>
 *
 * <p>「可映射到对应原版更改」这一档的整个价值在于**指得出来**：哪一版、哪份映射、哪个文件、指纹是多少。
 * 一条只写「它大概是转到别处了」的行，和猜没有区别，而且它会把「我们没理清」伪装成「游戏改了」——
 * 责任看上去落到了上游，实际落在没人身上。
 *
 * <p>所以一行的四件事缺一不可：<b>源符号（四元）→ 目标符号（四元）→ 证据种类 → 证据文件 + sha256</b>。
 * 装载时就按字节核指纹，不符即 {@link TierCodes#LEDGER_STALE} 中止——拿着被换掉的证据作答，比没有证据更坏。
 *
 * <h2>文件形态</h2>
 *
 * <pre>
 * # 注释行以 # 开头；一行 13 列，制表符分隔，缺列即整份拒
 * from.kind from.owner from.name from.descriptor to.kind to.owner to.name to.descriptor evidence artifact artifact.sha256 from.version to.version
 * </pre>
 *
 * <p>{@code to.kind} 写 {@code -} 表示「那次改动把它删了、没有替代目标」：这种行不是映射，记账但不参与 T3
 * （查不到替代目标的 demand 仍然落 T4，并带 {@link TierCodes#NO_VANILLA_ROW}）。
 */
public final class VanillaChangeLedger {

    /** 一行原版改动。 */
    public record Row(String fromKind, String fromOwner, String fromName, String fromDescriptor,
            String toKind, String toOwner, String toName, String toDescriptor,
            String evidence, String artifact, String artifactSha256,
            String fromVersion, String toVersion) {

        /** 这一行的来源自述：报表把它原样带走，读的人能复核「凭什么说这是原版改的」。 */
        public String mappingSource() {
            return "evidence=" + evidence + " artifact=" + artifact + " sha256=" + artifactSha256
                    + " " + fromVersion + "->" + toVersion;
        }

        /** 一行能看懂的双向坐标，用于证据行。 */
        public String describe() {
            return fromKind + " " + fromOwner + "#" + fromName + fromDescriptor
                    + " -> " + toKind + " " + toOwner + "#" + toName + toDescriptor;
        }

        String key() {
            return fromKind + '\u0000' + fromOwner + '\u0000' + fromName + '\u0000' + fromDescriptor;
        }
    }

    private final Map<String, Row> bySource;
    private final TierInputs.Input input;
    private final int deletedRows;

    /** 空串的 sha256：空账本用它当指纹——它是真的、可复核的，不是编的占位符。 */
    private static final String EMPTY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    /**
     * 「这次没有账本」——一个 0 行的账本，而不是 {@code null}。
     *
     * <p>用空对象替掉 null，是为了让判据里不出现「{@code if (ledger == null) return ...}」这种形状：
     * 那种形状读起来像「没有账本就没事」，而这里的事实是「没有账本就查不到，落不可映射」。
     */
    public static VanillaChangeLedger empty() {
        return new VanillaChangeLedger(Map.of(),
                new TierInputs.Input("vanilla change ledger", TierInputs.Source.VANILLA_CHANGE_LEDGER,
                        "（本次没有账本）", EMPTY_SHA256), 0);
    }

    private VanillaChangeLedger(Map<String, Row> bySource, TierInputs.Input input, int deletedRows) {
        this.bySource = Map.copyOf(bySource);
        this.input = input;
        this.deletedRows = deletedRows;
    }

    /**
     * 读一份账本并逐行核证据指纹。
     *
     * <p>任何一行不成形、任何一条证据与自述不符、同一个源符号两条不同目标——都整份拒：跳过坏行会让
     * 「这条改动我们没记」伪装成「这条改动不存在」。
     */
    public static VanillaChangeLedger read(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        String sha256 = VersionTables.sha256(bytes);
        Path directory = file.toAbsolutePath().getParent();
        Map<String, Row> rows = new LinkedHashMap<>();
        int deleted = 0;
        int index = 0;
        for (String line : new String(bytes, StandardCharsets.UTF_8).split("\n", -1)) {
            index++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length != 13) {
                throw new TierInputs.Rejected(TierCodes.LEDGER_REJECTED,
                        "原版更改账第 " + index + " 行有 " + cells.length + " 列（要 13 列）：" + line);
            }
            for (int cell = 0; cell < cells.length; cell++) {
                if (cells[cell].isBlank()) {
                    throw new TierInputs.Rejected(TierCodes.LEDGER_REJECTED,
                            "原版更改账第 " + index + " 行第 " + (cell + 1) + " 列是空的：" + line);
                }
            }
            Row row = new Row(cells[0], cells[1], cells[2], cells[3], cells[4], cells[5], cells[6], cells[7],
                    cells[8], cells[9], cells[10], cells[11], cells[12]);
            verifyEvidence(directory, row, index);
            if ("-".equals(row.toKind())) {
                deleted++;
                continue;
            }
            Row previous = rows.putIfAbsent(row.key(), row);
            if (previous != null && !previous.describe().equals(row.describe())) {
                throw new TierInputs.Rejected(TierCodes.ROW_CONFLICT,
                        "同一个源符号在账本里出现两条不同目标：" + previous.describe() + " / " + row.describe());
            }
        }
        TierInputs.Input declared = new TierInputs.Input("vanilla change ledger",
                TierInputs.Source.VANILLA_CHANGE_LEDGER, file.toString(), sha256);
        return new VanillaChangeLedger(rows, declared, deleted);
    }

    /** 证据文件必须存在，且字节指纹与行里写的相同。两者缺一都按「账本过期」中止。 */
    private static void verifyEvidence(Path directory, Row row, int index) {
        Path artifact = Path.of(row.artifact());
        Path resolved = artifact.isAbsolute() || directory == null ? artifact : directory.resolve(artifact);
        byte[] evidence;
        try {
            evidence = Files.readAllBytes(resolved);
        } catch (IOException error) {
            throw new TierInputs.Rejected(TierCodes.LEDGER_STALE,
                    "原版更改账第 " + index + " 行引用的证据文件读不到：" + resolved + "（" + error + "）");
        }
        String actual = VersionTables.sha256(evidence);
        if (!actual.equals(row.artifactSha256())) {
            throw new TierInputs.Rejected(TierCodes.LEDGER_STALE,
                    "原版更改账第 " + index + " 行的证据指纹对不上：" + resolved
                            + " 自述 " + row.artifactSha256() + "，实际 " + actual);
        }
    }

    /** 按源符号查一行；没有就是没有（调用方据此落不可映射，不许猜）。 */
    public Optional<Row> lookup(String kind, String owner, String name, String descriptor) {
        return Optional.ofNullable(bySource.get(kind + '\u0000' + owner + '\u0000' + name + '\u0000' + descriptor));
    }

    /** 参与 T3 的行数（不含「删了、没替代」的记账行）。 */
    public int rows() {
        return bySource.size();
    }

    /** 只记「那次改动删了它」的行数：它是信息，不是映射。 */
    public int deletedRows() {
        return deletedRows;
    }

    public TierInputs.Input input() {
        return input;
    }

    /** 报表用的一行：账本自证。 */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        lines.add("tier-ledger rows=" + rows() + " deleted=" + deletedRows() + " " + input.describe());
        return List.copyOf(lines);
    }
}
