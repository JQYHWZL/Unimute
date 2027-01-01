package dev.unimute.convert;

import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.preflight.host.MappingLibrary;
import dev.unimute.preflight.host.MappingTables;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SRG → 官方名（mojmap）的<b>成员级</b>投影，数据源是 Forge 的 {@code srg_to_official_1.20.1.tsrg}（TSRG2）。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>Forge 制品的 refmap 把成员映射到 SRG（{@code m_8119_} / {@code f_1234_}），而宿主索引是 intermediary。
 * 在接入这份投影之前，转换层只能对这一类选择器记一条「不属于任何可解析命名空间」的缺口并跳过——
 * 一件正常 Forge 模组因此掉一整个注入目标的落点，看起来像模组写错，其实是我们的投影缺一块。
 *
 * <h2>一个投影器，一个产出方</h2>
 *
 * <p>SRG 一侧只有这一份实现：{@link RefMap} 在解析成员条目时调用 {@link #projectMember}，
 * 其余地方不许再写第二份（两份必然出现「一处折出官方名、一处保留 SRG」这种只表现为解析率不同的错配）。
 *
 * <h2>两种表，两种产出的命名空间，都要说清</h2>
 *
 * <p><b>TSRG（首选）</b>产出的名字是<b>官方名</b>（mojmap）：intermediary 那一侧的投影属于索引侧
 * （{@code preflight/host}），这里把 SRG 变成它认得的形态就停手，不跨界替它做第二段映射。
 *
 * <p><b>两表合成链（TSRG 不在时的唯一退路）</b>产出的是 <b>intermediary</b>：
 * {@code libs/maps/mojmap-srg-*.tiny} 给「mojmap 类 + SRG 名」这条对照（＝refmap 里写的形态），
 * {@code libs/maps/srg-intermediary-*.tiny} 再把它折到运行时命名空间。这条链不需要索引侧再投一次，
 * 因为它目的地就是索引的命名空间；描述符里的类名按第二张表的类行翻成 intermediary，翻不到的按
 * 「同名即 identity」原样保留。
 *
 * <p>为什么必须有这条退路：评测语料里 1626 条 {@code MIXIN_TARGET_MEMBER_UNRESOLVED} 中有 1528 条是
 * 「SRG→官方名映射表查不到」。{@code srg_to_official_1.20.1.tsrg} 要另外去 MCP 的 {@code mcp_config}
 * 取，评测环境与玩家机器上通常没有；而上面这两张 tiny 是<b>随仓带、按内容寻址</b>的，
 * 一直在 {@code libs/maps/} 里。表在仓库里而产品找不到它，结论只能有一个：位置解析写得比数据更窄。
 *
 * <h2>映射表从哪来，以及「表不在」与「表坏了」的区别</h2>
 *
 * <p>位置按序取第一个存在的：{@code -Dunimute.srgMapping=<路径>}、环境变量 {@code UNIMUTE_SRG_MAPPING}、
 * 仓库 {@code libs/srg_to_official_1.20.1.tsrg}。**用户目录里的 gradle 缓存不再是候选**（见
 * {@code resolveSource} 的理由：那让结论随机器变）。三档都没有 ⇒ 退到两表合成链：
 * 从当前工作目录起向上找 {@code libs/maps/}（随仓数据的布局）；还找不到才是 {@link Optional#empty()}，
 * 调用方保留「我们投影不了、逐条记缺口」的旧行为。
 *
 * <p>向上找是为了「工作目录不是仓库根」的那种运行方式（CI 的评测把每个制品跑在
 * {@code build/judge-reports/runs/batch} 里）：{@code libs/} 是我们自己的目录布局，只在我们的检出里存在，
 * 文件名里带内容 sha，认错一份表的可能性由这个名字本身排掉了。
 *
 * <p><b>表在但读不出来是另一回事</b>：那是我们自己的数据坏了，不许降级成「表不存在」
 * （那会把加载器缺陷算成制品缺陷）。所以这种情况显式抛 {@link UncheckedIOException}，
 * 由调用方在<b>制品缺陷判定之外</b>接住，归 {@code LOADER_DEFECT}。
 */
public final class SrgMapping {

    private static final String TSRG_HEADER = "tsrg2";

    /** 成员键：类（内部名）+ 名字 + 描述符，用空格拼成一条键，避免嵌套 Map 的分配。 */
    private final Map<String, String> methods;

    /** 字段没有描述符，键是类（内部名）+ 名字。 */
    private final Map<String, String> fields;

    /** 没有 TSRG 时用的两表合成链；有 TSRG 时是 {@code null}（一条路只走一种表，不混两种产出的命名空间）。 */
    private final TinyChain tiny;

    private SrgMapping(Map<String, String> methods, Map<String, String> fields) {
        this(methods, fields, null);
    }

    private SrgMapping(Map<String, String> methods, Map<String, String> fields, TinyChain tiny) {
        this.methods = methods;
        this.fields = fields;
        this.tiny = tiny;
    }

    /**
     * 进程内共享的那一份：第一次真正用到时才读盘。
     *
     * <p>为什么共享而不是每个制品读一遍：一份 Forge 制品的 refmap 可能几万条，每个制品重读 9 MB 映射表
     * 会在 45 件语料上放大成分钟级开销；映射表是只读常量数据，且内容随文件而不随制品变化。
     *
     * <p>为什么是可变字段而不是 {@code static final}：表来源是<b>进程内状态</b>（系统属性/环境变量决定），
     * 两向用例必须各自从干净状态起跑——{@link #resetForTest()} 与 {@code MappingTables.resetForTest()}
     * 同一口径。生产路径上它只会被算一次。
     */
    private static volatile Optional<SrgMapping> shared;

    /** 共享实例；四种候选位置都不存在时为空（调用方据此保留「我们投影不了」的如实记录）。 */
    public static Optional<SrgMapping> shared() {
        Optional<SrgMapping> current = shared;
        if (current == null) {
            synchronized (SrgMapping.class) {
                current = shared;
                if (current == null) {
                    current = loadShared();
                    shared = current;
                }
            }
        }
        return current;
    }

    /**
     * 测试复位：表来源是进程内状态，两向用例必须各自从干净状态起跑。
     *
     * <p>不这样做的话，「表不可用」那一态永远测不出来——同一个 JVM 里先跑过的用例已经把实例算好了，
     * 那条分支只能靠读代码相信它存在。
     */
    public static void resetForTest() {
        synchronized (SrgMapping.class) {
            shared = null;
        }
    }

    private static Optional<SrgMapping> loadShared() {
        Optional<SrgMapping> tsrg = resolveSource().map(SrgMapping::parseOrFail);
        if (tsrg.isPresent()) {
            System.out.println("srg-mapping maps-source=tsrg");
            return tsrg;
        }
        Optional<SrgMapping> chain = resolveTinyPair();
        // 「表从哪来」必须是可读的事实：classpath（发行物）还是 filesystem（显式开发开关）。
        System.out.println("srg-mapping maps-source=" + dev.unimute.preflight.host.MappingTables.source());
        if (chain.isEmpty()) {
            // 取不到表**不许静默**：这条缺陷今天的形态就是「没有表也不说」，于是所有 SRG 名一律被判成
            // 「成员不存在」。带证据说清缺的是哪两份、它们该在哪。
            // 复用现成的码：同一个失败只许有一个名字（新码会撞 CLS-029）。
            System.out.println("srg-mapping maps-source=absent "
                    + dev.unimute.failure.CapabilityGapCodes.Code.SRG_PROJECTION_UNAVAILABLE.code()
                    + " —— 发行件里没有 META-INF/unimute/maps/{mojmap-srg-*,srg-intermediary-*}.tiny，"
                    + "SRG 名一律投影不了（见 G-30）");
        }
        return chain;
    }

    /**
     * 两表合成链的表从哪儿来：只经 {@link MappingLibrary}——清单选表、字节 sha256、表头命名空间都由库核。
     *
     * <p>此前这里直接问 {@code MappingTables} 要两张表的原文，再自己解析。现在「哪两张表」由清单回答
     * （命名空间集合唯一命中一版才认），「字节对不对」由库核，本类只负责把两张表<联结>起来。
     *
     * <p>表不在时留一行带码的痕迹再给空；表**在但对不上**（清单与字节不符）不在这里接——那是加载器缺陷，
     * 抛出去在制品判定之外炸响，不降级成「没有表」让全部 SRG 名背假缺口。
     */
    private static Optional<SrgMapping> resolveTinyPair() {
        try {
            MappingLibrary.Resolution spelling = MappingLibrary.findDeclared("mojmap", "srg");
            MappingLibrary.Resolution names = MappingLibrary.findDeclared("srg", "intermediary");
            if (spelling instanceof MappingLibrary.Resolution.Absent absent) {
                System.out.println("srg-mapping maps-source=absent code=" + absent.code()
                        + " detail=" + absent.detail());
                return Optional.empty();
            }
            if (names instanceof MappingLibrary.Resolution.Absent absent) {
                System.out.println("srg-mapping maps-source=absent code=" + absent.code()
                        + " detail=" + absent.detail());
                return Optional.empty();
            }
            MappingLibrary mojmapSrg = ((MappingLibrary.Resolution.Hit) spelling).library();
            MappingLibrary srgIntermediary = ((MappingLibrary.Resolution.Hit) names).library();
            IdentityBridge bridge = resolveIdentityBridge();
            return Optional.of(tinyChain(
                    mojmapSrg.views(),
                    srgIntermediary.views(),
                    mojmapSrg.table().file() + " + " + srgIntermediary.table().file(),
                    bridge));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(new IOException("SRG 两表合成链读不出来：" + unreadable.getMessage()
                    + "；随仓表读失败是加载器的数据问题，归加载器缺陷", unreadable));
        }
    }

    /**
     * 「同名桥」的两张表：{@code mojmap→intermediary} 的类表（翻 owner 与描述符）与
     * {@code yarn-intermediary}（{@code intermediary→named}，给同名成员的中介名）。
     *
     * <p><b>为什么两表合成链还需要第三段</b>：{@code srg-intermediary} 是按「混淆名 + 描述符」与
     * {@code mappings.tiny} 做联结的（见 {@code SrgIntermediaryTableMain}），而 yarn 的 tiny 不给
     * <b>两个命名空间同名</b>的成员写行（1.20.1 的 {@code FormattedCharSink.accept = m_6411_}、
     * {@code MultiBufferSource.getBuffer = m_6299_} 就是这种：intermediary 里它们仍叫 {@code accept}/
     * {@code getBuffer}，tiny 里只有一行 {@code accept accept} 落在接口类上，三个覆写类都没有行）。
     * 联结于是把它们记进 {@code skipped.member.no.intermediary.name}，{@code srg-intermediary} 里
     * 一条行也没有——Jade/oculus 的 {@code MIXIN_TARGET_MEMBER_UNRESOLVED} 就落在这里。
     *
     * <p>桥不猜名字：只有「yarn 表在该 intermediary 类上、同一描述符、named 名等于 mojmap 名的那一条
     * 唯一给出一个 intermediary 名」才算数；任何一步多于一条或零条都返回空，由调用方照旧记缺口。
     * 两张表任一不在就留一行带码痕迹、桥关掉（两表链本身的结论不变）。
     */
    private static IdentityBridge resolveIdentityBridge() throws IOException {
        MappingLibrary.Resolution classes = MappingLibrary.findDeclared("mojmap", "intermediary");
        MappingLibrary.Resolution names = MappingLibrary.findDeclared("intermediary", "named");
        if (classes instanceof MappingLibrary.Resolution.Absent absent) {
            System.out.println("srg-mapping identity-bridge=absent code=" + absent.code()
                    + " detail=" + absent.detail());
            return null;
        }
        if (names instanceof MappingLibrary.Resolution.Absent absent) {
            System.out.println("srg-mapping identity-bridge=absent code=" + absent.code()
                    + " detail=" + absent.detail());
            return null;
        }
        MappingLibrary mojmapIntermediary = ((MappingLibrary.Resolution.Hit) classes).library();
        MappingLibrary yarnIntermediary = ((MappingLibrary.Resolution.Hit) names).library();
        IdentityBridge bridge = identityBridge(mojmapIntermediary.views(), yarnIntermediary.views());
        System.out.println("srg-mapping identity-bridge tables=" + mojmapIntermediary.table().file()
                + " + " + yarnIntermediary.table().file()
                + " rows=" + bridge.yarnRowsByOwnerAndNamedName().values().stream().mapToInt(List::size).sum());
        return bridge;
    }

    /** 桥的数据装配：类表一份，yarn 行按「intermediary 类 + named 名」索引。 */
    private static IdentityBridge identityBridge(
            HostNameMappings.NamespaceViews mojmapIntermediary, HostNameMappings.NamespaceViews yarnIntermediary) {
        HostNameMappings mojmapToIntermediary =
                pairOf(mojmapIntermediary, "mojmap", "intermediary", "同名桥 mojmap→intermediary");
        Map<String, String> intermediaryClassByMojmapClass = mojmapToIntermediary.classTable();
        Map<String, List<YarnRow>> yarnRowsByOwnerAndNamedName = new HashMap<>(1 << 16);
        for (HostNameMappings.MemberEntry row : rowsOf(yarnIntermediary, "intermediary", "named", "同名桥")) {
            // 这一对里 row.name() 是 intermediary 名（源列），row.mappedName() 是 yarn 的 named 名。
            yarnRowsByOwnerAndNamedName
                    .computeIfAbsent(row.owner() + ' ' + row.mappedName(), key -> new ArrayList<>(1))
                    .add(new YarnRow(kindOf(row.descriptor()), row.descriptor(), row.name()));
        }
        return new IdentityBridge(intermediaryClassByMojmapClass, yarnRowsByOwnerAndNamedName);
    }

    /**
     * 读一份 TSRG2 表；表在但读不出来时显式失败（见类注释「表不在」与「表坏了」的区别）。
     *
     * <p>显式配置的那条路上还认 tiny（首行 {@code tiny\t2}）：{@code -Dunimute.srgMapping}
     * 指到随仓的 {@code mojmap-srg-*.tiny} 时按两表合成链读它旁边的 {@code srg-intermediary-*.tiny}——
     * 「用户把表指到这里」和「我们自己在 libs/maps 里找」读到的是同一份数据，不该有两种结论。
     */
    private static SrgMapping parseOrFail(Path path) {
        try {
            if (tinyNamespaces(path).isPresent()) {
                return parseTinyChain(path, siblingSrgIntermediary(path));
            }
            return parse(path);
        } catch (IOException | RuntimeException unreadable) {
            throw new UncheckedIOException(
                    new IOException("SRG 映射表 " + path + " 读不出来（" + unreadable.getMessage()
                            + "）：表在但解析失败是加载器的数据问题，归加载器缺陷；"
                            + "显式失败是唯一诚实的选择——把它当成「表不存在」会让全部 Forge 制品背假缺口", unreadable));
        }
    }

    /** 显式配置指向 {@code mojmap-srg-*.tiny} 时，配套的那张表必须是同目录下唯一的一份 {@code srg-intermediary-*}。 */
    private static Path siblingSrgIntermediary(Path mojmapSrg) throws IOException {
        Path absolute = mojmapSrg.toAbsolutePath();
        if (absolute.getParent() == null) {
            throw new IOException("显式指定的映射表 " + mojmapSrg
                    + " 没有父目录：算不出它旁边那张 srg-intermediary-*.tiny");
        }
        return firstMatching(absolute.getParent(), "srg-intermediary-", ".tiny")
                .orElseThrow(() -> new IOException("显式指定的 " + mojmapSrg
                        + " 是 mojmap→srg 表，但它旁边没有 srg-intermediary-*.tiny：两表合成链需要那一半"));
    }

    /**
     * 映射表的位置：**只有我们自己声明的三档**——{@code -Dunimute.srgMapping}、环境变量
     * {@code UNIMUTE_SRG_MAPPING}、仓内 {@code libs/srg_to_official_1.20.1.tsrg}。
     *
     * <p>这里曾经还有第四档：用户的 {@code ~/.gradle/caches/forge_gradle/…/srg_to_official_1.20.1.tsrg}。
     * 它被删掉了，理由是确定性：同一个制品、同一套用例，在装了 Forge 的开发机上走 TSRG 那条路、
     * 在 CI 上走 tiny 两表链——**结论随机器变**，那不叫数据，那叫环境状态。删掉之后「用哪张表」
     * 只由我们声明的那三档回答；三档都没有就退到 tiny 两表链，再没有就是 `Resolution.Absent` 带码。
     *
     * <p>没有保留成「默认关的开关」：默认关的开关迟早会被下一个想让它跑起来的人打开。
     */
    private static Optional<Path> resolveSource() {
        return explicitSource().or(SrgMapping::repositorySource);
    }

    private static Optional<Path> explicitSource() {
        return Optional.ofNullable(System.getProperty("unimute.srgMapping"))
                .filter(value -> !value.isBlank())
                .or(() -> Optional.ofNullable(System.getenv("UNIMUTE_SRG_MAPPING"))
                        .filter(value -> !value.isBlank()))
                .map(Path::of);
    }

    private static Optional<Path> repositorySource() {
        for (Path root : layoutRoots()) {
            Optional<Path> candidate = existing(root.resolve(Path.of("libs", "srg_to_official_1.20.1.tsrg")));
            if (candidate.isPresent()) {
                return candidate;
            }
        }
        return Optional.empty();
    }

    private static Optional<Path> existing(Path candidate) {
        return Files.isRegularFile(candidate) ? Optional.of(candidate) : Optional.empty();
    }

    /** 向上找布局根的层数上限：唯一处是 {@link dev.unimute.paths.RepositoryRoot#LAYOUT_DEPTH}。 */
    private static final int MAX_LAYOUT_DEPTH = dev.unimute.paths.RepositoryRoot.LAYOUT_DEPTH;

    /**
     * 随仓映射表的位置：工作目录及其上 {@value #MAX_LAYOUT_DEPTH} 层里的 {@code libs/maps/}。
     *
     * <p>两个消费方共用这一套布局：SRG 的两表合成链（本类）与官方名→intermediary 的类级投影
     * （{@link ClassNamespaceProjection}）。各写一份「从哪找随仓数据」迟早会分叉成两种答案。
     *
     * <p>目录布局是随仓数据（{@code libs/maps/mojmap-srg-*.tiny} 与 {@code srg-intermediary-*.tiny}），
     * 而工作目录未必是仓库根；文件名带内容 sha，所以「找错一份」这件事由名字本身排掉。
     * 两张表必须成套：只找到一张等于这条链不成立，照实返回空（不拿半条链猜名字）。
     */
    static List<Path> layoutRoots() {
        // 候选根的次序只在 dev.unimute.paths.RepositoryRoot 里写一份：构建系统转发的仓库根优先
        // （测试 JVM 的工作目录不一定是仓库根），其后是工作目录向上的若干层。
        return dev.unimute.paths.RepositoryRoot.candidates(MAX_LAYOUT_DEPTH);
    }

    /** 目录里第一份「前缀 + 后缀」的普通文件（按路径排序，结果与线程调度无关）。 */
    static Optional<Path> firstMatching(Path directory, String prefix, String suffix) {
        if (!Files.isDirectory(directory)) {
            return Optional.empty();
        }
        try (java.util.stream.Stream<Path> files = Files.list(directory)) {
            return files.filter(file -> {
                        String name = file.getFileName().toString();
                        return name.startsWith(prefix) && name.endsWith(suffix) && Files.isRegularFile(file);
                    })
                    .sorted()
                    .findFirst();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(
                    new IOException("映射表目录 " + directory + " 列不出来（" + unreadable.getMessage()
                            + "）：这是环境问题，不能当成「没有映射表」", unreadable));
        }
    }

    /** tiny v2 的命名空间两列（首行 {@code tiny\t2\t0\t<源>\t<目标>}）；不是 tiny 就是空。 */
    static Optional<List<String>> tinyNamespaces(Path file) throws IOException {
        return Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                .findFirst()
                .map(header -> header.split("\t", -1))
                .filter(parts -> parts.length >= 5 && "tiny".equals(parts[0]))
                .map(parts -> List.of(parts[3], parts[4]));
    }

    /**
     * 读两表合成链：{@code mojmap→srg} 定「这个 SRG 名属于哪个 mojmap 类」，{@code srg→intermediary} 给出运行时名。
     *
     * <p>两张表的成员行都带描述符，但命名空间不同（前者 mojmap、后者 srg），所以成员名先按
     * 「SRG 名唯一」认，描述符取第二张表那一侧再翻成 intermediary——SRG 名按类唯一分配，
     * 同名多条一律不猜（返回空，由调用方记缺口）。
     *
     * @throws IOException 文件读不出来或结构不成立（两张表的命名空间不是它该有的那两列）
     */
    public static SrgMapping parseTinyChain(Path mojmapSrg, Path srgIntermediary) throws IOException {
        return tinyChain(
                HostNameMappings.fromTinyV2AllPairs(mojmapSrg),
                HostNameMappings.fromTinyV2AllPairs(srgIntermediary),
                mojmapSrg + " + " + srgIntermediary);
    }

    /**
     * 两表合成链 + 同名桥（测试与显式路径用）：{@code mojmapIntermediary} 是 {@code mojmap→intermediary}
     * 类表，{@code yarnIntermediary} 是 {@code intermediary→named}（见 {@link #resolveIdentityBridge()}）。
     */
    public static SrgMapping parseTinyChainWithIdentityBridge(
            Path mojmapSrg, Path srgIntermediary, Path mojmapIntermediary, Path yarnIntermediary)
            throws IOException {
        return tinyChain(
                HostNameMappings.fromTinyV2AllPairs(mojmapSrg),
                HostNameMappings.fromTinyV2AllPairs(srgIntermediary),
                mojmapSrg + " + " + srgIntermediary,
                identityBridge(
                        HostNameMappings.fromTinyV2AllPairs(mojmapIntermediary),
                        HostNameMappings.fromTinyV2AllPairs(yarnIntermediary)));
    }

    /**
     * 两张表的**联结**：{@code mojmap→srg} 决定「这个成员有没有 SRG 名」，{@code srg→intermediary}
     * 决定它落到哪个运行期名字。
     *
     * <p>两张都从 {@code fromTinyV2AllPairs} 的视图取成员行，不再逐行切 tab：tiny 只有一份解析实现
     * （{@code preflight/host}），这里那第二份是改造清单上挂过号的。视图把同一张成员表同时喂给 methods
     * 与 fields，于是同一行会出现两次，按 (owner, 名字, 描述符) 去重——描述符形态就是这两类成员的区别。
     */
    private static SrgMapping tinyChain(
            HostNameMappings.NamespaceViews mojmapSrg,
            HostNameMappings.NamespaceViews srgIntermediary,
            String label) throws IOException {
        return tinyChain(mojmapSrg, srgIntermediary, label, null);
    }

    private static SrgMapping tinyChain(
            HostNameMappings.NamespaceViews mojmapSrg,
            HostNameMappings.NamespaceViews srgIntermediary,
            String label,
            IdentityBridge bridge) throws IOException {
        requireNamespaces(mojmapSrg.namespaces(), List.of("mojmap", "srg"), label + " 的 mojmap→srg 那一半");
        requireNamespaces(srgIntermediary.namespaces(), List.of("srg", "intermediary"),
                label + " 的 srg→intermediary 那一半");
        HostNameMappings mojmapPair = pairOf(mojmapSrg, "mojmap", "srg", label);
        Map<String, String> srgClassByMojmapClass = mojmapPair.classTable();
        java.util.Set<String> knownClasses = new java.util.HashSet<>(srgClassByMojmapClass.keySet());
        java.util.Set<String> tableRoots = new java.util.HashSet<>();
        for (String known : knownClasses) {
            tableRoots.add(classRoot(known));
        }
        Map<String, String> intermediaryClassBySrgClass = new HashMap<>(1 << 13);
        pairOf(srgIntermediary, "srg", "intermediary", label).classTable().forEach((srgClass, intermediaryClass) -> {
            if (!srgClass.equals(intermediaryClass)) {
                intermediaryClassBySrgClass.put(srgClass, intermediaryClass);
            }
        });
        Map<String, List<TinyRow>> rowsBySrgMember = new HashMap<>(1 << 16);
        Map<String, List<TinyRow>> rowsBySrgOwnerAndName = new HashMap<>(1 << 16);
        for (HostNameMappings.MemberEntry row : rowsOf(srgIntermediary, "srg", "intermediary", label)) {
            TinyRow tinyRow = new TinyRow(kindOf(row.descriptor()), row.descriptor(), row.mappedName());
            rowsBySrgMember
                    .computeIfAbsent(row.name(), name -> new ArrayList<>(1))
                    .add(tinyRow);
            // owner 这一列是 SRG 类名（第一张表的 mapped 侧），与 srgClassByMojmapClass 的值同空间：
            // 同一个 SRG 名在继承链的每个类上都会出现一次（{@code m_6973_} 在 46 个类上），只按名字查
            // 永远多于一个候选，按 owner 查才能落到目标类自己声明的那一行。
            rowsBySrgOwnerAndName
                    .computeIfAbsent(row.owner() + ' ' + row.name(), name -> new ArrayList<>(1))
                    .add(tinyRow);
        }
        // 同名桥要的第一张表那一侧事实：一个 SRG 名对应哪些 (mojmap 类, mojmap 成员名, mojmap 描述符)。
        // 只有桥开着才建（表缺席时不留这份索引，也不改变两表链的结论）。
        Map<String, List<MojmapRow>> mojmapRowsBySrgMember = null;
        if (bridge != null) {
            mojmapRowsBySrgMember = new HashMap<>(1 << 16);
            for (HostNameMappings.MemberEntry row : rowsOf(mojmapSrg, "mojmap", "srg", label)) {
                mojmapRowsBySrgMember
                        .computeIfAbsent(row.mappedName(), name -> new ArrayList<>(1))
                        .add(new MojmapRow(row.owner(), row.name(), row.descriptor(),
                                kindOf(row.descriptor())));
            }
        }
        return new SrgMapping(Map.of(), Map.of(),
                new TinyChain(intermediaryClassBySrgClass, rowsBySrgMember, rowsBySrgOwnerAndName,
                        srgClassByMojmapClass, knownClasses, tableRoots, bridge, mojmapRowsBySrgMember));
    }

    /** 一对命名空间的成员行，按 (owner, 名字, 描述符) 去重（{@code pair()} 把同一份表喂给两个 map）。 */
    private static List<HostNameMappings.MemberEntry> rowsOf(
            HostNameMappings.NamespaceViews views, String from, String to, String label) {
        Map<String, HostNameMappings.MemberEntry> distinct = new java.util.LinkedHashMap<>();
        for (HostNameMappings.MemberEntry row : pairOf(views, from, to, label).memberEntries()) {
            distinct.putIfAbsent(row.owner() + ' ' + row.name() + ' ' + row.descriptor(), row);
        }
        return List.copyOf(distinct.values());
    }

    /** 类名的最外层包根（前两段路径）：表覆盖的命名空间根由表本身数出来，不硬编码。 */
    private static String classRoot(String internalName) {
        int first = internalName.indexOf('/');
        if (first < 0) {
            return internalName;
        }
        int second = internalName.indexOf('/', first + 1);
        return second < 0 ? internalName : internalName.substring(0, second);
    }

    private static HostNameMappings pairOf(
            HostNameMappings.NamespaceViews views, String from, String to, String label) {
        return views.pair(from, to).orElseThrow(() -> new IllegalStateException(
                "映射表 " + label + " 没有 " + from + "→" + to + " 这一对（表头只有 " + views.namespaces() + "）"));
    }

    /** tiny 的 m/{@code f} 判别就是描述符形态：方法带括号，字段是一个类型描述符。 */
    private static char kindOf(String descriptor) {
        return descriptor.startsWith("(") ? 'm' : 'f';
    }

    private static void requireNamespaces(List<String> actual, List<String> expected, String label)
            throws IOException {
        if (!actual.equals(expected)) {
            throw new IOException("表 " + label + " 的命名空间是 " + actual + "，这条链要的是 " + expected
                    + "：拿两张命名空间不对的表去查，成员名会整批查空而看起来完全正常");
        }
    }

    /**
     * 解析一份 TSRG2 文本。
     *
     * <p>三种行必须分开：顶层 {@code <srg 类> <官方 类>}、成员行（一个制表符）{@code <srg 名> <描述符> <官方名>}
     * 或字段 {@code <srg 名> <官方名>}、参数行（两个制表符，本类不需要）。把成员行当成类行读，
     * 表里会多出一堆不存在的类名，而真实成员一条都查不到——「查得到但永远对不上号」是最难查的一种坏。
     *
     * @throws IOException 文件读不出来
     * @throws IllegalStateException 表结构不成立（成员行出现在任何类行之前）：这是坏表，不是空表
     */
    public static SrgMapping parse(Path file) throws IOException {
        Map<String, String> methods = new HashMap<>(1 << 17);
        Map<String, String> fields = new HashMap<>(1 << 16);
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        String currentClass = null;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index).stripTrailing();
            if (line.isBlank() || line.startsWith(TSRG_HEADER)) {
                continue;
            }
            int depth = leadingTabs(line);
            if (depth == 0) {
                currentClass = line.split(" ")[0];
                continue;
            }
            if (depth == 1) {
                currentClass = requireOwningClass(currentClass, file, index);
                String[] parts = line.substring(1).split(" ");
                if (parts.length >= 3) {
                    methods.put(key(currentClass, parts[0], parts[1]), parts[2]);
                } else if (parts.length == 2) {
                    fields.put(key(currentClass, parts[0], ""), parts[1]);
                }
            }
            // depth >= 2 是参数行（{@code 0 p_1_}）：本类不投影参数名，跳过不是丢数据。
        }
        return new SrgMapping(Map.copyOf(methods), Map.copyOf(fields));
    }

    private static String requireOwningClass(String currentClass, Path file, int index) {
        if (currentClass == null) {
            throw new IllegalStateException("映射表 " + file + " 第 " + (index + 1)
                    + " 行是成员行，但它前面没有任何类行：表结构不成立，按坏表拒绝而不是当成空表");
        }
        return currentClass;
    }

    private static int leadingTabs(String line) {
        int tabs = 0;
        while (tabs < line.length() && line.charAt(tabs) == '\t') {
            tabs++;
        }
        return tabs;
    }

    /**
     * 裸名 SRG 名查表的<b>三态</b>结局：表不可用 / 表里没有这个名字 / 有候选。
     *
     * <p>为什么不是 {@code List}：空列表会把前两态折成一个，「表这一次没取到」于是被下游记成
     * 「成员不存在」——那是把我们的视野缺口算到制品头上。三态各自是值，调用方必须逐一给结局。
     */
    public sealed interface BareLookup {

        /** 查到了：一个或多个候选，**不替调用方挑一个**（挑错会把注入静默挪到另一个成员上）。 */
        record Candidates(java.util.List<String> members) implements BareLookup {

            public Candidates {
                if (members == null || members.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Candidates 不得为空：零候选是 NotInTable，不许把两种结局折成同一个值");
                }
                members = java.util.List.copyOf(members);
            }
        }

        /** 表在、名字不在：这是「查到了空」，可以照实说表里没有它。 */
        record NotInTable(String name) implements BareLookup {}

        /**
         * 这一次根本没有两表合成链（{@code tiny == null}）或发行物里缺这两张表：带登记过的缺口码，
         * 下游按加载器自己的问题记录，<b>不许</b>当成「表里没有这个名字」。
         */
        record TableUnavailable(String code, String detail) implements BareLookup {

            public TableUnavailable {
                if (code == null || code.isBlank() || detail == null || detail.isBlank()) {
                    throw new IllegalArgumentException("TableUnavailable 要带码与证据：没有码的「不可用」不可读");
                }
            }
        }
    }

    /** 「这一次没有表」的显式结局：同一句话只在这里写一份，注入侧与转换侧共用。 */
    public static BareLookup.TableUnavailable tableUnavailable() {
        return new BareLookup.TableUnavailable(
                dev.unimute.failure.CapabilityGapCodes.Code.SRG_PROJECTION_UNAVAILABLE.code(),
                "本进程里没有 SRG→intermediary 两表合成链（MappingTables.source="
                        + dev.unimute.preflight.host.MappingTables.source()
                        + "）：SRG 名投影不了——这不是「表里没有这个名字」");
    }

    /**
     * 裸名 SRG 名的<b>全部</b>投影候选（只读；不碰 {@link #projectMember} 的既有语义）。
     *
     * <p>为什么不复用 {@link #projectMember}：那条路要求 owner 是 <b>mojmap</b> 类名（{@code knownClasses}
     * 的键是 mojmap 类），而注入侧的 targetClass 是 <b>intermediary</b>——直接调会一律 miss，
     * 不是逻辑错，是命名空间对不上。SRG 名本身全局唯一，裸名查询不需要类名。
     */
    public BareLookup projectBareCandidates(String srgName) {
        if (srgName == null || srgName.isBlank()) {
            throw new IllegalArgumentException("projectBareCandidates 要一个 SRG 名：空值不是「表里没有这个名字」");
        }
        if (tiny == null) {
            // 显式带码出去：这条链只由 tiny 两表合成，从 TSRG 建出来的实例答不了裸名。
            return tableUnavailable();
        }
        java.util.List<String> members = tiny.bareCandidates(MemberNamespace.srgBase(srgName));
        return members.isEmpty()
                ? new BareLookup.NotInTable(srgName)
                : new BareLookup.Candidates(members);
    }

    /**
     * 把一个 SRG 成员投影成官方名。
     *
     * <p>三种输入形态都认（它们都真实出现在 refmap 里）：{@code m_8119_}、{@code m_8119_()V}、
     * {@code f_1234_:Lnet/minecraft/world/item/Item;}。方法按键里带描述符精确匹配：
     * 同名不同描述符是两个成员，按名字兜底会把注入挪到另一个方法上。
     *
     * <p>没有目标类（字段条目在 refmap 里不带声明类）时返回空：那不是「查不到」，
     * 是「不知道该去哪个类里查」——调用方拿 {@code @Mixin} 的目标当 owner 再问一次。
     *
     * @param owner  目标类，斜杠或点分都行
     * @param member SRG 成员原文
     * @return 运行时可用的成员（保留描述符后缀）；表里没有就是空——查不到不等于不存在，交给调用方记缺口
     */
    public Optional<String> projectMember(String owner, String member) {
        return Optional.ofNullable(owner)
                .flatMap(declaringClass -> Optional.ofNullable(member)
                        .filter(text -> !text.isEmpty())
                        .flatMap(text -> tiny == null
                                ? lookup(declaringClass.replace('.', '/'), text)
                                : tiny.project(declaringClass.replace('.', '/'), text)));
    }

    private Optional<String> lookup(String className, String member) {
        // `f_92940_F` 是 MCP 的「SRG + 类型后缀」写法（Jade 的五个 @Shadow 都是这个形态）。
        // 映射表里没有带后缀的键，所以先剥掉那一段再查；别的形态 `srgBase` 原样返回。
        String normalized = MemberNamespace.srgBase(member);
        int colon = normalized.indexOf(':');
        if (colon > 0) {
            String name = normalized.substring(0, colon);
            return Optional.ofNullable(fields.get(key(className, name, "")))
                    .map(official -> official + normalized.substring(colon));
        }
        int paren = normalized.indexOf('(');
        if (paren > 0) {
            String name = normalized.substring(0, paren);
            String descriptor = normalized.substring(paren);
            return Optional.ofNullable(methods.get(key(className, name, descriptor)))
                    .map(official -> official + descriptor);
        }
        return Optional.ofNullable(fields.get(key(className, normalized, "")));
    }

    private static String key(String className, String name, String descriptor) {
        return className + ' ' + name + ' ' + descriptor;
    }

    /** {@code srg→intermediary} 的一行：字段 {@code f}/{@code m}、该表那一侧的描述符、intermediary 名。 */
    private record TinyRow(char kind, String descriptor, String intermediaryName) {}

    /** {@code mojmap→srg} 的一行（同名桥要的那一侧事实）：owner 是 mojmap 类，描述符是 mojmap 拼写。 */
    private record MojmapRow(String owner, String name, String descriptor, char kind) {}

    /** yarn {@code intermediary→named} 的一行：源名是 intermediary 名，named 名在索引键里。 */
    private record YarnRow(char kind, String descriptor, String intermediaryName) {}

    /**
     * 「同名桥」的数据：{@code mojmap→intermediary} 类表 + yarn 成员行按「intermediary 类 + named 名」的索引。
     * 见 {@link SrgMapping#resolveIdentityBridge()} 为什么要它。
     */
    private record IdentityBridge(
            Map<String, String> intermediaryClassByMojmapClass,
            Map<String, List<YarnRow>> yarnRowsByOwnerAndNamedName) {}

    /**
     * 两表合成链：{@code knownClasses} 是「第一张表里登记过的 mojmap 类」，{@code rows} 是 SRG 名 → 运行时名。
     *
     * <p>唯一性靠 SRG 名的分配方式（按成员、全局唯一），但「同名多条一律不猜」这条边界仍然要写进代码：
     * 猜错落点会让注入静默挪到另一个成员上，比查不到更糟。
     */
    private static final class TinyChain {

        private final Map<String, String> intermediaryClassBySrgClass;
        private final Map<String, List<TinyRow>> rowsBySrgMember;
        private final Map<String, List<TinyRow>> rowsBySrgOwnerAndName;
        private final Map<String, String> srgClassByMojmapClass;
        private final java.util.Set<String> knownClasses;
        private final java.util.Set<String> tableRoots;
        /** 同名桥；{@code null} 表示这一次没有桥（表不在或显式只给了两张表），结论与改动前相同。 */
        private final IdentityBridge bridge;
        /** SRG 名 → {@code mojmap→srg} 表上的那几行；只有桥开着时非空。 */
        private final Map<String, List<MojmapRow>> mojmapRowsBySrgMember;

        private TinyChain(
                Map<String, String> intermediaryClassBySrgClass,
                Map<String, List<TinyRow>> rowsBySrgMember,
                Map<String, List<TinyRow>> rowsBySrgOwnerAndName,
                Map<String, String> srgClassByMojmapClass,
                java.util.Set<String> knownClasses,
                java.util.Set<String> tableRoots,
                IdentityBridge bridge,
                Map<String, List<MojmapRow>> mojmapRowsBySrgMember) {
            this.intermediaryClassBySrgClass = intermediaryClassBySrgClass;
            this.rowsBySrgMember = rowsBySrgMember;
            this.rowsBySrgOwnerAndName = rowsBySrgOwnerAndName;
            this.srgClassByMojmapClass = srgClassByMojmapClass;
            this.knownClasses = knownClasses;
            this.tableRoots = tableRoots;
            this.bridge = bridge;
            this.mojmapRowsBySrgMember = mojmapRowsBySrgMember;
        }

        /**
         * 裸名（无描述符）的全部候选：{@code rowsBySrgMember} 加上同名桥给的候选，不看 {@code knownClasses}。
         *
         * <p>返回 0 条与多条都原样交给调用方——**歧义必须能被上层看见**，在表这一层折成空会让
         * 「查不到」与「同名多条」变成同一个答案。
         */
        private java.util.List<String> bareCandidates(String name) {
            java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
            for (TinyRow row : rowsBySrgMember.getOrDefault(name, List.<TinyRow>of())) {
                String descriptor = translateDescriptor(row.descriptor());
                out.add(row.kind() == 'f'
                        ? row.intermediaryName() + ':' + descriptor
                        : row.intermediaryName() + descriptor);
            }
            out.addAll(bridgeCandidates(name));
            return java.util.List.copyOf(out);
        }

        private Optional<String> project(String mojmapClass, String member) {
            String normalized = MemberNamespace.srgBase(member);
            int colon = normalized.indexOf(':');
            int paren = normalized.indexOf('(');
            boolean field = colon > 0 && (paren < 0 || colon < paren);
            boolean method = !field && paren > 0;
            String name = field
                    ? normalized.substring(0, colon)
                    : (method ? normalized.substring(0, paren) : normalized);
            // 类根本不在第一张表里时：若它落在表覆盖的命名空间根里（net/minecraft、com/mojang），
            // 那就是「这个类不存在」——不许按名字单独命中（查不到 ≠ 不存在，类都不认识就不是继承）。
            // 表外的命名空间是模组自己的类（refmap 常把继承成员写在目标类上），仍走下面的全局唯一回退。
            if (!knownClasses.contains(mojmapClass) && tableRoots.contains(classRoot(mojmapClass))) {
                return Optional.empty();
            }
            // 带描述符的按「那一种成员」查；裸名字（{@code f_92940_F} 剥掉类型后缀之后就是它）两种都看，
            // 仍然只接受唯一候选——写的是字段名还是方法名，这里不猜。
            char expectedKind = field ? 'f' : (method ? 'm' : 0);
            // 先按 owner 查：同一个 SRG 名在继承链上每层各有一行（m_6973_ 在 46 个类上、m_5874_ 在 16 个
            // 类上），把它们混在一起按名字查会一律撞「多条候选」而投影不到任何一条——即便目标类自己的
            // 那一行就在表里。owner 由 mojmap→srg 类表给出，与 srg→intermediary 的类列同一套拼写。
            String srgOwner = srgClassByMojmapClass.get(mojmapClass);
            if (srgOwner != null) {
                List<TinyRow> owned = rowsBySrgOwnerAndName.getOrDefault(srgOwner + ' ' + name, List.of()).stream()
                        .filter(row -> expectedKind == 0 || row.kind() == expectedKind)
                        .toList();
                Optional<TinyRow> sameOwner = chooseOwned(owned, normalized, field, method);
                if (sameOwner.isPresent()) {
                    return Optional.of(render(sameOwner.get()));
                }
                if (owned.size() > 1) {
                    // owner 自己的重载已经多于一条、描述符又消歧不了：不退回全局（只会更歧义）。
                    return Optional.empty();
                }
            }
            // 目标类自己没登记这一行时（refmap / 选择器常写**目标类**而不是**声明类**：
            // `ClientLevel m_46942_(F)F` 的 m_46942_ 声明在它实现的 LevelTimeAccess 上），
            // 退到「SRG 名全局唯一」：名字唯一就认它，同名多条仍不猜（猜错会把注入挪到另一个成员上）。
            List<TinyRow> candidates = rowsBySrgMember.getOrDefault(name, List.of()).stream()
                    .filter(row -> expectedKind == 0 || row.kind() == expectedKind)
                    .toList();
            if (candidates.size() == 1) {
                return Optional.of(render(candidates.get(0)));
            }
            // 第三段（同名桥）：{@code srg-intermediary} 因「上游 tiny 不给两个命名空间同名的成员写行」
            // 而整条缺席的成员（{@code m_6411_ accept}、{@code m_6299_ getBuffer}），改由
            // mojmap-srg 的 owner/名字/描述符 + yarn 表上的同名行印证出 intermediary 名。
            // 表里真有 1 条时上面已经返回；这里只接 0 条/多条没答案的情形，不覆盖上游明确的行。
            return projectByIdentityBridge(mojmapClass, name, normalized, field, method);
        }

        /**
         * 同名桥的单成员投影：所有条件都必须是表上的事实，任一缺失或多于一个候选都返回空。
         *
         * <ol>
         *   <li>{@code mojmap-srg} 说这个 SRG 名在调用方给的 mojmap 类上有一行（owner + 名字 + 描述符）；
         *   <li>这些行的 owner 经 {@code mojmap→intermediary} 类表落到 intermediary 类，描述符同样翻译；
         *   <li>yarn 表在<b>那个 intermediary 类</b>上、<b>同一 intermediary 描述符</b>、<b>named 名等于该行
         *       mojmap 名</b>的行里给出 intermediary 名——同名成员在两个命名空间里本就是同一个名字，
         *       这正是上游 tiny 不写行的那些成员；</li>
         *   <li>所有行合起来只能给出<b>一个</b> intermediary 名。</li>
         * </ol>
         */
        private Optional<String> projectByIdentityBridge(
                String mojmapClass, String srgName, String normalized, boolean field, boolean method) {
            java.util.Optional<List<MojmapRow>> rows = java.util.Optional.ofNullable(bridge)
                    .map(ignored -> mojmapRowsBySrgMember)
                    .map(table -> table.get(srgName))
                    .filter(list -> !list.isEmpty());
            String mojmapDescriptor = method
                    ? normalized.substring(normalized.indexOf('('))
                    : (field && normalized.indexOf(':') > 0 ? normalized.substring(normalized.indexOf(':') + 1) : "");
            // 调用方给的 owner 必须真的在这个 SRG 名的 mojmap 行里：不是「这个类上的成员」就不替它认；
            // 有据的答案只能有一个，多条时返回空（不猜）。
            return rows.filter(list -> list.stream().anyMatch(row -> row.owner().equals(mojmapClass)
                            && (mojmapDescriptor.isEmpty() || row.descriptor().equals(mojmapDescriptor))
                            && (field ? row.kind() == 'f' : method ? row.kind() == 'm' : true)))
                    .map(this::evidencedMembers)
                    .filter(answers -> answers.size() == 1)
                    .map(answers -> answers.iterator().next());
        }

        /** 裸名查询的桥候选（与 {@link #projectByIdentityBridge} 同一份判据，不要求调用方有 mojmap 类）。 */
        private List<String> bridgeCandidates(String srgName) {
            return bridge == null || mojmapRowsBySrgMember == null
                    ? List.of()
                    : List.copyOf(evidencedMembers(mojmapRowsBySrgMember.getOrDefault(srgName, List.of())));
        }

        /** 把 mojmap-srg 的几行逐条拿 yarn 表印证，收齐所有有据的 intermediary 成员（去重）。 */
        private java.util.LinkedHashSet<String> evidencedMembers(List<MojmapRow> rows) {
            Map<String, String> classTable = bridge.intermediaryClassByMojmapClass();
            java.util.LinkedHashSet<String> answers = new java.util.LinkedHashSet<>();
            for (MojmapRow row : rows) {
                // 类表里没有这张 owner（不在 mojmap→intermediary 映射里）：没有对岸的类，无从印证，跳过这一条。
                java.util.Optional.ofNullable(classTable.get(row.owner())).ifPresent(counterpart -> {
                    String intermediaryDescriptor = translateDescriptor(row.descriptor(), classTable);
                    for (YarnRow yarn : bridge.yarnRowsByOwnerAndNamedName()
                            .getOrDefault(counterpart + ' ' + row.name(), List.of())) {
                        if (yarn.kind() != row.kind() || !yarn.descriptor().equals(intermediaryDescriptor)) {
                            continue;
                        }
                        answers.add(row.kind() == 'f'
                                ? yarn.intermediaryName() + ':' + intermediaryDescriptor
                                : yarn.intermediaryName() + intermediaryDescriptor);
                    }
                });
            }
            return answers;
        }

        /** 目标类自己名下的候选：唯一即取；多条时按描述符（mojmap 拼写换成 srg 拼写）精确消歧，仍多条就不猜。 */
        private Optional<TinyRow> chooseOwned(
                List<TinyRow> owned, String normalized, boolean field, boolean method) {
            if (owned.isEmpty()) {
                return Optional.empty();
            }
            if (owned.size() == 1) {
                return Optional.of(owned.get(0));
            }
            int paren = normalized.indexOf('(');
            String requested;
            if (method && paren > 0) {
                requested = normalized.substring(paren);
            } else if (field) {
                int colon = normalized.indexOf(':');
                requested = colon > 0 ? normalized.substring(colon + 1) : "";
            } else {
                requested = "";
            }
            if (requested.isEmpty()) {
                return Optional.empty();
            }
            String srgRequested = srgDescriptor(requested);
            List<TinyRow> exact = owned.stream().filter(row -> row.descriptor().equals(srgRequested)).toList();
            return exact.size() == 1 ? Optional.of(exact.get(0)) : Optional.empty();
        }

        /** 描述符里的类名从 mojmap 拼写换成 srg 拼写（两表类列的同一空间）；不认识的类型原样保留。 */
        private String srgDescriptor(String descriptor) {
            StringBuilder rewritten = new StringBuilder(descriptor.length() + 16);
            int index = 0;
            while (index < descriptor.length()) {
                char current = descriptor.charAt(index);
                if (current != 'L') {
                    rewritten.append(current);
                    index++;
                    continue;
                }
                int semicolon = descriptor.indexOf(';', index);
                if (semicolon < 0) {
                    rewritten.append(descriptor, index, descriptor.length());
                    break;
                }
                String className = descriptor.substring(index + 1, semicolon);
                rewritten.append('L')
                        .append(srgClassByMojmapClass.getOrDefault(className, className))
                        .append(';');
                index = semicolon + 1;
            }
            return rewritten.toString();
        }

        private String render(TinyRow chosen) {
            String descriptor = translateDescriptor(chosen.descriptor());
            return chosen.kind() == 'f'
                    ? chosen.intermediaryName() + ':' + descriptor
                    : chosen.intermediaryName() + descriptor;
        }

        /** 描述符里的类名从 srg 翻到 intermediary；没有类行的是 identity，原样保留（同名不是缺席）。 */
        private String translateDescriptor(String descriptor) {
            return translateDescriptor(descriptor, intermediaryClassBySrgClass);
        }

        /** 同一份描述符翻译，类表由调用方给（同名桥用的是 mojmap→intermediary 那一张）。 */
        private static String translateDescriptor(String descriptor, Map<String, String> classTable) {
            StringBuilder translated = new StringBuilder(descriptor.length() + 16);
            int index = 0;
            while (index < descriptor.length()) {
                char current = descriptor.charAt(index);
                if (current != 'L') {
                    translated.append(current);
                    index++;
                    continue;
                }
                int semicolon = descriptor.indexOf(';', index);
                if (semicolon < 0) {
                    translated.append(descriptor, index, descriptor.length());
                    break;
                }
                String className = descriptor.substring(index + 1, semicolon);
                translated.append('L')
                        .append(classTable.getOrDefault(className, className))
                        .append(';');
                index = semicolon + 1;
            }
            return translated.toString();
        }
    }
}
