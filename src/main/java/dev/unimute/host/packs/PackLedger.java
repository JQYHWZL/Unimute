package dev.unimute.host.packs;

import dev.unimute.alias.AliasLedger;
import dev.unimute.alias.AliasNotation;
import dev.unimute.alias.AliasResolution;
import dev.unimute.alias.AliasRow;
import dev.unimute.alias.SemanticKind;
import dev.unimute.alias.TagDefinitions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 资源层记录表：哪些路径被盖住、哪些是合并语义、哪些只是同一个模组的两个构建。
 *
 * <p><b>为什么记录表在装载期就定下来</b>：启动摘要要能一行一条地说出来，而资源在游戏里被读走的时机很晚，
 * 那时再算等于把「我们放弃了什么」藏进一次查询的副作用里。记录表只算一次，摘要与 {@code unimute-report.json}
 * 读的是同一份。
 *
 * <p><b>同名不等于冲突</b>（2026-12-02 语料：61441 条条目、52332 条路径、8855 条同名，其中 8706 条是同一模组的
 * 两个加载器构建）。所以判据先归一到模组：同 modId 的多份制品算「同族重复」，只记一行计数，
 * 不逐条占用摘要；只有不同模组抢同一路径才是包优先级问题，逐条列。
 *
 * <p><b>这里没有「内容相同」的判断</b>：同族重复只比了路径名，没比字节。记录表不许写「内容相同」。
 *
 * <p><b>标签要按语义归并，不是按路径</b>：同一个标签在 Fabric 料里叫 {@code c:iron_ingots}、在 Forge 料里叫
 * {@code forge:ingots/iron}，路径不同、语义相同。只按路径看，两份标签永远「没有关系」——玩家装了两种加载器的
 * 模组时，配方找不到材料却没有任何一行记录说得出来。所以这里把每条标签定义交给别名表（{@code dev.unimute.alias}，
 * 全仓唯一一份跨写法对照）：**转换**（写法 → 语义）与**判定**（我们认不认这条写法、目标体系有没有对应写法）
 * 都走那一处；认不出来的写法由记录表留下一行 {@code alias-miss …}，不再静默当成「这个标签不存在」。
 */
public final class PackLedger {

    /** 摘要里逐条列出的上限：真整合包可能出现上千条同名，摘要给人看，全量进 {@code unimute-report.json}。 */
    public static final int SUMMARY_CAP = 200;

    private final List<String> overrideLines;
    private final List<String> mergeLines;
    private final List<String> familyLines;
    private final List<String> illegalLines;
    private final List<String> aliasLines;
    private final int resources;
    private final int data;

    private PackLedger(List<String> overrideLines, List<String> mergeLines, List<String> familyLines,
            List<String> illegalLines, List<String> aliasLines, int resources, int data) {
        this.overrideLines = List.copyOf(overrideLines);
        this.mergeLines = List.copyOf(mergeLines);
        this.familyLines = List.copyOf(familyLines);
        this.illegalLines = List.copyOf(illegalLines);
        this.aliasLines = List.copyOf(aliasLines);
        this.resources = resources;
        this.data = data;
    }

    public static PackLedger of(ModResourceIndex index) {
        List<String> overrides = new ArrayList<>();
        List<String> merges = new ArrayList<>();
        List<String> family = new ArrayList<>();
        for (boolean dataSide : new boolean[] {false, true}) {
            for (Map.Entry<String, ModResourceIndex.Owner> found : index.byPath(dataSide).entrySet()) {
                String path = found.getKey();
                ModResourceIndex.Owner owner = found.getValue();
                List<String> mods = ModResourceIndex.modIds(owner);
                if (owner.entries().size() < 2) {
                    continue;
                }
                if (mods.size() < 2) {
                    family.add("pack-same-family path=" + path + " mod=" + mods.get(0)
                            + " artifacts=" + artifactsOf(owner));
                    continue;
                }
                if (ModResourceIndex.isMerged(path)) {
                    merges.add("pack-merge path=" + path + " packs=" + String.join(",", mods));
                    continue;
                }
                overrides.add("pack-override path=" + path + " winner=" + mods.get(mods.size() - 1)
                        + " loser=" + String.join(",", mods.subList(0, mods.size() - 1)));
            }
        }
        List<String> illegal = new ArrayList<>();
        for (String path : index.illegalPaths()) {
            illegal.add("pack-illegal-path entry=" + path
                    + " reason=条目名不是合法的包内路径（不服务、不落盘）");
        }
        return new PackLedger(overrides, merges, family, illegal, tagAliasLines(index),
                index.resources().size(), index.data().size());
    }

