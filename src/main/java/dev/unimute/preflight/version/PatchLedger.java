package dev.unimute.preflight.version;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 补丁台账：某个 MC 版本里「原版表没有、由 Forge/NeoForge 补丁补上去的成员」清单。
 *
 * <p>它是 {@link ConversionTierJudge} 的第四类输入（与两张符号表、原版更改账并列），回答的是
 * <b>源侧存在性</b>里的「补丁」那一半：Forge 补丁成员在原版表里按定义就不存在，拿原版表直接判
 * 会把每一条引用记成 {@code MOD_DEFECT}。把它并进存在性判据，才谈得上跨版本比对这些成员。
 *
 * <p>读入时接受的形态有两类：<br>
 * ① 仓库里的 {@code libs/version-tables/patched-member/patched-ledger-<ver>.tsv}（{@code kind subject ...} 列）；<br>
 * ② 未来由 UNIM-416 生成的 {@code patched-members.tsv}（同样以 {@code kind} 与 {@code subject} 为列）。
 *
 * <p><b>规范补丁 id</b>（UNIM-418）：台账带 {@code canonical_patch_id} / {@code canonical_id} / {@code patch_id}
 * 任意一列时逐行吸收，并在判据证据里原样带出；没有该列时为空串，不伪造。
 */
public final class PatchLedger {

    /** 一条补丁台账行：{@code kind} 是 {@link ArtifactScan#KIND_CLASS} / {@code METHOD} / {@code FIELD}。 */
    public record Entry(String kind, String owner, String name, String descriptor, String canonicalPatchId) {
        public Entry {
            if (kind == null || kind.isBlank()) {
                throw new IllegalArgumentException("补丁台账条目的 kind 不得为空");
            }
            if (owner == null || owner.isBlank()) {
                throw new IllegalArgumentException("补丁台账条目的 owner 不得为空");
            }
            name = name == null ? "" : name;
            descriptor = descriptor == null ? "" : descriptor;
            canonicalPatchId = canonicalPatchId == null ? "" : canonicalPatchId;
        }

        public boolean isClass() {
            return ArtifactScan.KIND_CLASS.equals(kind);
        }

        public String symbol() {
            return isClass() ? owner : owner + "#" + name + descriptor;
        }

        /** 台账行稳定的对比键：规范补丁 id 优先，没有就用符号本身。 */
        public String key() {
            return canonicalPatchId.isEmpty() ? symbol() : canonicalPatchId + ":" + symbol();
        }
    }

    private static final Pattern FIELD_DESCRIPTOR = Pattern.compile("(\\[*([ZBCSIJFD]|L[^;]+;))$");

    private final Path path;
    private final String version;
    private final String sha256;
    private final List<Entry> entries;

    private PatchLedger(Path path, String version, String sha256, List<Entry> entries) {
        this.path = path;
        this.version = version;
        this.sha256 = sha256;
        this.entries = List.copyOf(entries);
    }

    /** 读一份补丁台账。读不动或某行不成形都带码抛，不跳过坏行。 */
    public static PatchLedger read(Path file) throws IOException {
        return read(file, null);
    }

