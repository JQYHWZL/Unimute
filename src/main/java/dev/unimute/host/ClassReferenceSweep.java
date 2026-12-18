package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.TypePath;

/**
 * 「不许缺类」（CREW 23）：把被加载类里的类型引用逐个拿去**装载结束后的一次性类空间快照**里解析，
 * 解析不到的列成清单，带码进启动摘要。
 *
 * <h2>为什么不能等 {@code NoClassDefFoundError}</h2>
 *
 * <p>缺类在 JVM 里是**首次触达**才炸：一条从未走到的分支引用了不存在的类，游戏可以跑很久都不报；
 * 玩家走到那条分支时才崩，崩溃现场没有「谁的类没发」这层信息。字节与类空间都在我们手上，所以这件事的
 * 唯一正确时机是装载之后、交给游戏之前。
 *
 * <h2>为什么是快照而不是实时查</h2>
 *
 * <p>实时查 {@code loader.getResource(...)} 的结论随运行顺序抖动：同一个制品，先跑一次和第二次跑出来的
 * 清单可能不同，而清单是要进报告、要被复算的。所以类空间在装载结束后**一次性取快照**，快照带指纹
 * （来源数 + 每源条目数 + 校验和），清单由「引用集合 × 快照」算出，与线程调度无关。
 *
 * <h2>三个 verdict 分开，不许合成一个「缺类」</h2>
 *
 * <ul>
 *   <li>{@link #CLASS_REFERENCE_UNRESOLVED}：**处处没有**——真缺；</li>
 *   <li>{@link #PRESENT_BUT_UNDEFINED}：条子在某个来源里，但类加载器没定义它（排除规则把它挡了）。
 *       这一档不是「没发」，是「发了但没进去」，判据里必须带上挡住它的那条规则原文；</li>
 *   <li>{@link #PRESENT_IN_UNMOUNTED_NESTED}：只在**未挂载的嵌套层**里——那说明嵌套层没展开，
 *       是覆盖面问题，不是缺件。</li>
 * </ul>
 *
 * <p><b>类在但成员/签名不在不算缺类</b>：那走既有的 {@code MEMBER_*} 一族，两件事混在一张清单里，
 * 读的人会去补类，而真正要补的是成员。
 *
 * <h2>行内列固定（九列）</h2>
 *
 * <p>{@code className / refKind / referrer / refSite / evidencedFrom / verdict / owner / criterion / shadowed}，
 * 排序键 {@code (verdict, className, referrer, refSite)}；**不含时间戳与绝对路径**——两类都会让同一份输入
 * 产出两份不同的报告。
 *
 * <h2>归因默认</h2>
 *
 * <p>命中垫片族前缀（{@code net/fabricmc/**}、{@code net/minecraftforge/**}、{@code org/spongepowered/**}、
 * {@code org/apache/logging/**}）→ 我方债；其余 {@code unattributed}。**判模组债之前必须先证明
 * 「库清单齐全 + 嵌套层已展开」**——证明不了就写未归因，不许推给模组（假缺口比真缺口更贵）。
 */
public final class ClassReferenceSweep {

    /** 处处没有：真缺。码表只有一处来源（{@link CapabilityGapCodes.Code#CLASS_REFERENCE_UNRESOLVED}），这里不另写一份字面量。 */
    public static final String CLASS_REFERENCE_UNRESOLVED =
            CapabilityGapCodes.Code.CLASS_REFERENCE_UNRESOLVED.code();

    /** 有条目但类加载器没定义它（被排除规则挡住）。 */
    public static final String PRESENT_BUT_UNDEFINED = "PRESENT_BUT_UNDEFINED";

    /** 只出现在未挂载的嵌套层里：覆盖面问题，不是缺件。 */
    public static final String PRESENT_IN_UNMOUNTED_NESTED = "PRESENT_IN_UNMOUNTED_NESTED";

