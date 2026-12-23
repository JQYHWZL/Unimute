package dev.unimute.merge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 资源 / 数据合并：<b>同名路径不许静默覆盖，谁盖了谁必须写出来</b>。
 *
 * <h2>上游依据（1.20.1 的两种读法）</h2>
 *
 * <ul>
 *   <li>{@code FallbackResourceManager#getResource} 是<b>单资源</b>查询，按包序从后往前取第一个命中——
 *       {@code assets/<ns>/models|textures|blockstates|sounds} 都走它。后一个包静默盖掉前一个。</li>
 *   <li>{@code listResources}/{@code getResources} 是<b>多资源</b>查询，所有包都交上来：
 *       标签（{@code TagLoader}）、{@code assets/<ns>/lang/**}（{@code ClientLanguage} 合并所有包）、
 *       以及 {@code data/**} 下按 id 进同一张表的 {@code recipes}/{@code advancements}
 *       （先到的留，后到的同 id 被忽略并打一行日志）。</li>
 *   <li>{@code pack.mcmeta} 是<b>每个包自己的元数据</b>：一个模组一个包，没有「合并」这件事。</li>
 * </ul>
 *
 * <h2>所以这一层不产出拒绝，只产出记录</h2>
 *
 * <p>上游对同名资源本来就有确定语义（后胜 / 并集 / 同 id 先到），把它判成冲突等于让每个整合包都装不起来。
 * 但「静默」不行：{@link PathOverride} 把路径、分档、全部提供者按制品名升序列出来，
 * 启动摘要与记录表读同一份——玩家能从「谁盖了谁」看出该卸哪一件。
 * <b>唯一的例外是同 modId 的两件制品</b>（同一个模组的 Forge 版与 Fabric 版）：它们本来就互斥，
 * 归「重复模组」，不是合并问题，本层不为它出一条记录。
 */
public final class ResourceMerge {

    private ResourceMerge() {}

    /**
     * 同名路径的分档，<b>由上游读法决定，不由目录名猜</b>。
     */
    public enum Disposition {
        /** 标签：多包并集，同名文件的内容被合并。 */
        MERGED_TAGS,
        /** 语言文件：多包合并。 */
        MERGED_LANG,
        /** 共享命名空间（{@code c}/{@code forge}/{@code minecraft} 等约定 ns）：按并集对待。 */
        MERGED_SHARED_NAMESPACE,
        /** 单资源查询：后一个包静默盖掉前一个。 */
        SHADOWED,
        /** 同 id 进同一张表：先到的留，后到的被忽略。 */
        DUPLICATE_ID
    }

    /** 一件制品提供的一条资源路径。 */
    public record Claim(String artifact, String modId, String path) {
        public Claim {
            artifact = Texts.require(artifact, "resource.claim.artifact");
            modId = Texts.orEmpty(modId);
            path = Texts.require(path, "resource.claim.path");
        }
    }

    /** 一条「同名路径」的结局：分档 + 全部提供者（升序）。 */
    public record PathOverride(String path, Disposition disposition, List<String> providers) {
        public PathOverride {
            Objects.requireNonNull(disposition, "disposition");
            providers = List.copyOf(providers);
        }

        /** 记录表里的一行：能被玩家读懂，也够审计复算。 */
        public String line() {
            return disposition + " " + path + " providers=" + providers;
        }
    }

    /**
     * 一次合并的结果。
     *
     * @param overrides 需要说出来的同名路径（覆盖与同 id 两档）
     * @param merged    按并集对待的同名路径（放行，也记一笔，便于核对「我们没漏算」）
     * @param notes     不构成合并的事实（同 modId 的两件制品、每件制品自己的 pack.mcmeta）
     */
    public record Result(List<PathOverride> overrides, List<PathOverride> merged, List<String> notes) {
        public Result {
            overrides = List.copyOf(overrides);
            merged = List.copyOf(merged);
            notes = List.copyOf(notes);
        }
    }

    /**
     * 约定命名空间：这些 ns 下的同名路径是多件制品共同约定的并集（标签、通用数据），不是覆盖。
     *
     * <p><b>不包含 {@code minecraft}</b>：{@code assets/minecraft/**} 走的是单资源查询，
     * 两家各带一份同名模型就是硬覆盖——把它当并集会让我们漏报真正的覆盖。
     */
    private static final List<String> SHARED_NAMESPACES = List.of("c", "forge", "neoforge", "common");

    public static Result merge(List<Claim> claims) {
        Map<String, List<Claim>> byPath = new TreeMap<>();
        int packMeta = 0;
        for (Claim claim : claims) {
            if (claim.path().equals("pack.mcmeta")) {
                packMeta++;
                continue;
            }
            byPath.computeIfAbsent(claim.path(), unused -> new ArrayList<>()).add(claim);
        }
        List<PathOverride> overrides = new ArrayList<>();
        List<PathOverride> merged = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        if (packMeta > 0) {
            notes.add("pack.mcmeta：本次 " + packMeta + " 件制品各带一份。每件制品是独立的包，"
                    + "各自的 pack.mcmeta 不参与合并（上游没有「多个包共用一份 pack.mcmeta」这种形态）");
        }
        int sameMod = 0;
        for (Map.Entry<String, List<Claim>> entry : byPath.entrySet()) {
            List<Claim> group = entry.getValue();
            List<String> providers = group.stream().map(Claim::artifact).distinct().sorted().toList();
            if (providers.size() < 2) {
                continue;
            }
            List<String> modIds = group.stream().map(Claim::modId).filter(id -> !id.isEmpty())
                    .distinct().toList();
            if (modIds.size() == 1) {
                sameMod++;
                continue;
            }
            Disposition disposition = dispositionOf(entry.getKey());
            PathOverride mergedPath = new PathOverride(entry.getKey(), disposition, providers);
            if (disposition == Disposition.SHADOWED || disposition == Disposition.DUPLICATE_ID) {
                overrides.add(mergedPath);
            } else {
                merged.add(mergedPath);
            }
        }
        if (sameMod > 0) {
            notes.add("同 modId 的两件制品提供同名路径 " + sameMod + " 条：同一个模组的两个加载器版本互斥，"
                    + "归「重复模组」，不算合并冲突");
        }
        return new Result(overrides, merged, notes);
    }

    /**
     * 分档：先看命名空间约定，再看上游是哪种读法。
     *
     * @param path 制品内的资源路径（{@code assets/…} 或 {@code data/…}）
     */
    public static Disposition dispositionOf(String path) {
        String[] parts = path.split("/");
        String namespace = parts.length > 2 ? parts[1] : "";
        // 先判读法，再判命名空间：标签与语言无论落在哪个 ns 都是并集（TagLoader / ClientLanguage）。
        if (path.contains("/tags/")) {
            return Disposition.MERGED_TAGS;
        }
        if (path.contains("/lang/")) {
            return Disposition.MERGED_LANG;
        }
        if (SHARED_NAMESPACES.contains(namespace)) {
            return Disposition.MERGED_SHARED_NAMESPACE;
        }
        if (path.startsWith("data/")) {
            return Disposition.DUPLICATE_ID;
        }
        return Disposition.SHADOWED;
    }

    /** 供装配层按分档取名字：记录表与启动摘要共用一套写法。 */
    public static Map<String, Integer> census(List<PathOverride> overrides) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Disposition disposition : Disposition.values()) {
            counts.put(disposition.name(), 0);
        }
        for (PathOverride override : overrides) {
            counts.merge(override.disposition().name(), 1, Integer::sum);
        }
        return counts;
    }
}