    /**
     * 读补丁台账，并接上 UNIM-418 的规范补丁表（{@code rules/canonical-patches.tsv}）。
     *
     * <p>规范补丁表按 {@code (mc_version, target_class, target_member, target_descriptor)} 给一个
     * {@code function_id}；台账行自己的 {@code canonical_patch_id} 列优先，没有才按四元组补上。
     * 两处都没有就是空串——不编一个 id 出来。
     */
    public static PatchLedger read(Path file, Path canonicalPatches) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        String sha = VersionTables.sha256(bytes);
        String version = versionFromPath(file);
        Map<String, String> canonicalIds = canonicalPatches == null
                ? Map.of()
                : readCanonicalIds(canonicalPatches);
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<Entry> parsed = new ArrayList<>();
        List<String> header = null;
        String discoveredVersion = version;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (header == null && line.startsWith("# columns:")) {
                // UNIM-416 形态：列名写在注释行里（# columns: a\tb\tc），不是第一行数据
                header = new ArrayList<>();
                for (String cell : line.substring("# columns:".length()).trim().split("\t", -1)) {
                    header.add(cell.trim().toLowerCase(Locale.ROOT));
                }
                continue;
            }
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (header == null && containsIgnoreCase(cells, "kind")) {
                header = new ArrayList<>();
                for (String cell : cells) {
                    header.add(cell.trim().toLowerCase(Locale.ROOT));
                }
                continue;
            }
            Map<String, String> row = new LinkedHashMap<>();
            if (header == null) {
                row.put("kind", cells[0]);
                row.put("subject", cells.length > 1 ? cells[1] : "");
            } else {
                for (int column = 0; column < cells.length && column < header.size(); column++) {
                    row.put(header.get(column), cells[column]);
                }
            }
            if (discoveredVersion.isEmpty()) {
                discoveredVersion = value(row, "mc_version");
            }
            Entry entry = parseRow(row, file, index + 1);
            if (entry.canonicalPatchId().isEmpty()) {
                String derived = canonicalIds.get(canonicalKey(discoveredVersion, entry));
                if (derived != null) {
                    entry = new Entry(entry.kind(), entry.owner(), entry.name(), entry.descriptor(), derived);
                }
            }
            parsed.add(entry);
        }
        return new PatchLedger(file, discoveredVersion, sha, parsed);
    }

    /** 规范补丁表里的列名与四元组键；只吸 {@code function_id}，其余列不参与判定。 */
    private static Map<String, String> readCanonicalIds(Path file) throws IOException {
        Map<String, String> ids = new java.util.HashMap<>();
        List<String> header = null;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (header == null && containsIgnoreCase(cells, "function_id")) {
                header = new ArrayList<>();
                for (String cell : cells) {
                    header.add(cell.trim().toLowerCase(Locale.ROOT));
                }
                continue;
            }
            if (header == null) {
                throw new TierInputs.Rejected(PatchTierCodes.LEDGER_REJECTED,
                        file + " 缺表头（要有 function_id / mc_version / target_class / target_member / target_descriptor）");
            }
            Map<String, String> row = new LinkedHashMap<>();
            for (int column = 0; column < cells.length && column < header.size(); column++) {
                row.put(header.get(column), cells[column]);
            }
            String id = value(row, "function_id");
            String version = value(row, "mc_version");
            String owner = value(row, "target_class").replace('.', '/');
            String member = value(row, "target_member");
            String descriptor = value(row, "target_descriptor");
            if (id.isEmpty() || version.isEmpty() || owner.isEmpty()) {
                continue;
            }
            String name = "-".equals(member) ? "" : member;
            String desc = "-".equals(descriptor) ? "" : descriptor;
            ids.put(canonicalKey(version, new Entry(
                    name.isEmpty() ? ArtifactScan.KIND_CLASS : ArtifactScan.KIND_METHOD,
                    owner, name, desc, "")), id);
        }
        return ids;
    }

    private static String canonicalKey(String version, Entry entry) {
        return version + "|" + entry.owner() + "#" + entry.name() + entry.descriptor();
    }

    /** 从文件名（如 {@code patched-ledger-1.21.1.tsv}）里猜版本；猜不到就空串——不猜数、不改判。 */
    private static String versionFromPath(Path file) {
        String name = file.getFileName().toString();
        Matcher matcher = Pattern.compile("patched-ledger-(.+?)\\.[a-z]+$").matcher(name);
        if (matcher.find()) {
            return matcher.group(1);
        }
        Matcher members = Pattern.compile("patched-members-(.+?)\\.[a-z]+$").matcher(name);
        if (members.find()) {
            return members.group(1);
        }
        return "";
    }

    private static boolean containsIgnoreCase(String[] cells, String wanted) {
        for (String cell : cells) {
            if (cell.trim().equalsIgnoreCase(wanted)) {
                return true;
            }
        }
        return false;
    }

    private static Entry parseRow(Map<String, String> row, Path file, int line) {
        String rawKind = value(row, "kind", "type");
        String subject = value(row, "subject", "member", "symbol");
        String canonical = value(row, "canonical_patch_id", "canonical_id", "patch_id", "cp_id");
        if ("-".equals(canonical)) {
            canonical = "";
        }
        if (subject.isEmpty()) {
            // UNIM-416 的 patched-members 形态：owner/name/descriptor 三列；优先 mojmap 名（与版本表同命名空间）
            String owner = value(row, "owner_mojmap", "owner");
            String name = value(row, "name");
            String desc = value(row, "descriptor_mojmap", "descriptor");
            if (!owner.isEmpty() && !name.isEmpty()) {
                subject = owner + "#" + name + desc;
            }
        }
        if (rawKind.isEmpty() || subject.isEmpty()) {
            throw new TierInputs.Rejected(PatchTierCodes.LEDGER_REJECTED,
                    file + " 第 " + line + " 行缺 kind/subject（或 owner/name/descriptor）");
        }
        String kind = rawKind.trim().toUpperCase(Locale.ROOT);
        if (kind.equals("PATCHED_ONLY_CLASS") || kind.equals("CLASS")) {
            return new Entry(ArtifactScan.KIND_CLASS, subject.trim(), "", "", canonical);
        }
        if (!kind.equals("PATCHED_ONLY_MEMBER") && !kind.equals("MEMBER") && !kind.equals("METHOD")
                && !kind.equals("FIELD") && !kind.equals("CONSTRUCTOR")) {
            throw new TierInputs.Rejected(PatchTierCodes.LEDGER_REJECTED,
                    file + " 第 " + line + " 行的 kind 不认识：「" + rawKind + "」");
        }
        int hash = subject.indexOf('#');
        if (hash <= 0 || hash == subject.length() - 1) {
            throw new TierInputs.Rejected(PatchTierCodes.LEDGER_REJECTED,
                    file + " 第 " + line + " 行的 subject 不是「类#成员」形态：" + subject);
        }
        String owner = subject.substring(0, hash).trim();
        String rest = subject.substring(hash + 1).trim();
        int open = rest.indexOf('(');
        if (open > 0) {
            return new Entry(ArtifactScan.KIND_METHOD, owner, rest.substring(0, open), rest.substring(open), canonical);
        }
        Matcher descriptor = FIELD_DESCRIPTOR.matcher(rest);
        if (descriptor.find() && descriptor.start() > 0) {
            String desc = descriptor.group(1);
            return new Entry(ArtifactScan.KIND_FIELD, owner, rest.substring(0, descriptor.start()), desc, canonical);
        }
        return new Entry(ArtifactScan.KIND_FIELD, owner, rest, "", canonical);
    }

    private static String value(Map<String, String> row, String... names) {
        return java.util.Arrays.stream(names)
                .map(row::get)
                .filter(java.util.Objects::nonNull)
                .map(String::trim)
                .findFirst()
                .orElse("");
    }

    public Path path() {
        return path;
    }

    /** 台账所属版本（文件名里带的那个）；猜不到为空串。 */
    public String version() {
        return version;
    }

    public String sha256() {
        return sha256;
    }

    /** 报表/证据里用的自述；输入指纹只认未压缩字节，与表口径一致。 */
    public String describe() {
        return (version.isEmpty() ? "?" : version) + "/patches@" + sha256.substring(0, 8);
    }

    public List<Entry> entries() {
        return entries;
    }

    public Optional<Entry> classEntry(String owner) {
        for (Entry entry : entries) {
            if (entry.isClass() && entry.owner().equals(owner)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public Optional<Entry> member(String kind, String owner, String name, String descriptor) {
        for (Entry entry : entries) {
            if (entry.isClass() || !entry.kind().equals(kind) || !entry.owner().equals(owner)) {
                continue;
            }
            if (!entry.name().equals(name)) {
                continue;
            }
            if (entry.descriptor().isEmpty() || entry.descriptor().equals(descriptor)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    /** 某类上某 kind 的全部台账成员（用来找同签名改名 / 同名异形）。 */
    public List<Entry> membersOf(String kind, String owner) {
        List<Entry> found = new ArrayList<>();
        for (Entry entry : entries) {
            if (!entry.isClass() && entry.kind().equals(kind) && entry.owner().equals(owner)) {
                found.add(entry);
            }
        }
        return Collections.unmodifiableList(found);
    }

    /** 一份台账里的行数：报表对账用。 */
    public int size() {
        return entries.size();
    }

    /** 供 XVersionMain 打印的逐 kind 统计，固定顺序。 */
    public Map<String, Integer> countsByKind() {
        Map<String, Integer> counts = new TreeMap<>();
        for (Entry entry : entries) {
            counts.merge(entry.kind(), 1, Integer::sum);
        }
        return Collections.unmodifiableMap(counts);
    }
}