    /** 摘要里最多列几条明细。 */
    public static final int DETAIL_LIMIT = 10;

    /** 我方债的归因标签（与 {@code HostBridge.ATTRIBUTION_OURS} 同义，这里不 import 宿主的 UI 类）。 */
    public static final String OWNER_LOADER = "loader";

    /** 归因不明：证据不足时不许猜一个更顺耳的。 */
    public static final String OWNER_UNATTRIBUTED = "unattributed";

    /** 命中这些前缀的类由我们提供（垫片面），缺了就是我们的债。 */
    private static final List<String> SHIM_PREFIXES =
            List.of("net/fabricmc/", "net/minecraftforge/", "org/spongepowered/", "org/apache/logging/");

    /** 类空间的来源种类，顺序即优先级（命中即止）。 */
    public enum Source {
        PLATFORM,
        LIBRARY,
        HOST_JAR,
        SHIM,
        HOST_OR_INJECTED,
        MOD,
        NESTED
    }

    /**
     * 类空间里的一条：哪个来源、哪个坐标下有这么个类。
     *
     * @param source 来源种类
     * @param coord  坐标（{@code library:g:a:v} / {@code mod:x.jar!/entry} / {@code nested:outer!/inner} …）
     * @param digest 该来源内容指纹（用来给快照自证；同一份输入必须得到同一个值）
     */
    public record Presence(Source source, String coord, String digest) {
        public Presence {
            Objects.requireNonNull(source, "presence.source");
            Objects.requireNonNull(coord, "presence.coord");
            Objects.requireNonNull(digest, "presence.digest");
        }
    }

    /**
     * 装载结束后的类空间快照：类型内部名 → 命中它的全部来源（按优先级排序）。
     *
     * <p>构造时**已经定型**：之后的解析不再问类加载器，所以同一份快照 + 同一批引用必然得到同一份清单。
     */
    public static final class Snapshot {

        private final Map<String, List<Presence>> byName;
        private final String fingerprint;

        private Snapshot(Map<String, List<Presence>> byName, String fingerprint) {
            this.byName = byName;
            this.fingerprint = fingerprint;
        }

        /**
         * 造一份快照。
         *
         * @param presences 类型内部名 → 命中它的来源（同一来源里重复登记会被去重）
         */
        public static Snapshot of(Map<String, List<Presence>> presences) {
            Objects.requireNonNull(presences, "presences");
            Map<String, List<Presence>> sorted = new TreeMap<>();
            for (Map.Entry<String, List<Presence>> entry : presences.entrySet()) {
                List<Presence> ordered = new ArrayList<>(entry.getValue());
                ordered.sort(java.util.Comparator.comparing(Presence::source).thenComparing(Presence::coord));
                Set<Presence> unique = new LinkedHashSet<>(ordered);
                if (!unique.isEmpty()) {
                    sorted.put(entry.getKey(), List.copyOf(unique));
                }
            }
            return new Snapshot(Map.copyOf(sorted), fingerprintOf(sorted));
        }

        /** 空快照（零模组、也没有任何来源时的那一张）。 */
        public static Snapshot empty() {
            return of(Map.of());
        }

        /** 快照指纹：来源数 + 条目数 + 每源校验和的稳定串。同一份输入两次必须一致。 */
        public String fingerprint() {
            return fingerprint;
        }

        /** 这个类型在快照里的全部来源（按优先级排序）；没有就是空。 */
        public List<Presence> presencesOf(String internalName) {
            return byName.getOrDefault(internalName, List.of());
        }

        /** 快照里的类型数。 */
        public int size() {
            return byName.size();
        }

