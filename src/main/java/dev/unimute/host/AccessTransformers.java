package dev.unimute.host;

import dev.unimute.inject.widen.WideningListener;
import dev.unimute.inject.widen.WideningPlan;
import dev.unimute.inject.widen.WideningRule;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Access Transformer（{@code META-INF/accesstransformer.cfg}）：把模组声明的可见性放宽**真的应用到宿主侧原版类**。
 *
 * <h2>为什么这是机制级的债</h2>
 *
 * <p>Forge 生态里模组**假设** AT 已经生效：它声明 {@code public net.minecraft.client.gui.Font m_92863_}，
 * 然后直接 {@code getfield}。我们不应用 AT，运行期就是
 * {@code IllegalAccessError: tried to access private field net.minecraft.class_7706.field_40200}——
 * **报错指向模组，真相是我们少做了一步**。所以「解析不到」必须留痕（{@link #UNRESOLVED}）。
 *
 * <h2>命名是混的</h2>
 *
 * <p>真机原文（create 的 {@code accesstransformer.cfg}）：
 * <pre>
 * public net.minecraft.client.gui.Font m_92863_(Lnet/minecraft/resources/ResourceLocation;)… # getFontSet
 * public net.minecraft.client.gui.screens.TitleScreen f_96729_ # panorama
 * </pre>
 * 类名是**官方拼写**、成员名是 **SRG**。所以解析时翻两次：官方类名 → intermediary（投影表正向），
 * SRG 成员名 → intermediary（srg 表；SRG 名全工程唯一，这是名字级查找成立的依据）。
 * **翻译在装配期做完**，运行期 {@link #apply} 只做一次名字比对——热路径上不再查表。
 *
 * <h2>来源有两处，缺一处就会漏规则</h2>
 *
 * <p>① 制品自己的 {@code META-INF/accesstransformer.cfg}（含 JiJ 嵌套 jar 各自一份）。
 * ② **我们随加载器发布的 Forge widening 集**（{@code dev/unimute/host/at/}，见 {@link #BUNDLED_INDEX}）。
 *
 * <p>模组不仅假设自己的 AT 生效，还假设 Forge 那 468 条 widening 已经生效：真机上
 * {@code com.tterrag.registrate.AbstractRegistrate} 直接 {@code getfield} {@code CreativeModeTabs} 的私有字段，
 * 而那条在 **Forge 的 AT** 里，不在 create 自己的 39 条里。只读制品 AT 会继续报同一个错、症状一模一样。
 *
 * <p>为什么 ② 是我们的数据资产而不是运行期读上游 jar：那批 widening 定义的是我们对外声称实现的 API 面
 * （我们答 {@code forge 47.4.28}），必须跟着我们自己的版本走；而玩家机器上不一定有
 * {@code forge-*-universal.jar}（我们不是 Forge 环境）。所以生成时读一次、把来源与 jar sha 写进文件头，
 * 运行期只从 classpath 读自己那份。
 *
 * <h2>作用面</h2>
 *
 * <p>只作用于**宿主侧原版类**。模组自己的类不经过这里：AT 放宽的是原版的可见性。
 */
final class AccessTransformers {

    /** AT 目标解析不到：写明哪件制品、哪一行原文、断在哪一跳。 */
    static final String UNRESOLVED = dev.unimute.failure.CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code();

    /**
     * 随加载器发布的那份 widening 集没读到（资源不在 classpath 上、或它点名的文件不在）。
     *
     * <p>这一条必须响亮：症状是「AT 机制全对、规则也应用了，但只有模组自己那几十条」，
     * 在日志里与「我们没实现 AT」长得一样。真机实测过一次：入口 jar 只打 {@code build/classes}、
     * 没打 {@code build/resources}，于是 457 条 Forge widening 一条都没进来。
     */
    static final String SOURCE_MISSING =
            dev.unimute.failure.CapabilityGapCodes.Code.ACCESS_TRANSFORMER_SOURCE_MISSING.code();

    // 输入布局只有一处：dev.unimute.inject.at.AccessTransformerLayout（与注入引擎共用）。
    private static final String CONFIG = dev.unimute.inject.at.AccessTransformerLayout.CONFIG;
    private static final String BUNDLED_INDEX = dev.unimute.inject.at.AccessTransformerLayout.BUNDLED_INDEX;
    private static final String BUNDLED_DIR = dev.unimute.inject.at.AccessTransformerLayout.BUNDLED_DIR;
    private static final String NESTED_PREFIX = dev.unimute.inject.at.AccessTransformerLayout.NESTED_PREFIX;
    private static final String JAR_SUFFIX = dev.unimute.inject.at.AccessTransformerLayout.JAR_SUFFIX;

    /**
     * 已翻译到 intermediary 的一条规则：成员名也是 intermediary（整类规则时 {@code member} 为空）。
     *
     * <p><b>包内可见</b>是为了让用例能直接喂规则表：这张表在装配期由 {@link #parse} 产出，而要钉住
     * 「收窄型规则命中同名重载」那一行，必须能让 {@link #apply} 拿到同样形状的规则
     * （成员名已是 intermediary、描述符为 intermediary 拼写）。
     *
     * <p>{@code descriptor} 为空只有一个合法来源：AT 原文那一行本来就没写（字段规则、上游老写法），
     * 或者描述符里的类型投影不到（见 {@link #projectDescriptor}）。**它不是「我们没做精确化」的同义词**——
     * 原文写了描述符就必须在这里看得到，否则同名重载会被一起改（P16 的 {@code ItemOverrides <init>}）。
     *
     * @param access 归一后的可见性：{@code public}/{@code protected}/{@code private}/{@code default}
     * @param finalMode {@code -} 去 final、{@code +} 加 final、空串表示不动 final
     */
    record Rule(String member, String descriptor, boolean method, String access, String finalMode, String raw) {}

    /**
     * 「这一条 AT 行要不要留下」——**按需层唯一的过滤点**。
     *
     * <p>为什么过滤要在翻译之前：过滤器判的是模组字节码里的引用（官方类名 + SRG 成员名），
     * 而翻译之后手上只剩 intermediary 名，那时再判就得反向查表——多一次投影，多一处可能与主路径不一致。
     *
     * @param officialClass 官方类名（点分，与模组字节码里的类名同形）
     * @param access        档位原文（{@code public-f} 这类，含 final 方向）
     * @param member        SRG 成员名；类级行为空串
     */
    interface RuleFilter {
        boolean keep(String officialClass, String access, String member);

        /** 默认过滤器：全都留（恒开的那条老路用这个，行为不变）。 */
        RuleFilter ALL = (officialClass, access, member) -> true;
    }

    /** intermediary 类名 → 该类上的规则（文件顺序）。 */
    private final Map<String, List<Rule>> byClass;

    /** 被改写的 {@code InnerClasses} 条目数：自证用（改的是「引用方那张表」，不是目标类自己的 access）。 */
    private final java.util.concurrent.atomic.AtomicInteger innerEntries =
            new java.util.concurrent.atomic.AtomicInteger();

    /** 通用放宽引擎：类级/成员级、可见性、final、InnerClasses 的判据都在这里，本类只负责装配与记录。 */
    private final WideningPlan plan;

    /** 规则序号 → 原文规则（记录回送时按序号回查，不靠扫描规则表）。 */
    private final Map<Integer, Rule> ruleById = new LinkedHashMap<>();

    /** 被跳过的类级规则数 / 成员级规则数：只用于自证，不参与判定。 */
    private final int skippedClass;

    private final int skippedMember;

    private final List<String> sources;

    /** 随加载器发布的那份资产读到了几个文件、几条规则；模组那侧同理。分开报才看得出「少了哪一类」。 */
    private final int bundledFiles;

    private final int bundledRules;

    private final int modFiles;

    private final int modRules;

    private AccessTransformers(Map<String, List<Rule>> byClass, List<String> sources, int bundledFiles,
            int bundledRules, int modFiles, int modRules, int skippedClass, int skippedMember) {
        this.byClass = byClass;
        this.sources = List.copyOf(sources);
        this.bundledFiles = bundledFiles;
        this.bundledRules = bundledRules;
        this.modFiles = modFiles;
        this.modRules = modRules;
        this.skippedClass = skippedClass;
        this.skippedMember = skippedMember;
        Map<String, List<WideningRule>> widened = new LinkedHashMap<>();
        int id = 0;
        for (Map.Entry<String, List<Rule>> entry : byClass.entrySet()) {
            List<WideningRule> rules = new ArrayList<>();
            for (Rule rule : entry.getValue()) {
                ruleById.put(id, rule);
                rules.add(widenRule(rule, id++));
            }
            widened.put(entry.getKey(), rules);
        }
        // 编译视图保持历史上的「收窄也照写」：那批 widening 里确实有把成员改成 private 的条目，
        // 而它们的证据行（narrowing-imprecise）就是为这件事存在的。
        this.plan = WideningPlan.ofKeyed(widened, true);
    }

    /** 一条已翻译到 intermediary 的 AT 规则 → 通用放宽规则。 */
    private static WideningRule widenRule(Rule rule, int id) {
        return new WideningRule(
                WideningRule.Frontend.ACCESS_TRANSFORMER,
                id,
                rule.member().isEmpty()
                        ? WideningRule.Target.CLASS
                        : rule.method() ? WideningRule.Target.METHOD : WideningRule.Target.FIELD,
                rule.member().isEmpty() ? Set.of() : Set.of(rule.member()),
                rule.descriptor(),
                switch (rule.access()) {
                    case "public" -> WideningRule.Visibility.PUBLIC;
                    case "protected" -> WideningRule.Visibility.PROTECTED;
                    case "private" -> WideningRule.Visibility.PRIVATE;
                    default -> WideningRule.Visibility.DEFAULT;
                },
                switch (rule.finalMode()) {
                    case "-" -> WideningRule.Final.REMOVE;
                    case "+" -> WideningRule.Final.ADD;
                    default -> WideningRule.Final.KEEP;
                },
                "<compile-view>",
                rule.raw(),
                false);
    }

    /**
     * 规则表已经在 intermediary 名上时的入口：{@link #apply} 拿到的是同一张表的同一形状。
     *
     * <p>存在的理由是那条证据线**必须能被钉住**：收窄形态（{@code private}/{@code protected}/{@code default}）
     * 按名字匹配到同名重载时，我们把它们一起改了可见性——这是一条只有加载期才看得见的事实，
     * 而 {@link #parse} 那条路要先有映射表才能产出规则（测试里没有那张表），于是这一行在用例里永远验不到。
     * 同一个 {@link #apply}、同一种 {@link Rule}，只是规则从别处来。
     */
    static AccessTransformers ofIntermediaryRules(Map<String, List<Rule>> byClass) {
        return new AccessTransformers(byClass, List.of("<in-memory>"), 0, 0, 0,
                byClass.values().stream().mapToInt(List::size).sum(), 0, 0);
    }

    /**
     * 收窄型规则命中同名重载的次数：一次运行里「我们把不该动的成员也改了可见性」的处数。
     *
     * <p>为什么要计数而不是只打日志：这一档不崩、不少类、{@code widened} 照样涨，唯一症状是某个重载
     * 突然对模组不可见（{@code IllegalAccessError} 指向模组）。装配行里没有这个数时，只能靠人翻日志。
     */
    private final java.util.concurrent.atomic.AtomicInteger narrowingImprecise =
            new java.util.concurrent.atomic.AtomicInteger();

    int narrowingImpreciseCount() {
        return narrowingImprecise.get();
    }

    /**
     * 被跳过的规则数（类定位不到 / 成员翻译不到），生成时随自证行一起印出来。
     *
     * <p>为什么必须有这两个数：AT「一条规则都没落地」的唯一症状是产出的 jar 里那几个类型仍然窄，
     * 而那种 jar 在 javac 眼里完全正常——上一轮就是这样隔了整整一轮才被发现。把跳过数印出来，
     * 「rules=456 widened=0 at-skips=456」当场就能看出是整批跳，而不是零散缺口。
     */
    int skippedClassRules() {
        return skippedClass;
    }

    /** 成员翻译不到的规则数（见 {@link #skippedClassRules()}）。 */
    int skippedMemberRules() {
        return skippedMember;
    }

    /**
     * 收集这些制品（含 JiJ 嵌套 jar）里的 AT 声明，加上我们随加载器发布的那份 widening 集，
     * 一起翻译到 intermediary。
     *
     * @param jars 制品路径
     * @return 声明表；一件都没有时是一张空表（{@link #summary()} 会把「0 条」与「读过几处」一起报出来）
     */
    static AccessTransformers parse(List<Path> jars) {
        return parse(jars, null);
    }

    /**
     * 只读一份**内存里**的 AT 内容，并逐条过一遍过滤器——按需层（{@code UpstreamWidening}）走这一条。
     *
     * <p>与 {@link #parse} 的区别有两处，都是有意的：①不读制品里的 AT（按需层只负责「上游多出来的那几条」，
     * 模组自己的 AT 由主路径处理）；②过滤器在翻译之前生效，所以「没被需要的一条」连投影都不会做。
     */
    static AccessTransformers parseBundled(byte[] content, String source, RuleFilter filter) {
        Map<String, List<Rule>> byClass = new LinkedHashMap<>();
        List<String> sources = new ArrayList<>();
        int[] rules = {0};
        int[] skipped = {0, 0};
        parseLines(content, source, byClass, sources, rules, skipped, filter);
        return new AccessTransformers(byClass, sources, sources.size(), rules[0], 0, 0, skipped[0], skipped[1]);
    }

    /**
     * 与 {@link #parse(List)} 同一件事，但 widening 集可以从**文件**读（构建期的加宽视图就是这样用的）。
     *
     * <p>为什么需要这条：构建期 `atgen` 那个 source set 只编代码、不带 {@code src/main/resources}，
     * classpath 上就没有 AT 资产，于是整批规则一条都不命中——产出的 jar 与源 jar 逐字节相同，
     * 而它看起来完全正常（条目数、类数都对，只有 {@code widened=0}）。构建期显式给文件路径，
     * 「从哪儿读」就不依赖 classpath 的打包形状。
     *
     * @param bundledAt 显式 AT 文件；{@code null} 时从 classpath 资源读（运行期路径）
     */
    static AccessTransformers parse(List<Path> jars, Path bundledAt) {
        Map<String, List<Rule>> byClass = new LinkedHashMap<>();
        List<String> sources = new ArrayList<>();
        int[] modRules = {0};
        int[] skipped = {0, 0};
        for (Path jar : jars) {
            readConfig(jar, byClass, sources, modRules, skipped);
        }
        int modFiles = sources.size();
        int[] bundledRules = {0};
        if (bundledAt != null) {
            readBundledFile(bundledAt, byClass, sources, bundledRules, skipped);
        } else {
            readBundled(byClass, sources, bundledRules, modRules[0], skipped);
        }
        return new AccessTransformers(byClass, sources, sources.size() - modFiles, bundledRules[0], modFiles,
                modRules[0], skipped[0], skipped[1]);
    }

    /**
     * 读我们自己的那份 widening 集（classpath 资源，不碰玩家磁盘上的上游 jar）。
     *
     * <p>缺清单是**能力缺口**而不是正常形态：那批 widening 是 API 面的一部分，缺了它模组会在运行期
     * {@code IllegalAccessError}，而报错指向模组。所以这里记 {@link #SOURCE_MISSING} 而不是静默返回。
     *
     * <p>清单（{@code index.txt}）同时是**读取入口**与**校验清单**：它是唯一知道「这一版带哪几份 cfg」的地方，
     * 所以不枚举目录（jar 里的目录枚举在两只加载器之间不通），也不把文件名写死在代码里（写死就成第二份真值）。
     */
    private static void readBundled(Map<String, List<Rule>> byClass, List<String> sources, int[] bundledRules,
            int modRules, int[] skipped) {
        ClassLoader loader = AccessTransformers.class.getClassLoader();
        byte[] index;
        try (InputStream input = loader.getResourceAsStream(BUNDLED_INDEX)) {
            if (input == null) {
                HostBridge.recordGap(SOURCE_MISSING, "at-asset-" + BUNDLED_INDEX, "随加载器发布的 Forge AT 数据资产没读到（" + BUNDLED_INDEX
                        + "，加载器 " + loader + "）：本次 AT 只剩模组自己声明的 " + modRules
                        + " 条，Forge 面 widening（457 条）不会生效——那批模组会 IllegalAccessError，而报错指向模组",
                        HostBridge.ATTRIBUTION_OURS);
                return;
            }
            index = input.readAllBytes();
        } catch (IOException unreadable) {
            throw new IllegalStateException("AT 清单读不出来（classpath 资源）：" + BUNDLED_INDEX + " → " + unreadable,
                    unreadable);
        }
        dev.unimute.inject.at.AccessTransformerEngine.BundledSelection selection =
                dev.unimute.inject.at.AccessTransformerEngine.selectBundledFiles(
                        new String(index, StandardCharsets.UTF_8),
                        dev.unimute.inject.at.AccessTransformerEngine.versionKey());
        for (String problem : selection.problems()) {
            HostBridge.recordGap(SOURCE_MISSING, "at-asset-" + BUNDLED_INDEX, problem, HostBridge.ATTRIBUTION_OURS);
        }
        // 运行期剔除「归按需层拥有」的行：同一份资产在编译视图里要原样生效（垫片靠它编过），
        // 但运行期改不改原版字节只能由「本次有没有模组需要」决定。
        RuleFilter runtime = (officialClass, access, member)
                -> !dev.unimute.host.patch.UpstreamPatchTable.runtimeReserved(officialClass, member);
        for (String name : selection.files()) {
            String resource = BUNDLED_DIR + name;
            byte[] content;
            try (InputStream input = loader.getResourceAsStream(resource)) {
                if (input == null) {
                    HostBridge.recordGap(SOURCE_MISSING, resource, "AT 清单点名的文件不在 classpath 上：" + resource
                            + "（清单在，文件缺——入口 jar 只打了 classes、漏了 resources 就是这个形状）",
                            HostBridge.ATTRIBUTION_OURS);
                    continue;
                }
                content = input.readAllBytes();
            } catch (IOException unreadable) {
                throw new IllegalStateException("AT 文件读不出来（classpath 资源）：" + resource + " → " + unreadable,
                        unreadable);
            }
            parseLines(content, "classpath!" + resource, byClass, sources, bundledRules, skipped, runtime);
        }
    }

    /**
     * 从文件读 widening 集：构建期用这条（{@code atgen} 的 classpath 上没有 resources）。
     *
     * <p>读不到就抛，不记缺口——构建期没有「带着缺口继续」这回事：少读一份 AT，产出的加宽视图就是窄的，
     * 而窄的视图在 javac 眼里完全正常。
     */
    private static void readBundledFile(Path bundledAt, Map<String, List<Rule>> byClass, List<String> sources,
            int[] bundledRules, int[] skipped) {
        if (!Files.isRegularFile(bundledAt)) {
            throw new IllegalStateException("AT 资产不存在：" + bundledAt
                    + "（构建期的加宽视图必须显式指向那份 cfg，不做「找不到就当作没有」）");
        }
        byte[] content;
        try {
            content = Files.readAllBytes(bundledAt);
        } catch (IOException unreadable) {
            throw new IllegalStateException("AT 资产读不出来：" + bundledAt + " → " + unreadable, unreadable);
        }
        parseLines(content, bundledAt.toString(), byClass, sources, bundledRules, skipped);
    }

    private static void readConfig(Path jar, Map<String, List<Rule>> byClass, List<String> sources, int[] modRules,
            int[] skipped) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            if (zip.getEntry(CONFIG) != null) {
                parseLines(readAll(zip, CONFIG), jar.getFileName() + "!" + CONFIG, byClass, sources, modRules, skipped);
            }
            for (String name : zipNames(zip)) {
                if (name.startsWith(NESTED_PREFIX) && name.endsWith(JAR_SUFFIX)) {
                    readNested(jar, zip, name, byClass, sources, modRules, skipped);
                }
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("制品读不出来（AT 解析）：" + jar + " → " + unreadable, unreadable);
        }
    }

    /** JiJ 嵌套 jar 里自己的 AT：嵌套要按 ZipFile 打开，先落临时文件（ZipInputStream 不支持整包枚举）。 */
    private static void readNested(Path jar, ZipFile zip, String entry, Map<String, List<Rule>> byClass,
            List<String> sources, int[] modRules, int[] skipped) {
        Path temp;
        try {
            temp = Files.createTempFile("unimute-at-", ".jar");
            temp.toFile().deleteOnExit();
            Files.write(temp, readAll(zip, entry));
        } catch (IOException failed) {
            throw new IllegalStateException("嵌套制品落盘失败（AT）：" + jar + "!" + entry, failed);
        }
        try (ZipFile inner = new ZipFile(temp.toFile())) {
            if (inner.getEntry(CONFIG) != null) {
                parseLines(readAll(inner, CONFIG), jar.getFileName() + "!" + entry + "!" + CONFIG, byClass, sources,
                        modRules, skipped);
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("嵌套制品解析失败（AT）：" + jar + "!" + entry, unreadable);
        }
    }

    private static List<String> zipNames(ZipFile zip) {
        List<String> names = new ArrayList<>();
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            names.add(entries.nextElement().getName());
        }
        return names;
    }

    private static byte[] readAll(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        try (InputStream input = zip.getInputStream(entry)) {
            return input.readAllBytes();
        }
    }

    private static void parseLines(byte[] content, String source, Map<String, List<Rule>> byClass,
            List<String> sources, int[] rules, int[] skipped) {
        parseLines(content, source, byClass, sources, rules, skipped, RuleFilter.ALL);
    }

    private static void parseLines(byte[] content, String source, Map<String, List<Rule>> byClass,
            List<String> sources, int[] rules, int[] skipped, RuleFilter filter) {
        sources.add(source);
        Optional<ModByteProjection.SrgBridge> bridge = ModByteProjection.srgBridge();
        for (String line : new String(content, StandardCharsets.UTF_8).split("\n")) {
            String stripped = strip(line);
            if (stripped.isEmpty()) {
                continue;
            }
            String[] parts = stripped.split("\\s+");
            if (parts.length < 2) {
                HostBridge.recordGap(UNRESOLVED, source, "AT 行语法不认识（来自 " + source + "）：" + stripped,
                        HostBridge.ATTRIBUTION_OURS);
                continue;
            }
            String access = parts[0];
            String memberText = parts.length >= 3 ? parts[2] : "";
            if (!filter.keep(parts[1], access, memberText)) {
                continue;
            }
            String officialClass = parts[1].replace('.', '/');
            Optional<String> intermediaryClass = bridge.flatMap(index -> index.intermediaryClassOf(officialClass));
            if (intermediaryClass.isEmpty()) {
                skipped[0]++;
                HostBridge.recordGap(UNRESOLVED, officialClass, "AT 目标类定位不到：" + stripped + "（来自 " + source
                        + "，官方类名 " + officialClass + "；" + (bridge.isEmpty()
                                ? "本次启动没有映射表" : "投影表里没有这一行") + "）",
                        HostBridge.ATTRIBUTION_OURS);
                continue;
            }
            String target = intermediaryClass.get();
            Optional<Rule> ruled = ruleOf(parts.length >= 3 ? parts[2] : "", access, stripped, bridge.get(), skipped);
            ruled.ifPresent(rule -> {
                byClass.computeIfAbsent(target, unused -> new ArrayList<>()).add(rule);
                rules[0]++;
            });
        }
    }

    /** {@code #} 之后是注释（真机那份文件每行都带一句原文注释）。 */
    private static String strip(String line) {
        int hash = line.indexOf('#');
        String head = hash < 0 ? line : line.substring(0, hash);
        return head.trim();
    }

    /**
     * 成员名与描述符一起翻译成 intermediary；名字翻不出来记一条缺口并返回 null（这条规则不应用，但必须留痕）。
     *
     * <p><b>名字与描述符都要</b>。名字那一跳的理由是 AT 文件写的是 SRG 名、字节里是 intermediary 名；
     * 描述符那一跳的理由是它**本来就是用来分辨同名成员的**：{@code ItemOverrides} 有两个构造器，
     * 上游那条 {@code protected … ItemOverrides <init>()V} 只要无参那个，而 {@code <init>} 这个名字
     * 在字节里出现两次——只按名字匹配就会把另一个构造器一起收窄。真机日志里那条
     * {@code access-transformers narrowing-imprecise} 就是这件事的直接后果。
     *
     * <p><b>描述符投影不到时退回按名字匹配</b>（并且只在我们自己的资产里才可能发生）：投影不完整时
     * 把规则丢掉，会让一条本来能落地的放宽失效，那比「按名字命中多个」更贵。退回之后是不是精确，
     * 由 {@link WideningPlan} 当场数出来——没写描述符的规则命中两个以上同名成员时，
     * {@link #apply} 会把这件事记成一条歧义缺口，而不是替人挑一个。
     *
     * <p>原文（含描述符）仍写进 {@link Rule#raw()}，出问题时要贴的就是它。
     */
    private static java.util.Optional<Rule> ruleOf(String member, String access, String raw,
            ModByteProjection.SrgBridge bridge, int[] skipped) {
        java.util.Optional<Rule> modifier = withModifier(access, raw);
        if (modifier.isEmpty()) {
            return java.util.Optional.empty();
        }
        Rule head = modifier.get();
        if (member.isEmpty()) {
            return java.util.Optional.of(head);
        }
        int paren = member.indexOf('(');
        String name = paren < 0 ? member : member.substring(0, paren);
        // 字段段没有描述符（AT 语法里字段就是裸名字，解析器也只把带 '(' 的成员段当方法），
        // 所以这里为空串是**形态**，不是我们丢了信息。
        String descriptor = paren < 0 ? "" : projectDescriptor(member.substring(paren), name, bridge);
        if (name.equals("<init>")) {
            // 构造器在字节码里就叫 <init>，映射表不重命名它。真机 Forge 的 468 条里有 136 条是这个形态，
            // 若拿它去查 SRG 表会全部落空、产出 136 条假缺口——那比不应用更贵（记录表从此不可读）。
            return java.util.Optional.of(new Rule(name, descriptor, true, head.access(), head.finalMode(), raw));
        }
        boolean method = paren >= 0 || name.startsWith("m_");
        String translated = method ? bridge.methodName(name) : bridge.fieldName(name);
        if (translated.isEmpty()) {
            skipped[1]++;
            HostBridge.recordGap(UNRESOLVED, name, "AT 成员定位不到：" + raw + "（" + (method ? "方法" : "字段")
                    + " " + name + "）", HostBridge.ATTRIBUTION_OURS);
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new Rule(translated, descriptor, method, head.access(), head.finalMode(), raw));
    }

    /**
     * 描述符里的官方类名 → intermediary（{@code (Lnet/minecraft/…;)V} 里的 {@code L…;} 逐段投影）。
     *
     * <p><b>表里没有的类型沿用原名，不丢整条描述符。</b>映射表只收「需要重命名」的原版类，
     * {@code java/lang/String}、{@code java/util/List}、DFU 的 {@code Codec} 这些本来就走同一个名字；
     * 一见它们就整条放弃，会把本来完全能精确比对的规则降级成按名字匹配（实测：{@code forge-47.4.28.cfg}
     * 的 251 条方法规则里 42 条带 JDK 或库类型，一降级就全变成同名重载一起改）。
     * 这与 {@code preflight/host/AccessTransformerResolver#projectDescriptor} 同一口径——两处对同一份 cfg
     * 必须给出同一种精度，否则编译面与运行期的放宽面会各走各的。
     *
     * <p><b>但原版类型（{@code net/minecraft/}）投影不到就是真缺口</b>：那是我们自己的表缺行，
     * 记一条缺口（描述符仍按原名带上，本轮能不能命中由 {@link #apply} 的漂移判据说清）。
     * 真投影不到时描述符匹配不上，会走「按名字 + 记缺口」那条路——两种结局都留痕，没有静默。
     */
    private static String projectDescriptor(String descriptor, String member,
            ModByteProjection.SrgBridge bridge) {
        if (descriptor.isEmpty()) {
            return "";
        }
        StringBuilder projected = new StringBuilder(descriptor.length());
        int index = 0;
        while (index < descriptor.length()) {
            char head = descriptor.charAt(index);
            if (head != 'L') {
                projected.append(head);
                index++;
                continue;
            }
            int semi = descriptor.indexOf(';', index + 1);
            if (semi < 0) {
                HostBridge.recordGap(UNRESOLVED, member, "AT 描述符没有收尾分号：" + descriptor
                        + "（成员 " + member + "）", HostBridge.ATTRIBUTION_OURS);
                return descriptor;
            }
            String type = descriptor.substring(index + 1, semi);
            java.util.Optional<String> intermediary = bridge.intermediaryClassOf(type);
            if (intermediary.isEmpty() && type.startsWith("net/minecraft/")) {
                HostBridge.recordGap(UNRESOLVED, member, "AT 描述符里的原版类型投影不到（沿用原名）：" + type
                        + "（成员 " + member + "）", HostBridge.ATTRIBUTION_OURS);
            }
            projected.append('L').append(intermediary.orElse(type)).append(';');
            index = semi + 1;
        }
        return projected.toString();
    }

    /**
     * 拆上游的修饰符写法：基准四种（{@code public}/{@code protected}/{@code private}/{@code default}），
     * 可带后缀 {@code -f}（去 final）或 {@code +f}（加 final）。
     *
     * <p>真机证据（我们随加载器发布的那份 468 条里有 17 条）：{@code public-f …f_92059_ # keyMappings}、
     * {@code private-f …f_112441_}、{@code public+f}。**后缀必须在归一之前剥掉**：把 {@code public-f}
     * 当未知修饰符处理会让那条规则落到「改成包私有」——放宽退化成收窄，症状是原本能访问的变成不能。
     * 认不出来就记缺口，不许拿一个兜底值糊过去。
     */
    private static java.util.Optional<Rule> withModifier(String token, String raw) {
        String level = token;
        String finalMode = "";
        if (level.endsWith("-f")) {
            level = level.substring(0, level.length() - 2);
            finalMode = "-";
        } else if (level.endsWith("+f")) {
            level = level.substring(0, level.length() - 2);
            finalMode = "+";
        }
        if (!level.equals("public") && !level.equals("protected") && !level.equals("private")
                && !level.equals("default")) {
            HostBridge.recordGap(UNRESOLVED, token, "AT 修饰符不认识：" + raw + "（修饰符 " + token + "）",
                    HostBridge.ATTRIBUTION_OURS);
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(new Rule("", "", false, level, finalMode, raw));
    }

    /** 一句话说明读过多少处、多少条、多少类（0 也要带自证：`files=` 就是「真的读了」）。 */
    /**
     * 随加载器发布的 AT 数据资产的内容指纹（index.txt + 它点名的每一份 cfg，按清单顺序拼接后 sha256）。
     *
     * <p>用途只有一个：编译视图的 provenance 要能回答「这份加宽按哪一版规则生成的」。
     * 拿文件名当判据不行——同一份文件名在两次生成之间可能内容不同，而那正是「编译面与运行期读的不是同一批规则」
     * 的成因。
     */
    static String bundledFingerprint() {
        return bundledFingerprint(null);
    }

    /**
     * widening 集的内容指纹：显式文件就按文件算，{@code null} 则按 classpath 资源算。
     *
     * <p>为什么必须是同一个入口：provenance 里写的指纹与校验时算的指纹若各走一条路，
     * 就会出现「同一份 AT、两个指纹」，那种不一致比没有指纹更糟——它看起来像个证据。
     */
    static String bundledFingerprint(Path bundledAt) {
        if (bundledAt != null) {
            try {
                return sha256(Files.readAllBytes(bundledAt));
            } catch (IOException unreadable) {
                throw new IllegalStateException("AT 资产读不出来：" + bundledAt + " → " + unreadable, unreadable);
            }
        }
        return classpathFingerprint();
    }

    /** 字节的 SHA-256（十六进制小写）：指纹只从一个地方算，provenance 与校验共用它。 */
    private static String sha256(byte[] content) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：AT 指纹无法生成", absent);
        }
        StringBuilder text = new StringBuilder();
        for (byte value : digest.digest(content)) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16)).append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    private static String classpathFingerprint() {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：AT 指纹无法生成", absent);
        }
        ClassLoader loader = AccessTransformers.class.getClassLoader();
        byte[] index = resource(loader, BUNDLED_INDEX);
        digest.update(index);
        // 指纹只覆盖**本次版本那一组**：清单里有别的版本时，指纹跟着变会让缓存无故失效，
        // 而漏掉本组文件又会让「资产变了但指纹没变」，两种都是读数对不上。
        dev.unimute.inject.at.AccessTransformerEngine.BundledSelection selection =
                dev.unimute.inject.at.AccessTransformerEngine.selectBundledFiles(
                        new String(index, StandardCharsets.UTF_8),
                        dev.unimute.inject.at.AccessTransformerEngine.versionKey());
        for (String name : selection.files()) {
            digest.update(resource(loader, BUNDLED_DIR + name));
        }
        StringBuilder text = new StringBuilder();
        for (byte value : digest.digest()) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16)).append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    /** 一份 classpath 资源的内容；缺失就是能力缺口，不返回空数组冒充「读到了 0 字节」。 */
    private static byte[] resource(ClassLoader loader, String name) {
        try (InputStream input = loader.getResourceAsStream(name)) {
            if (input == null) {
                throw new IllegalStateException("AT 数据资产不在 classpath 上：" + name
                        + "（指纹与加宽编译视图都需要它；缺它就是入口 jar 漏打了 resources）");
            }
            return input.readAllBytes();
        } catch (IOException unreadable) {
            throw new IllegalStateException("AT 数据资产读不出来：" + name + " → " + unreadable, unreadable);
        }
    }

    String summary() {
        // bundled= 与 mod= 分开报：合成一个 rules= 时，下次少了那 457 条也只体现成「数字变小」，
        // 而今天这一发正是「机制全对、随加载器发布的那份没进来」——它在合并计数里最不容易被看见。
        return "access-transformers files=" + sources.size() + " bundled=" + bundledFiles + "(rules=" + bundledRules
                + ") mod=" + modFiles + "(rules=" + modRules + ")"
                + " classes=" + byClass.size()
                + " rules=" + byClass.values().stream().mapToInt(List::size).sum()
                + " sources=" + String.join(",", sources);
    }

    /** 已经在日志里报过「应用」了吗：一行足够，逐类打印会把启动日志刷满。 */
    private volatile boolean appliedReported;

    /**
     * 应用自证：首次真正改写字节时打一行。
     *
     * <p>装配行回答「表里有什么」，这一行回答「表真的命中并改了字节」——两者分开，是因为
     * 「装配了 456 条却没一条命中」在过去会表现成完全正常（日志里只有装配行，看不出应用没发生）。
     */
    void reportApplied(String intermediaryClass) {
        if (appliedReported) {
            return;
        }
        appliedReported = true;
        List<Rule> rules = byClass.getOrDefault(intermediaryClass, List.of());
        HostJournal.out().println("access-transformers applied class=" + intermediaryClass + " rules=" + rules.size()
                + "（首次真正改写字节；此后同类不再逐条打印，总数见装配行）");
    }

    /**
     * 被改写的 {@code InnerClasses} 条目数。
     *
     * <p>为什么要单独报这个数：{@code widened} 只说明「多少个类的 access 变了」，而 javac 判能不能引用
     * 一个嵌套类读的是**引用方那张 {@code InnerClasses} 表**。只改目标类自身时 {@code widened} 照样 264，
     * 编译面却一格没变——今天就是被那个数字骗过去的。0 条也要报 0，不留给读者猜。
     */
    int innerEntriesRewritten() {
        return innerEntries.get();
    }

    /** 索引到 intermediary 名上的规则条数：0 表示一条都没命中（映射表缺失或不匹配）。 */
    int ruleCount() {
        return byClass.values().stream().mapToInt(List::size).sum();
    }

    /**
     * 把这份规则表挂到唯一的补丁流水线上（{@code ViewPatches} 里的放宽那一半）。
     *
     * <p>编译视图此前直接调 {@link #apply}，运行期调另一条链——两条路各走各的，于是「同一批类在两边
     * 落出同一组 access 位」只能靠碰巧。挂上去之后两边读到的是同一份计划、同一次合并。
     */
    void attach() {
        dev.unimute.inject.widen.WideningChain.install(
                WideningRule.Frontend.ACCESS_TRANSFORMER, () -> plan, this::listenerFor);
    }

    /** 一份字节的记录回送口（自证行要带类名，所以按类给）。 */
    WideningListener listenerFor(String internalName) {
        return new ClassWitness(internalName);
    }

    WideningPlan plan() {
        return plan;
    }

    /** 类名（intermediary 内部名）→ 是否有规则；没有就跳过 ASM。 */
    boolean covers(String intermediaryClass) {
        return byClass.containsKey(intermediaryClass);
    }

    /**
     * 这个类的字节要不要过 {@link #apply}：自己有规则，**或者**它的 {@code InnerClasses} 表里点到了
     * 某个被加宽的嵌套类。
     *
     * <p>为什么后者必须算进来：javac 判「能不能引用这个嵌套类」读的是**引用方那张 {@code InnerClasses} 表**，
     * 不是目标类自己的 {@code access}。`class_1761$class_7705` 自己已经是 public 了，而外层 `class_1761`
     * 里那条还写着 {@code protected static final}，于是「源码里引用不到」照样成立——症状与「AT 没接线」
     * 一模一样，而外层类可能根本没有自己的规则（`class_1761` 就是），于是它从来不会被送进 {@code apply}。
     *
     * <p>判据不靠猜：被加宽的嵌套类名（含 {@code $} 的那几条）在类文件的常量池里就是原样的 UTF-8 串，
     * 直接按字节找。265 条规则里带 {@code $} 的只有个位数，每个类上几次 {@code indexOf}，代价可以忽略。
     */
    boolean needsTransform(String intermediaryClass, byte[] bytes) {
        return plan.needsTransform(intermediaryClass, bytes);
    }

    /**
     * 对一份宿主侧原版字节应用 AT。
     *
     * <p>改写本身在 {@link WideningPlan}（与运行期 AT、AW 共用同一份实现），这里只做两件编译视图特有的事：
     * 收窄型规则命中同名重载时的证据行，和「首次真正改写」那一行。
     *
     * @param intermediaryClass 目标类的 intermediary 内部名（规则表按它索引）
     * @param bytes 原版字节
     * @return 放宽了可见性的字节；没有规则命中时原样返回**同一个数组**
     */
    byte[] apply(String intermediaryClass, byte[] bytes) {
        if (!plan.needsTransform(intermediaryClass, bytes)) {
            return bytes;
        }
        // 证据行与 inner-entries 计数都在 ClassWitness 里（它就是挂到流水线上的那份监听者），
        // 所以这里不再另算一遍——两处各算一遍迟早分叉成「报了却没改」。
        WideningPlan.Result result = plan.apply(intermediaryClass, bytes, new ClassWitness(intermediaryClass));
        return result.changed() ? result.bytes() : bytes;
    }

    /** 一份字节的记录回送：自证行、收窄型证据行、InnerClasses 条目数。 */
    private final class ClassWitness implements WideningListener {

        private final String internalName;

        private final Map<Rule, List<String>> matches = new LinkedHashMap<>();

        ClassWitness(String internalName) {
            this.internalName = internalName;
        }

        @Override
        public void matched(WideningRule rule, String member, int before, int after, boolean innerEntry) {
            if (innerEntry) {
                innerEntries.incrementAndGet();
                return;
            }
            reportApplied(internalName);
            if (rule.target() == WideningRule.Target.CLASS) {
                return;
            }
            Rule resolved = ruleById.get(rule.id());
            List<String> hit = matches.computeIfAbsent(resolved, unused -> new ArrayList<>());
            hit.add(member);
            // 收窄型规则命中第二个同名成员时就把这一行打出去（原来是整类改完之后统一打）：
            // 监听者没有「这份字节处理完了」的回调，而这条事实必须在当场可见——
            // 「我们可能改窄了不该动的重载」是读者要立刻知道的事，不是收尾统计。
            if (hit.size() == 2 && !"public".equals(resolved.access())) {
                reportNarrowingImprecise(internalName, Map.of(resolved, List.copyOf(hit)));
            }
        }

        /**
         * 一条没写描述符的规则命中了多个同名成员：**不替人挑一个**，记成缺口。
         *
         * <p>与 {@code narrowing-imprecise} 分工不同：那一行说的是「我们把几个重载一起改窄了」（收窄才有害），
         * 这一条说的是「这条规则本身判不出指的是谁」——放宽型规则也会走到这里（把两个重载一起公开，
         * 访问面比上游写的那一条大）。缺口行让人在启动摘要里就看得到「我们欠这一行一个描述符」，
         * 而不是等某个重载在运行期撞上不该有的可见性。
         */
        @Override
        public void ambiguous(WideningRule rule, List<String> members) {
            // 与 matched 同一个取法：序号来自同一张表，取不到就是这张表自己坏了（那时 NPE 比静默更有用）。
            Rule resolved = ruleById.get(rule.id());
            HostBridge.recordGap(UNRESOLVED, internalName + "#" + resolved.member(),
                    "AT 规则没有描述符，却在这份字节里命中 " + members.size() + " 个同名成员：" + resolved.raw()
                            + "（命中 " + String.join(",", members) + "；按名字一起处理了，没有替人挑一个。"
                            + "把描述符补进 AT 原文即可精确）", HostBridge.ATTRIBUTION_OURS);
            if (!"public".equals(resolved.access())) {
                // 收窄那一档已经有 narrowing-imprecise 一行，这里不再重复；放宽那一档此前完全看不见。
                return;
            }
            HostJournal.out().println("access-transformers ambiguous class=" + internalName
                    + " rule=" + resolved.raw() + " matched=" + members.size()
                    + " members=" + String.join(",", members)
                    + "（这条规则只写了名字：命中的同名成员都被放宽了，访问面可能比上游写的那一条大）");
        }

        /**
         * 规则的描述符与字节对不上、已退回按名字匹配：记一条缺口 + 一行证据。
         *
         * <p>这一档的现实来源是**我们自己的数据抄自哪一版上游**：随加载器发布的
         * {@code upstream-only-47.4.28.cfg} 里就有一批描述符与 1.20.1 的字节不同（见
         * {@code tools/at-descriptors} 的核对报告）。不退回按名字，那批放宽会静默消失；不记账，
         * 我们下一次还会以为是模组的问题。
         */
        @Override
        public void descriptorDrifted(WideningRule rule, List<String> members) {
            Rule resolved = ruleById.get(rule.id());
            String detail = "AT 规则的描述符与字节对不上，已退回按名字匹配：" + resolved.raw() + "（描述符 "
                    + resolved.descriptor() + "，按名字命中 " + String.join(",", members)
                    + "；描述符抄自某一版上游，这一版的成员签名与它不同）";
            HostBridge.recordGap(UNRESOLVED, internalName + "#" + resolved.member(), detail,
                    HostBridge.ATTRIBUTION_OURS);
            HostJournal.out().println("access-transformers descriptor-drift class=" + internalName
                    + " rule=" + resolved.raw() + " descriptor=" + resolved.descriptor()
                    + " matched=" + String.join(",", members) + "（已退回按名字匹配，数据要重出）");
        }
    }

    /**
     * 收窄型规则命中同名重载时的证据行。
     *
     * <p><b>为什么这一行非有不可。</b>{@link Rule#descriptor()} 为空时规则**只按名字**匹配
     * （原文本来就没写，或者描述符投影不到）：同一个类里两个同名重载会被一起改可见性。对 {@code public}
     * （放宽）无所谓——两条本来就都该公开；对 {@code private}/{@code protected}/{@code default}（收窄）就是缺陷：
     * 那条不该动的成员被我们改窄了，模组在运行期撞 {@code IllegalAccessError}，而报错指向的是模组。
     * 此前这件事只写在 javadoc 里，日志、记录表、启动摘要一个字都没有——「不确定时默认拒绝」的分支里，
     * 我们实际上选择了静默。
     *
     * <p><b>谁在什么时候读它。</b>与 {@code access-transformers applied …} 同一处、同一批读者：AT 应用期的
     * 自证行，进启动日志，由执行器 harness 与看日志的人读。不新开通道，也不进制品声明那一栏——
     * 它是我们自己的匹配粒度问题，不是模组的声明。
     *
     * <p>判据只认两件事：这条规则是不是收窄型、它在<b>这一份字节</b>里命中了几个同名成员。命中一个不报
     * （那是精确的）；命中多个才报，并把描述符逐个列出来——读的人据此就能判断哪个不该动。
     */
    private void reportNarrowingImprecise(String intermediaryClass, Map<Rule, List<String>> matches) {
        for (Map.Entry<Rule, List<String>> entry : matches.entrySet()) {
            Rule rule = entry.getKey();
            List<String> members = entry.getValue();
            if (members.size() < 2 || "public".equals(rule.access())) {
                continue;
            }
            narrowingImprecise.incrementAndGet();
            HostJournal.out().println("access-transformers narrowing-imprecise class=" + intermediaryClass
                    + " rule=" + rule.raw() + " access=" + rule.access()
                    + " matched=" + members.size() + " members=" + String.join(",", members)
                    + "（这条规则只按名字匹配（Rule.descriptor 为空），把这几个同名重载一起改成了 "
                    + rule.access() + "；加载器没做描述符精确化，其中可能有不该动的成员。"
                    + "不是模组写错，也不是上游变了）");
        }
    }

}
