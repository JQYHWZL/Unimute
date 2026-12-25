package dev.unimute.inject.patch.canonical;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 规范补丁表（{@code rules/canonical-patches.tsv}）的读取端与解析端。
 *
 * <p>表里一行 = 一个 (功能 id, MC 版本, 原版坐标)。同一功能在不同版本可以有不同坐标（描述符随版本变），
 * 同一行里带 Forge 与 NeoForge 两个别名列（允许缺一个，写 {@code -}）。
 *
 * <p>两条不可协商的判据在这里落地：
 *
 * <ol>
 *   <li><b>一个原版坐标只属于一个功能</b>：两条不同功能 id 指向同一 (MC 版本, 类, 成员, 描述符, 位置) 时
 *       建表直接失败（{@code CANONICAL_PATCH_CONFLICT}），不静默覆盖、不先到者胜。</li>
 *   <li><b>两家别名合并成一条</b>：{@link #applications(String, Collection)} 按 {@link CanonicalPatch#mergeKey()}
 *       归并；同一处补丁不论本次加载集合里有几家的制品，都只产出一条应用项，加载器列表写在应用项里。</li>
 * </ol>
 */
public final class CanonicalPatchTable {

    /** 表头列顺序；多一列少一列都拒（列错位会让别名落到别人身上）。 */
    public static final List<String> COLUMNS = List.of(
            "function_id",
            "mc_version",
            "target_class",
            "target_member",
            "target_descriptor",
            "position",
            "hook_signature",
            "forge_alias",
            "forge_mod_param",
            "forge_evidence",
            "neoforge_alias",
            "neoforge_mod_param",
            "neoforge_evidence",
            "summary");

    /** 一次解析命中：命中的那一行、请求的加载器、该加载器对应的别名。 */
    public record Resolution(CanonicalPatch patch, CanonicalPatch.Loader loader, CanonicalPatch.Alias alias) {}

    /** 一处待注入的位置：同一合键只出现一次，覆盖它的加载器列在 {@code loaders} 里。 */
    public record Application(
            String mergeKey, String functionId, CanonicalPatch patch, List<CanonicalPatch.Loader> loaders) {
        public Application {
            loaders = List.copyOf(loaders);
        }
    }

    private final List<CanonicalPatch> patches;

    private CanonicalPatchTable(List<CanonicalPatch> patches) {
        this.patches = List.copyOf(patches);
    }

    public static CanonicalPatchTable load(Path path) throws IOException {
        return parse(Files.readAllLines(path, StandardCharsets.UTF_8));
    }

    /**
     * 从文本行建表：跳过空行与 {@code #} 注释，第一个非注释行必须是表头。
     *
     * @throws IllegalArgumentException 表头不符、列数不符、行不合法、重复行、或两个功能抢同一坐标
     */
    public static CanonicalPatchTable parse(List<String> lines) {
        List<String> header = null;
        List<CanonicalPatch> parsed = new ArrayList<>();
        Map<String, String> siteOwner = new LinkedHashMap<>();
        Map<String, String> rowOwner = new LinkedHashMap<>();
        int lineNo = 0;
        for (String line : lines) {
            lineNo++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            if (header == null) {
                header = List.of(line.split("\t", -1));
                if (!header.equals(COLUMNS)) {
                    throw new IllegalArgumentException("表头与 COLUMNS 不一致（第 " + lineNo + " 行）：" + header);
                }
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length != COLUMNS.size()) {
                throw new IllegalArgumentException("第 " + lineNo + " 行有 " + cells.length + " 列，应为 "
                        + COLUMNS.size() + " 列：" + line);
            }
            CanonicalPatch patch = row(cells);
            String rowKey = patch.functionId() + "|" + patch.mergeKey();
            String previousRow = rowOwner.putIfAbsent(rowKey, "line " + lineNo);
            if (previousRow != null) {
                throw new IllegalArgumentException("第 " + lineNo + " 行重复声明了 " + rowKey
                        + "（此前在 " + previousRow + "）");
            }
            String previousOwner = siteOwner.putIfAbsent(patch.mcVersion() + "|" + patch.mergeKey(), patch.functionId());
            if (previousOwner != null && !previousOwner.equals(patch.functionId())) {
                throw new IllegalArgumentException("CANONICAL_PATCH_CONFLICT 同一处原版位置被两个功能声明："
                        + patch.mergeKey() + " 已归 " + previousOwner + "，第 " + lineNo + " 行又要归 " + patch.functionId());
            }
            parsed.add(patch);
        }
        if (header == null) {
            throw new IllegalArgumentException("规范补丁表没有表头：" + COLUMNS);
        }
        return new CanonicalPatchTable(parsed);
    }

    public List<CanonicalPatch> patches() {
        return patches;
    }

    /** 某功能在某版本上、某加载器能用的所有位置（一个功能可以有多处，例如类声明 + 构造器末尾）。 */
    public List<Resolution> resolve(String functionId, String mcVersion, CanonicalPatch.Loader loader) {
        List<Resolution> hits = new ArrayList<>();
        for (CanonicalPatch patch : patches) {
            if (!patch.functionId().equals(functionId) || !patch.mcVersion().equals(mcVersion)) {
                continue;
            }
            Optional<CanonicalPatch.Alias> alias = patch.alias(loader);
            if (alias.isPresent()) {
                hits.add(new Resolution(patch, loader, alias.get()));
            }
        }
        return List.copyOf(hits);
    }

    /**
     * 本次加载真正要落的补丁：按合键去重，一条位置只出现一次。
     *
     * <p>两家别名指向同一功能时归并成一条应用项（{@code loaders} 列出覆盖它的加载器）；
     * 某家在表里是 {@code -} 时它不贡献这条应用项。
     */
    public List<Application> applications(String mcVersion, Collection<CanonicalPatch.Loader> loaders) {
        Map<String, Application> byKey = new LinkedHashMap<>();
        for (CanonicalPatch patch : patches) {
            if (!patch.mcVersion().equals(mcVersion)) {
                continue;
            }
            List<CanonicalPatch.Loader> covered = new ArrayList<>();
            for (CanonicalPatch.Loader loader : loaders) {
                if (patch.alias(loader).isPresent()) {
                    covered.add(loader);
                }
            }
            if (covered.isEmpty()) {
                continue;
            }
            Application previous = byKey.get(patch.mergeKey());
            if (previous != null && !previous.functionId().equals(patch.functionId())) {
                throw new IllegalStateException("CANONICAL_PATCH_CONFLICT " + patch.mergeKey()
                        + " 已归 " + previous.functionId() + "，又出现 " + patch.functionId());
            }
            if (previous == null) {
                byKey.put(patch.mergeKey(), new Application(patch.mergeKey(), patch.functionId(), patch, covered));
            }
        }
        return List.copyOf(byKey.values());
    }

    private static CanonicalPatch row(String[] cells) {
        return new CanonicalPatch(
                cells[0],
                cells[1],
                cells[2],
                cells[3],
                cells[4],
                cells[5],
                cells[6],
                alias(cells[7], cells[8], cells[9]),
                alias(cells[10], cells[11], cells[12]),
                cells[13]);
    }

    private static CanonicalPatch.Alias alias(String hook, String modParam, String evidence) {
        if (CanonicalPatch.ABSENT.equals(hook)) {
            if (!CanonicalPatch.ABSENT.equals(modParam) || !CanonicalPatch.ABSENT.equals(evidence)) {
                throw new IllegalArgumentException("hook 列是 - 时，模组侧参数与来源证据也必须是 -：" + modParam + " / " + evidence);
            }
            return null;
        }
        return new CanonicalPatch.Alias(hook, modParam, evidence);
    }
}