        private static String fingerprintOf(Map<String, List<Presence>> sorted) {
            Map<String, TreeSet<String>> digests = new TreeMap<>();
            int entries = 0;
            for (List<Presence> list : sorted.values()) {
                for (Presence presence : list) {
                    digests.computeIfAbsent(presence.source().name() + ":" + presence.coord(),
                            ignored -> new TreeSet<>()).add(presence.digest());
                    entries++;
                }
            }
            StringBuilder builder = new StringBuilder();
            builder.append("sources=").append(digests.size()).append(";entries=").append(entries);
            for (Map.Entry<String, TreeSet<String>> entry : digests.entrySet()) {
                builder.append(';').append(entry.getKey()).append('=').append(String.join(",", entry.getValue()));
            }
            return builder.toString();
        }
    }

    /**
     * 一条被解析过（或解析不到）的引用。
     *
     * @param className     被引用的类型（内部名）
     * @param refKind       引用形态：{@code descriptor} / {@code new} / {@code checkcast} / {@code anewarray} /
     *                      {@code instanceof} / {@code ldc} / {@code annotation} / {@code trycatch} / {@code invokedynamic}
     * @param referrer      谁引用它（内部名）
     * @param referrerLoaded 引用者自身有没有被加载（未加载的模组类也进清单，但要单列这一栏）
     * @param refSite       引用位置：{@code 方法名+描述符} 或 {@code <class>}（字段/注解/父类在类级）
     * @param evidencedFrom 结论的依据：命中的来源坐标，或 {@code none}
     * @param verdict       三档之一；解析成功时为 {@code RESOLVED}
     * @param owner         归因：{@code loader} 或 {@code unattributed}
     * @param criterion     判据原文：{@code PRESENT_BUT_UNDEFINED} 时是挡住它的排除规则，其余是这一档为什么算它
     * @param shadowed      同名多来源时列出被压在后面的那些坐标（空串表示没有）
     */
    public record Row(
            String className,
            String refKind,
            String referrer,
            boolean referrerLoaded,
            String refSite,
            String evidencedFrom,
            String verdict,
            String owner,
            String criterion,
            String shadowed) {
        public Row {
            Objects.requireNonNull(className, "row.className");
            Objects.requireNonNull(refKind, "row.refKind");
            Objects.requireNonNull(referrer, "row.referrer");
            Objects.requireNonNull(refSite, "row.refSite");
            Objects.requireNonNull(evidencedFrom, "row.evidencedFrom");
            Objects.requireNonNull(verdict, "row.verdict");
            Objects.requireNonNull(owner, "row.owner");
            Objects.requireNonNull(criterion, "row.criterion");
            Objects.requireNonNull(shadowed, "row.shadowed");
        }

        /** 这一行算不算「未解析」（两档不是缺件，但都要看得见）。 */
        public boolean unresolved() {
            return !"RESOLVED".equals(verdict);
        }

        /** 摘要里的一行：九列按固定顺序，用空格分隔；空值写 {@code -}，不留连续空白。 */
        public String line() {
            return "className=" + className
                    + " refKind=" + refKind
                    + " referrer=" + referrer
                    + " referrerLoaded=" + referrerLoaded
                    + " refSite=" + dashIfBlank(refSite)
                    + " evidencedFrom=" + evidencedFrom
                    + " verdict=" + verdict
                    + " owner=" + owner
                    + " criterion=" + dashIfBlank(criterion)
                    + " shadowed=" + dashIfBlank(shadowed);
        }
    }

    /**
     * 一次扫描的结论。
     *
     * @param referenced 引用类型总数（去重后的类型数）
     * @param resolved   解析成功数
     * @param rows       全部行（已按 (verdict, className, referrer, refSite) 排序）
     * @param fingerprint 快照指纹（结论可复算的全部依据都在这条串里）
     */
    public record Result(int referenced, int resolved, List<Row> rows, String fingerprint) {
        public Result {
            rows = List.copyOf(Objects.requireNonNull(rows, "result.rows"));
            Objects.requireNonNull(fingerprint, "result.fingerprint");
            if (referenced < 0 || resolved < 0 || resolved > referenced) {
                throw new IllegalArgumentException(
                        "三数自相矛盾：referenced=" + referenced + " resolved=" + resolved);
            }
        }