    /**
     * 标签定义按语义归并，并留下每一条未命中。
     *
     * <p>三条判据：
     * <ol>
     *   <li><b>转换</b>：路径 → {@code (注册表, 标签写法)} → 语义 id，全走别名表；</li>
     *   <li><b>判定</b>：认不认得、目标写法体系有没有对应写法，也全走别名表（同一个入口，不另写一份对照）；</li>
     *   <li><b>留痕</b>：认不出来的写法由记录表印 {@code alias-miss …}；不在别名范围里的（原版命名空间、
     *       模组自有包名）不进未命中，只进 tally 的 {@code excluded=} 与它自己的理由分布——
     *       否则命中率的分母会被原版内容占满。</li>
     * </ol>
     *
     * <p>输出只有十几行量级：每个跨写法语义一行，未命中逐条（去重），最后两行读数
     * （绝对数 + 两个分母口径的命中率）。
     */
    private static List<String> tagAliasLines(ModResourceIndex index) {
        AliasLedger aliases = AliasLedger.catalog();
        Map<String, String> scopeBySemantic = new LinkedHashMap<>();
        Map<String, Set<String>> spellingsBySemantic = new TreeMap<>();
        Map<String, Set<String>> packsBySemantic = new TreeMap<>();
        for (ModResourceIndex.Entry entry : index.data()) {
            TagDefinitions.Located located = TagDefinitions.of(entry.path());
            if (!(located instanceof TagDefinitions.Located.Found found)) {
                // 不是标签文件：这是「这里没有标签」，不是「标签没认出来」，不占未命中。
                continue;
            }
            AliasResolution resolution = aliases.resolve(SemanticKind.TAG, found.registry(), found.spelling());
            if (!(resolution instanceof AliasResolution.Hit hit)) {
                // 未命中与「不在别名范围」已经由 aliases 记下（行与计数都在它那边）；这里只管命中。
                continue;
            }
            String semantic = hit.row().semantic();
            scopeBySemantic.put(semantic, found.registry());
            spellingsBySemantic.computeIfAbsent(semantic, key -> new LinkedHashSet<>()).add(found.spelling());
            packsBySemantic.computeIfAbsent(semantic, key -> new LinkedHashSet<>()).add(entry.modId());
        }
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Set<String>> group : spellingsBySemantic.entrySet()) {
            String semantic = group.getKey();
            String scope = scopeBySemantic.get(semantic);
            lines.add("pack-tag-alias semantic=" + semantic
                    + " spellings=" + String.join(",", group.getValue())
                    + " packs=" + String.join(",", packsBySemantic.get(semantic))
                    + missingCounterparts(aliases, scope, semantic, group.getValue()));
        }
        lines.addAll(aliases.lines());
        lines.add(aliases.tally());
        return lines;
    }

    /**
     * 这个语义在另一套写法里有没有人提供。
     *
     * <p>这一格是这段报表唯一能回答「玩家会缺什么」的地方：{@code missing=forge:ingots/iron} 说明
     * 这一次的包只定义了 {@code c:iron_ingots}，而装着 Forge 模组的那一侧在找 {@code forge:ingots/iron}——
     * 它会拿到空标签。反过来同理。
     *
     * <p>这一格走的是别名表的<b>转换</b>入口（{@code translate}），不是自己再拼一次写法：转换侧与判定侧
     * 用同一份对照，才有「表里加一行，两边一起生效」这件事。单边语义在这里会产出
     * {@code ALIAS_MISS_NO_COUNTERPART} 的未命中行——那正是「没有对应写法」这一档的唯一真实来源。
     */
    private static String missingCounterparts(AliasLedger aliases, String scope, String semantic,
            Set<String> defined) {
        List<String> missing = new ArrayList<>();
        for (AliasNotation notation : AliasNotation.values()) {
            if (definedIn(notation, aliases, scope, semantic, defined)) {
                continue;
            }
            for (String spelling : defined) {
                AliasResolution converted = aliases.translate(SemanticKind.TAG, scope, spelling, notation);
                if (converted instanceof AliasResolution.Hit counterpart) {
                    missing.add(counterpart.row().spelling());
                    break;
                }
            }
        }
        return missing.isEmpty() ? "" : " missing=" + String.join(",", missing);
    }

    private static boolean definedIn(AliasNotation notation, AliasLedger aliases, String scope, String semantic,
            Set<String> defined) {
        for (AliasRow row : aliases.table().rowsOf(SemanticKind.TAG, scope, semantic)) {
            if (row.notation() == notation && defined.contains(row.spelling())) {
                return true;
            }
        }
        return false;
    }

    private static String artifactsOf(ModResourceIndex.Owner owner) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ModResourceIndex.Entry entry : owner.entries()) {
            counts.merge(entry.fileName(), 1, Integer::sum);
        }
        List<String> parts = new ArrayList<>();
        counts.forEach((name, count) -> parts.add(name + (count > 1 ? "x" + count : "")));
        return String.join(",", parts);
    }

    /** 记录行，摘要用：逐条列，超过 {@link #SUMMARY_CAP} 时截断并给出一行剩余计数。 */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        lines.addAll(capped("pack-override", overrideLines));
        lines.addAll(capped("pack-merge", mergeLines));
        if (!familyLines.isEmpty()) {
            lines.add("pack-same-family count=" + familyLines.size()
                    + "（同 modId 的多份制品，不是跨模组覆盖）");
        }
        lines.addAll(illegalLines);
        lines.addAll(aliasLines);
        return lines;
    }

    /** 全量记录行（{@code unimute-report.json} 用）：不截断。 */
    public List<String> allLines() {
        List<String> lines = new ArrayList<>();
        lines.addAll(overrideLines);
        lines.addAll(mergeLines);
        lines.addAll(familyLines);
        lines.addAll(illegalLines);
        lines.addAll(aliasLines);
        return lines;
    }

    private static List<String> capped(String kind, List<String> lines) {
        if (lines.size() <= SUMMARY_CAP) {
            return lines;
        }
        List<String> kept = new ArrayList<>(lines.subList(0, SUMMARY_CAP));
        kept.add(kind + "-more count=" + (lines.size() - SUMMARY_CAP));
        return kept;
    }

    /**
     * 计数行。{@code skipped} 与 {@code reasons} 必须一起给：0 条跳过要自己说 0——
     * 「没有跳过」与「没查」在报表上是两回事。
     */
    public String summary() {
        return "pack-summary resources=" + resources + " data=" + data
                + " overrides=" + overrideLines.size() + " merges=" + mergeLines.size()
                + " same_family=" + familyLines.size() + " illegal_paths=" + illegalLines.size()
                + " skipped=" + illegalLines.size()
                + " reasons:" + (illegalLines.isEmpty() ? "-" : "illegal-path");
    }

    /** 跨模组覆盖条数（{@code --strict} 下升级为拒绝的对象，见主导者 2026-12-02 裁定）。 */
    public int overrides() {
        return overrideLines.size();
    }

    public int merges() {
        return mergeLines.size();
    }
}
