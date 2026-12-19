package dev.unimute.host;

import dev.unimute.convert.SourceJar;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 五档装载顺序第 1 档（机制修改）的证据端口：**每一条都由真字节或真条目名回答**，取不到就答
 * {@link LoadOrder.Signal#UNKNOWN} 并计数。
 *
 * <h2>为什么这两条以前恒为 UNKNOWN</h2>
 *
 * <p>装配层建 {@link LoadOrder} 的端口时手上只有本次加载的模组类集合：注册点扫描要读制品字节、
 * {@code data/minecraft/**} 覆盖要读条目名，两样当时都没取。于是「没取到」在代码里长成了
 * {@code Signal.UNKNOWN}，而第 1 档因此一件都判不出来——报表上看着像「这批模组都不是机制修改类」。
 *
 * <h2>现在这两条怎么回答</h2>
 *
 * <ol>
 *   <li><b>注册进原版注册表</b>：{@link RegistrySiteScanner} 的规则表（唯一那张）在计划期扫过这件制品的类字节，
 *       {@code matched>0} → {@link LoadOrder.Signal#PRESENT}；{@code matched==0 且 unmatched>0} →
 *       {@link LoadOrder.Signal#UNKNOWN}（规则表认不出那个形态，不是制品没注册）；{@code scanned=0}（没有类字节可扫，
 *       例如全部内容在嵌套容器里而容器读不开）→ 也是 {@code UNKNOWN}；只有「扫过、且一条都没中」才
 *       {@link LoadOrder.Signal#ABSENT}。</li>
 *   <li><b>带 {@code data/minecraft/**} 覆盖</b>：制品条目名里有没有 {@code data/minecraft/} 前缀。同样只有
 *       「全部容器都枚举成功、且一条都没有」才答 {@code ABSENT}。</li>
 * </ol>
 *
 * <h2>UNKNOWN 必须能被数出来</h2>
 *
 * <p>{@link #summary()} 给的是三态件数并列的一行（{@code load-order tier1 yes=… no=… unknown=…}）。
 * 如果 {@code unknown} 恒等于件数，说明这两个证据源又断了——这是这一档唯一能被看见的方式。
 */
final class LoadOrderFacts implements LoadOrder.Evidence {

    /**
     * 一件制品的两项机制事实，连同「取全了没有」。
     *
     * @param sites      注册点扫描结果（规则表那一张，扫的是这件制品的全部容器）
     * @param dataOverride 有没有 {@code data/minecraft/**} 覆盖
     * @param dataNote   这一格判据的原文（人话，进摘要）
     * @param complete   这件制品的条目是否**全部枚举成功**；有容器读不开时为 {@code false}，
     *                   此时「没有」只是加载器的视野缺口
     */
    record Mechanics(RegistrySiteScanner.Scan sites, LoadOrder.Signal dataOverride, String dataNote, boolean complete) {
        Mechanics {
            Objects.requireNonNull(sites, "mechanics.sites");
            Objects.requireNonNull(dataOverride, "mechanics.dataOverride");
            Objects.requireNonNull(dataNote, "mechanics.dataNote");
        }

        /**
         * 从**这一次读到的**制品取事实：类字节给注册点扫描，条目名给 data 覆盖。
         *
         * <p>逐容器扫再合并，而不是把所有类字节装进一张表：制品可以把几十个库放进 {@code META-INF/jars/}，
         * 一次装齐等于为了一个三态枚举把整只 jar 复读进内存。
         */
        static Mechanics of(SourceJar jar) throws IOException {
            List<SourceJar> views = new ArrayList<>();
            views.add(jar);
            boolean complete = true;
            for (String nested : jar.nestedJars()) {
                Optional<SourceJar> view = jar.sub(nested);
                if (view.isEmpty()) {
                    complete = false;
                    continue;
                }
                views.add(view.get());
            }
            int scanned = 0;
            List<RegistrySiteScanner.Site> matched = new ArrayList<>();
            List<String> unmatched = new ArrayList<>();
            boolean anyScanned = false;
            String firstDataEntry = "";
            for (SourceJar view : views) {
                Map<String, byte[]> classes = new TreeMap<>();
                for (String name : view.entryNames()) {
                    if (name.endsWith(".class")) {
                        classes.put(name.substring(0, name.length() - ".class".length()), view.requireEntry(name));
                    }
                    if (firstDataEntry.isEmpty() && name.startsWith(DATA_OVERRIDE_PREFIX)) {
                        firstDataEntry = name;
                    }
                }
                RegistrySiteScanner.Scan scan = RegistrySiteScanner.scan(classes);
                if (!scan.scannedSites()) {
                    continue;
                }
                anyScanned = true;
                scanned += scan.scannedClasses();
                matched.addAll(scan.matched());
                unmatched.addAll(scan.unmatched());
            }
            RegistrySiteScanner.Scan sites = anyScanned
                    ? new RegistrySiteScanner.Scan(scanned, matched, unmatched, true)
                    : RegistrySiteScanner.Scan.notScanned();
            if (!firstDataEntry.isEmpty()) {
                return new Mechanics(sites, LoadOrder.Signal.PRESENT,
                        "带 " + DATA_OVERRIDE_PREFIX + " 覆盖，例如 " + firstDataEntry, complete);
            }
            if (!complete) {
                return new Mechanics(sites, LoadOrder.Signal.UNKNOWN,
                        "有容器读不开：加载器没看见 " + DATA_OVERRIDE_PREFIX + " 条目，但这不等于它没有", complete);
            }
            return new Mechanics(sites, LoadOrder.Signal.ABSENT, "没有 " + DATA_OVERRIDE_PREFIX + " 条目", complete);
        }
    }

    /** 原版数据包覆盖的条目名前缀：判据就是这一个字符串，别处不再写一份。 */
    static final String DATA_OVERRIDE_PREFIX = "data/minecraft/";

    private final LoadClassSet classes;
    private final Map<String, Mechanics> mechanics;
    private final Map<String, LoadOrder.Signal> registry = new TreeMap<>();
    private final Map<String, LoadOrder.Signal> data = new TreeMap<>();
    private final Map<String, String> unknownReasons = new TreeMap<>();

    private LoadOrderFacts(LoadClassSet classes, Map<String, Mechanics> mechanics) {
        this.classes = Objects.requireNonNull(classes, "facts.classes");
        this.mechanics = Map.copyOf(Objects.requireNonNull(mechanics, "facts.mechanics"));
    }

    /**
     * @param classes   本次加载的类集合（第 5 档「改别的模组」的判据仍由它回答）
     * @param mechanics 制品文件名 → 计划期取到的机制事实；缺席的件答 {@code UNKNOWN} 并计数
     */
    static LoadOrderFacts of(LoadClassSet classes, Map<String, Mechanics> mechanics) {
        return new LoadOrderFacts(classes, mechanics);
    }

    @Override
    public LoadOrder.Owner ownerOf(String targetClass, String ownArtifact) {
        LoadClassSet.Lookup lookup = classes.lookup(targetClass.replace('.', '/'));
        if (lookup instanceof LoadClassSet.Lookup.Found found) {
            String outer = ArtifactSources.outerFileName(ownArtifact);
            String declared = found.entry().artifact();
            return declared.equals(outer) || declared.equals(ownArtifact)
                    ? LoadOrder.Owner.OWN
                    : LoadOrder.Owner.OTHER_MOD;
        }
        // Absent / NotCovered 都只是「加载器没看见」：目标可能是原版类（装配层手上没有原版索引），
        // 也可能是没被载入的制品。两种情形都不许答成「不是原版」，那会把第 1 档判成第 5 档。
        return LoadOrder.Owner.UNKNOWN;
    }

    @Override
    public LoadOrder.Signal registersIntoVanillaRegistry(String artifact) {
        return registry.computeIfAbsent(artifact, this::registrySignal);
    }

    @Override
    public LoadOrder.Signal overridesVanillaData(String artifact) {
        return data.computeIfAbsent(artifact, this::dataSignal);
    }

    private LoadOrder.Signal registrySignal(String artifact) {
        Mechanics facts = mechanics.get(artifact);
        if (facts == null) {
            return unknown(artifact, "注册进原版注册表",
                    "计划期没有这件制品的事实（它没走到转换，或转换前就被拒）");
        }
        RegistrySiteScanner.Scan scan = facts.sites();
        if (!scan.matched().isEmpty()) {
            return LoadOrder.Signal.PRESENT;
        }
        if (!scan.unmatched().isEmpty()) {
            return unknown(artifact, "注册进原版注册表",
                    "看到 " + scan.unmatched().size() + " 个像注册的调用形态，规则表没覆盖（第一处 "
                            + scan.unmatched().get(0) + "）——这是加载器的判据不够，不是它没注册");
        }
        if (!scan.scannedSites()) {
            return unknown(artifact, "注册进原版注册表",
                    "没有类字节可扫（全部内容在嵌套容器里，或容器读不开）");
        }
        if (!facts.complete()) {
            return unknown(artifact, "注册进原版注册表",
                    "有容器读不开：扫过的 " + scan.scannedClasses() + " 个类里没有注册站点，但这不等于没有");
        }
        return LoadOrder.Signal.ABSENT;
    }

    private LoadOrder.Signal dataSignal(String artifact) {
        Mechanics facts = mechanics.get(artifact);
        if (facts == null) {
            return unknown(artifact, "data/minecraft 覆盖", "计划期没有这件制品的事实");
        }
        if (facts.dataOverride() == LoadOrder.Signal.UNKNOWN) {
            return unknown(artifact, "data/minecraft 覆盖", facts.dataNote());
        }
        return facts.dataOverride();
    }

    private LoadOrder.Signal unknown(String artifact, String what, String reason) {
        unknownReasons.put(artifact + "|" + what, reason);
        return LoadOrder.Signal.UNKNOWN;
    }

    /** 逐条的「加载器没取到什么」（进摘要，一行一条）。 */
    List<String> gapLines() {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> entry : unknownReasons.entrySet()) {
            lines.add("load-order tier1 unknown " + entry.getKey().replace('|', ' ') + " —— " + entry.getValue());
        }
        return List.copyOf(lines);
    }

    /**
     * 摘要：三态件数并列 + 站点读数。**{@code unknown} 恒等于件数就是「这两个证据源又断了」**，
     * 所以件数也必须印出来，否则「全是 UNKNOWN」与「只有几件没取到」看起来一样。
     */
    String summary() {
        int yes = 0;
        int no = 0;
        int unknown = 0;
        int sites = 0;
        int unmatched = 0;
        int notScanned = 0;
        int unreadable = 0;
        for (String artifact : new TreeSet<>(union(registry.keySet(), data.keySet()))) {
            LoadOrder.Signal registrySignal = registry.get(artifact);
            LoadOrder.Signal dataSignal = data.get(artifact);
            if (registrySignal == null || dataSignal == null) {
                // 只问了一半的制品：另一半没被问过，就不能替它下结论。
                unknown++;
                continue;
            }
            Mechanics facts = mechanics.get(artifact);
            if (facts != null) {
                sites += facts.sites().matched().size();
                unmatched += facts.sites().unmatched().size();
                if (!facts.sites().scannedSites()) {
                    notScanned++;
                }
                if (!facts.complete()) {
                    unreadable++;
                }
            }
            if (registrySignal == LoadOrder.Signal.PRESENT || dataSignal == LoadOrder.Signal.PRESENT) {
                yes++;
            } else if (registrySignal == LoadOrder.Signal.UNKNOWN || dataSignal == LoadOrder.Signal.UNKNOWN) {
                unknown++;
            } else {
                no++;
            }
        }
        int artifacts = yes + no + unknown;
        return "load-order tier1 artifacts=" + artifacts + " yes=" + yes + " no=" + no + " unknown=" + unknown
                + " registry-sites=" + sites + " unmatched=" + unmatched
                + " not-scanned=" + notScanned + " unreadable=" + unreadable;
    }

    private static List<String> union(java.util.Set<String> left, java.util.Set<String> right) {
        Map<String, Boolean> merged = new LinkedHashMap<>();
        for (String key : left) {
            merged.put(key, Boolean.TRUE);
        }
        for (String key : right) {
            merged.put(key, Boolean.TRUE);
        }
        return List.copyOf(merged.keySet());
    }
}