        /** 未解析数 = 三档里不是 RESOLVED 的那些（按类型去重，与 referenced 同一口径）。 */
        public int unresolved() {
            Set<String> names = new TreeSet<>();
            for (Row row : rows) {
                if (row.unresolved()) {
                    names.add(row.className());
                }
            }
            return names.size();
        }

        /** 清单非空即缺陷。 */
        public boolean clean() {
            return unresolved() == 0;
        }

        /** 三数 + 前 {@value #DETAIL_LIMIT} 条未解析明细；清单为空时也要印三数。 */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            lines.add("class-reference 引用类型总数=" + referenced + " 解析成功=" + resolved
                    + " 未解析=" + unresolved() + " snapshot=" + fingerprint
                    + (clean() ? "（本次没有缺类）" : ""));
            int shown = 0;
            for (Row row : rows) {
                if (!row.unresolved()) {
                    continue;
                }
                if (shown == DETAIL_LIMIT) {
                    lines.add("class-reference …另有 " + (unresolved() - DETAIL_LIMIT)
                            + " 个未解析类型未列出（明细按 (verdict,className,referrer,refSite) 排序，完整清单进报告）");
                    break;
                }
                lines.add("class-reference " + row.verdict() + " " + row.line());
                shown++;
            }
            return List.copyOf(lines);
        }
    }

    /** 一条待解析的引用。 */
    public record Reference(String className, String refKind, String refSite) {
        public Reference {
            Objects.requireNonNull(className, "reference.className");
            Objects.requireNonNull(refKind, "reference.refKind");
            Objects.requireNonNull(refSite, "reference.refSite");
        }
    }

    /** 引用者侧的一批类。 */
    public record Referrer(String internalName, boolean loaded, List<Reference> references) {
        public Referrer {
            Objects.requireNonNull(internalName, "referrer.internalName");
            references = List.copyOf(Objects.requireNonNull(references, "referrer.references"));
        }
    }

    private ClassReferenceSweep() {}

    /**
     * 用快照解析一批引用者。
     *
     * @param snapshot        装载结束后的类空间快照
     * @param referrers       引用者（含未被加载的模组类；{@code loaded} 标出哪一种）
     * @param undefinedReason 判定「有条目但没定义」时贴出来的排除规则原文；没有就给空串
     */
    /**
     * 一个来源的输入：坐标 + 内容指纹 + 它提供的类型。
     *
     * <p>三个都要：坐标回答「在哪」，指纹回答「是不是同一份」（快照自证靠它），类型回答「提供了什么」。
     * 只记名字的来源会让快照无法复算——同一份输入两次跑出两份报告，清单就没人敢信。
     *
     * @param source    来源种类
     * @param coord     坐标：{@code library:g:a:v} / {@code mod:x.jar!/entry} / {@code nested:outer!/inner} …
     * @param digest    该来源的内容指纹（jar 的 sha256，或类字节集合的稳定校验和）
     * @param typeNames 这个来源提供的类型内部名
     */
    public record SourceInput(Source source, String coord, String digest, Set<String> typeNames) {
        public SourceInput {
            Objects.requireNonNull(source, "sourceInput.source");
            Objects.requireNonNull(coord, "sourceInput.coord");
            Objects.requireNonNull(digest, "sourceInput.digest");
            typeNames = Set.copyOf(Objects.requireNonNull(typeNames, "sourceInput.typeNames"));
        }
    }

    /**
     * 把七类来源折成一张快照。
     *
     * <p>**输入顺序无关**：每个类型的来源列表按 (source, coord) 排序后再定指纹，所以「先装谁后装谁」
     * 不会让清单抖动——那正是实时查加载器最大的毛病。
     */
    public static Snapshot snapshotOf(List<SourceInput> inputs) {
        Objects.requireNonNull(inputs, "inputs");
        Map<String, List<Presence>> presences = new TreeMap<>();
        for (SourceInput input : inputs) {
            Presence presence = new Presence(input.source(), input.coord(), input.digest());
            for (String type : input.typeNames()) {
                presences.computeIfAbsent(type, ignored -> new ArrayList<>()).add(presence);
            }
        }
        return Snapshot.of(presences);
    }

    /** 上一次装载的结论：启动摘要与 Mod 屏读**同一个对象**（两条路径各算一份必然出两个数）。 */
    private static volatile Result last;

    /** 登记本次结论（装载结束时调一次）；同时被摘要与 Mod 屏读到。 */
    public static void publish(Result result) {
        last = Objects.requireNonNull(result, "result");
    }

    /** 本次运行登记过的结论；还没跑过时为空，不是「零缺类」。 */
    public static Optional<Result> last() {
        return Optional.ofNullable(last);
    }

    /** 用例之间清掉登记值（静态状态不许串）。 */
    public static void reset() {
        last = null;
    }

    public static Result sweep(Snapshot snapshot, List<Referrer> referrers, String undefinedReason) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(referrers, "referrers");
        String reason = java.util.Optional.ofNullable(undefinedReason).orElse("");

        Set<String> types = new TreeSet<>();
        List<Row> rows = new ArrayList<>();
        for (Referrer referrer : referrers) {
            for (Reference reference : referrer.references()) {
                if (reference.className().equals(referrer.internalName())) {
                    continue;
                }
                types.add(reference.className());
                List<Presence> presences = snapshot.presencesOf(reference.className());
                rows.add(row(reference, referrer, presences, reason));
            }
        }
        rows.sort(java.util.Comparator.comparing(Row::verdict)
                .thenComparing(Row::className)
                .thenComparing(Row::referrer)
                .thenComparing(Row::refSite));
        int resolved = 0;
        for (String type : types) {
            Optional<Presence> mounted = firstMounted(snapshot.presencesOf(type));
            if (mounted.isPresent()) {
                resolved++;
            }
        }
        return new Result(types.size(), resolved, rows, snapshot.fingerprint());
    }

    private static Row row(Reference reference, Referrer referrer, List<Presence> presences, String reason) {
        Optional<Presence> mounted = firstMounted(presences);
        String owner = ownerOf(reference.className());
        String shadowed = shadowedOf(presences, mounted.orElse(null));
        if (mounted.isPresent()) {
            return new Row(reference.className(), reference.refKind(), referrer.internalName(),
                    referrer.loaded(), reference.refSite(), mounted.get().coord(), "RESOLVED", owner, "", shadowed);
        }
        Optional<Presence> nestedOnly = presences.stream()
                .filter(presence -> presence.source() == Source.NESTED)
                .findFirst();
        if (nestedOnly.isPresent()) {
            return new Row(reference.className(), reference.refKind(), referrer.internalName(),
                    referrer.loaded(), reference.refSite(), nestedOnly.get().coord(), PRESENT_IN_UNMOUNTED_NESTED,
                    owner, "只在未挂载的嵌套层里：嵌套层没展开，是覆盖面问题，不是缺件", shadowed);
        }
        if (!presences.isEmpty()) {
            Presence present = presences.get(0);
            return new Row(reference.className(), reference.refKind(), referrer.internalName(),
                    referrer.loaded(), reference.refSite(), present.coord(), PRESENT_BUT_UNDEFINED,
                    owner, reason, shadowed);
        }
        return new Row(reference.className(), reference.refKind(), referrer.internalName(), referrer.loaded(),
                reference.refSite(), "none", CLASS_REFERENCE_UNRESOLVED, owner,
                "七类来源按 platform → library → host-jar → shim → host/injected → mod → nested 逐个查过，都没有", "");
    }

    /** 第一个「挂载着的」来源：{@code NESTED} 表示未挂载的嵌套层，不算命中。 */
    private static Optional<Presence> firstMounted(List<Presence> presences) {
        return presences.stream().filter(presence -> presence.source() != Source.NESTED).findFirst();
    }

    private static String shadowedOf(List<Presence> presences, Presence mounted) {
        return java.util.Optional.ofNullable(mounted)
                .filter(hit -> presences.size() >= 2)
                .map(hit -> presences.stream()
                        .filter(presence -> !presence.equals(hit))
                        .map(presence -> presence.source().name() + ":" + presence.coord())
                        .collect(java.util.stream.Collectors.joining(",")))
                .orElse("");
    }

    private static String ownerOf(String internalName) {
        for (String prefix : SHIM_PREFIXES) {
            if (internalName.startsWith(prefix)) {
                return OWNER_LOADER;
            }
        }
        return OWNER_UNATTRIBUTED;
    }

    private static String dashIfBlank(String value) {
        return java.util.Optional.ofNullable(value).filter(text -> !text.isBlank()).orElse("-");
    }

    /**
     * 一个类里出现的全部类型引用（内部名 → 每个类型的引用形态与位置）。
     *
     * <p>六个出处全收：描述符、{@code new}/{@code checkcast}/{@code anewarray}/{@code instanceof}、
     * {@code ldc} 的 {@code Type}、注解（含注解值里的 {@code X.class}）、{@code try-catch} 与 {@code invokedynamic}。
     * 少扫一个就会出现「清单是空的、运行期照样崩」。
     *
     * @param classBytes 类字节
     * @return 引用列表（同一类型可能有多条，形态/位置不同）
     */
    public static List<Reference> referencesOf(byte[] classBytes) {
        Objects.requireNonNull(classBytes, "classBytes");
        Collector collector = new Collector();
        new ClassReader(classBytes).accept(collector, ClassReader.SKIP_DEBUG);
        return collector.references();
    }

    /** 便捷：把引用折叠成「类型 → 出现过的形态集合」。 */
    public static Map<String, Set<String>> kindsOf(List<Reference> references) {
        Map<String, Set<String>> kinds = new LinkedHashMap<>();
        for (Reference reference : references) {
            kinds.computeIfAbsent(reference.className(), ignored -> new LinkedHashSet<>())
                    .add(reference.refKind());
        }
        return kinds;
    }

    /** 六个出处全收的访问器。 */
    private static final class Collector extends ClassVisitor {

        private final List<Reference> references = new ArrayList<>();
        private String self;
        private String site = "<class>";

        private Collector() {
            super(Opcodes.ASM9);
        }

        List<Reference> references() {
            return List.copyOf(references);
        }

        private void add(String internalName, String kind) {
            java.util.Optional.ofNullable(internalName)
                    .filter(name -> !name.isEmpty() && !name.equals(self))
                    .map(name -> name.startsWith("[") ? Type.getType(name).getElementType().getInternalName() : name)
                    .ifPresent(name -> references.add(new Reference(name, kind, site)));
        }

        private void addType(Type type, String kind) {
            java.util.Optional.ofNullable(type).ifPresent(present -> {
                if (present.getSort() == Type.ARRAY) {
                    addType(present.getElementType(), kind);
                } else if (present.getSort() == Type.OBJECT) {
                    add(present.getInternalName(), kind);
                }
            });
        }

        private void addDescriptor(String descriptor, String kind) {
            java.util.Optional.ofNullable(descriptor)
                    .filter(text -> !text.isEmpty())
                    .ifPresent(text -> {
                        if (text.startsWith("(")) {
                            for (Type argument : Type.getArgumentTypes(text)) {
                                addType(argument, kind);
                            }
                            addType(Type.getReturnType(text), kind);
                        } else {
                            addType(Type.getType(text), kind);
                        }
                    });
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName,
                String[] interfaces) {
            this.self = name;
            add(superName, "descriptor");
            if (interfaces != null) {
                for (String implemented : interfaces) {
                    add(implemented, "descriptor");
                }
            }
            super.visit(version, access, name, signature, superName, interfaces);
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            addDescriptor(descriptor, "descriptor");
            return super.visitField(access, name, descriptor, signature, value);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                String[] exceptions) {
            this.site = name + descriptor;
            addDescriptor(descriptor, "descriptor");
            if (exceptions != null) {
                for (String thrown : exceptions) {
                    add(thrown, "descriptor");
                }
            }
            return new MethodCollector();
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            addDescriptor(descriptor, "annotation");
            return new AnnotationCollector();
        }

        @Override
        public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor,
                boolean visible) {
            addDescriptor(descriptor, "annotation");
            return new AnnotationCollector();
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            add(name, "descriptor");
            add(outerName, "descriptor");
        }

        private final class MethodCollector extends MethodVisitor {

            private MethodCollector() {
                super(Opcodes.ASM9);
            }

            private String kindOf(int opcode) {
                return switch (opcode) {
                    case Opcodes.NEW -> "new";
                    case Opcodes.ANEWARRAY -> "anewarray";
                    case Opcodes.CHECKCAST -> "checkcast";
                    case Opcodes.INSTANCEOF -> "instanceof";
                    default -> "typeinsn";
                };
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                add(type, kindOf(opcode));
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                add(owner, "descriptor");
                addDescriptor(descriptor, "descriptor");
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                    boolean isInterface) {
                add(owner, "descriptor");
                addDescriptor(descriptor, "descriptor");
            }

            @Override
            public void visitInvokeDynamicInsn(String name, String descriptor, org.objectweb.asm.Handle bsm,
                    Object... bsmArgs) {
                addDescriptor(descriptor, "invokedynamic");
                if (bsm != null) {
                    add(bsm.getOwner(), "invokedynamic");
                    addDescriptor(bsm.getDesc(), "invokedynamic");
                }
                for (Object argument : bsmArgs) {
                    if (argument instanceof Type type) {
                        addType(type, "invokedynamic");
                    } else if (argument instanceof org.objectweb.asm.Handle handle) {
                        add(handle.getOwner(), "invokedynamic");
                        addDescriptor(handle.getDesc(), "invokedynamic");
                    }
                }
            }

            @Override
            public void visitLdcInsn(Object value) {
                if (value instanceof Type type) {
                    addType(type, "ldc");
                } else if (value instanceof org.objectweb.asm.Handle handle) {
                    add(handle.getOwner(), "ldc");
                    addDescriptor(handle.getDesc(), "ldc");
                }
            }

            @Override
            public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
                addDescriptor(descriptor, "anewarray");
            }

            @Override
            public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
                add(type, "trycatch");
            }

            @Override
            public AnnotationVisitor visitAnnotationDefault() {
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                addDescriptor(descriptor, "annotation");
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor,
                    boolean visible) {
                addDescriptor(descriptor, "annotation");
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) {
                addDescriptor(descriptor, "annotation");
                return new AnnotationCollector();
            }

            @Override
            public void visitLocalVariable(String name, String descriptor, String signature, Label start,
                    Label end, int index) {
                addDescriptor(descriptor, "descriptor");
            }
        }

        private final class AnnotationCollector extends AnnotationVisitor {

            private AnnotationCollector() {
                super(Opcodes.ASM9);
            }

            @Override
            public void visit(String name, Object value) {
                if (value instanceof Type type) {
                    addType(type, "annotation");
                }
            }

            @Override
            public void visitEnum(String name, String descriptor, String value) {
                addDescriptor(descriptor, "annotation");
            }

            @Override
            public AnnotationVisitor visitAnnotation(String name, String descriptor) {
                addDescriptor(descriptor, "annotation");
                return new AnnotationCollector();
            }

            @Override
            public AnnotationVisitor visitArray(String name) {
                return new AnnotationCollector();
            }
        }
    }
}
