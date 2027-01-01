package dev.unimute.convert;

import dev.unimute.convert.adapter.AdapterOutcome;
import dev.unimute.convert.adapter.AdapterRegistry;
import dev.unimute.convert.classification.ClassificationCache;
import dev.unimute.convert.classification.InstanceEvidence;
import dev.unimute.convert.classification.InstanceLocator;
import dev.unimute.failure.Attribution;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.EventCodes;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.MappingProfile;
import java.util.Comparator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 内嵌 jar 的数据面：把制品自带的嵌套模组枚举出来，连同它们的身份、依赖、来源标记一起交给装配层。
 *
 * <h2>为什么必须分开</h2>
 *
 * <p>47 件真实语料里有 33 件带内嵌 jar，而且它们经常是<b>依赖的提供者</b>：create 6.0.8 带
 * {@code META-INF/jarjar/flywheel-forge-1.20.1-1.0.5.jar} 与 {@code Ponder-Forge-1.20.1-1.0.91.jar}，
 * fabric-api 带 53 个模块。只读外层，这些模组在依赖判定里根本不存在，于是「同组里却报缺依赖」。
 * AMFI 与 TubeJar 都把内嵌 jar 当独立模组加载，我们照做。
 *
 * <h2>边界</h2>
 *
 * <ul>
 *   <li><b>递归展开到没有更多层</b>（{@link #MAX_MODULE_DEPTH} 为上限，外层算第 0 层）：内嵌 jar 里
 *       再嵌的模组同样进清单，来源路径按 {@code 外层!/一层!/二层!} 记全，装配层据此定位。
 *       只展开一层曾是最常见的打包形态上的整层放弃：{@code create-fabric-6.0.8.1} 一件里 16 个内嵌模块
 *       （14 个 porting_lib 模块加 ponder/registrate 的传递载荷）因为「更深一层还有模组」被整批跳过。</li>
 *   <li><b>环检测</b>：同一条展开链上出现逐字节相同的载荷（容器 {@link SourceJar#sha256()} 重复）时
 *       停止这一支，留一行带码的环见证（{@code A -> B -> A}）——自相似的制品不许让展开无界，
 *       也不许用栈溢出代替判断。</li>
 *   <li><b>深度上限</b>：超过 {@link #MAX_MODULE_DEPTH} 的层带码留痕并跳过，<b>其余层照常装载</b>；
 *       超深与环都是我们的策略边界，不是制品的缺陷，因此既不整件拒、也不与「随包库」混成一个码。</li>
 *   <li><b>没有描述符的内嵌 jar 不是模组</b>（随包库），跳过并留一行 {@code NESTED_LIBRARY_SKIPPED}，
 *       不算静默丢弃；它自己内嵌的层照常继续展开——库的壳里也可能装着模组。</li>
 *   <li><b>本类不做装配</b>：并进加载集合、被依赖者先装、独立记录都在装配层（L5）。
 *       这里只给数据，且给的是<b>已经转换好的 IR</b>——装配层不许再解析一遍 jar。</li>
 * </ul>
 *
 * <p>确定性：按（层深，来源路径）排序——外层在前，其次各层按路径字典序。同一制品两次展开给出同一份
 * 清单与同一顺序；「同 id 留哪一份」也走这一个序，不靠枚举的运气。
 */
public final class NestedModules {

    private static final String METADATA_SPEC =
            "fabric.mod.json、META-INF/neoforge.mods.toml 与 META-INF/mods.toml（按实质化判定）";

    /**
     * 不接收身份自证行的输出通道：只给不看诊断行的便捷入口（用例/探针）用。
     *
     * <p>产品路径必须传真实通道（{@code HostJournal.out()::println}）：否则逐层身份判定与
     * {@code LINE_ROUTED} 改判行会在启动日志里消失——上层只看得到外层那一行，内嵌层「判过没有」无答案。
     */
    private static final Consumer<String> NO_OUT = line -> {};

    /**
     * 允许展开的模块层数上限（外层制品算第 0 层，直接子 jar 算第 1 层）。
     *
     * <p><b>与容器读取上限 {@link SourceJar#MAX_NESTED_DEPTH} 是两个数，而且必须一大一小</b>：
     * 那个是「读不动了」的结构安全线，这个是「我们只做到这么深」的策略边界。读取上限必须明显更大，
     * 否则超深制品在读的那一刻就被整件拒，我们连「第 9 层超限」这句话都来不及说。
     *
     * <p>8 层的依据：真实语料实测最深 3 层（create-fabric 的 jar-in-jar 再套一层，共 123 个载荷层），
     * 放到 8 层是给真制品两个数量级的余量；它挡的是「自相似无限嵌套」这类病态输入，不是正常打包。
     * 垫片线 {@code host/LoadClassSet} 的同类递归引用同一族常量（那里用的是读取上限）。
     */
    public static final int MAX_MODULE_DEPTH = SourceJar.MAX_MODULE_DEPTH;

    /**
     * 环检测码：同一条展开链上再次出现同一份载荷。
     *
     * <p>与深度上限分开，是因为玩家要做的事不同：环是制品自己套自己（找作者），超深是我们只做到第
     * {@value #MAX_MODULE_DEPTH} 层（等我们放开）。混成一个码，两种结局在报表里不可分辨。
     *
     * <p>两枚码已登记在 {@code failure/CapabilityGapCodes}，这里引用的是那里的常量（生产点不许写裸串——
     * 同一个码两处定义，改名只改一处就会漂移）。{@link #nestedGapCode(String)} 的兜底保留：
     * 它防的是「码表回退」这种中间态，退回时行内仍带 {@code kind=}，两种结局依然分得开。
     */
    static final String CODE_CYCLE = CapabilityGapCodes.Code.NESTED_CYCLE_DETECTED.code();

    /** 深度上限码；登记与退回规则同 {@link #CODE_CYCLE}。 */
    static final String CODE_DEPTH_LIMIT = CapabilityGapCodes.Code.NESTED_DEPTH_LIMIT_EXCEEDED.code();

    /**
     * 一个模组层（外层或任意深度的内嵌层）。
     *
     * @param outerArtifact   外层制品文件名（记录表里据此归属）
     * @param innerPath       内嵌 jar 在制品里的条目路径，多层用 {@code !/} 连接；外层为空串
     * @param descriptorEntry 这一层自己的描述符条目
     * @param descriptorText  描述符原文（供报表与装配层引用，不必再读 jar）
     * @param format          来源格式（由 {@link LoaderClaims} 判定）
     * @param ir              已转换好的中间表示
     */
    public record Entry(
            String outerArtifact,
            String innerPath,
            String descriptorEntry,
            String descriptorText,
            LoaderClaims.Format format,
            UmIr.Mod ir,
            GapLedger.Reconciliation reconciliation,
            List<dev.unimute.failure.CapabilityGap> gaps) {
        public Entry {
            gaps = List.copyOf(gaps == null ? List.of() : gaps);
        }

        /** 老形状（只给清单用途的调用方/用例）：不带对账与缺口。 */
        public Entry(String outerArtifact, String innerPath, String descriptorEntry, String descriptorText,
                LoaderClaims.Format format, UmIr.Mod ir) {
            this(outerArtifact, innerPath, descriptorEntry, descriptorText, format, ir, null, List.of());
        }

        public String modId() {
            return ir.mod().id();
        }

        public String version() {
            return ir.mod().version();
        }

        public List<UmIr.Dependency> dependencies() {
            return ir.dependencies();
        }

        public boolean nested() {
            return !innerPath.isEmpty();
        }

        /**
         * 层深：外层制品 0，直接子 jar 1，{@code 一层!/二层} 2——{@code innerPath} 里的 {@code !/} 个数。
         *
         * <p>由路径现算而不另存一个字段：路径是唯一来源，两个字段并存迟早对不上（而「深度算错」的
         * 表现是判重选错版本，看起来像上游语义问题）。
         */
        public int depth() {
            return innerPath.isEmpty() ? 0 : innerPath.split("!/", -1).length;
        }

        /** 记录表/报表里的一行来源：{@code 外层制品!/内层路径}。 */
        public String origin() {
            return innerPath.isEmpty() ? outerArtifact : outerArtifact + "!/" + innerPath;
        }
    }

    /** 枚举结果：要么给出一份有序的模组清单，要么给出一条拒绝。 */
    public sealed interface Result {

        /**
         * 枚举成功。
         *
         * @param entries           进装配的模组清单（同 id 只留一份，顺序按层深与来源路径）
         * @param notes             观测与缺口行（行首是码，见类的边界说明）
         * @param droppedContainers 因「同 id 多份载荷」被丢掉的那些内嵌容器的来源路径
         *                          （{@code 外层!/一层!/二层}）。<b>装配层的类集合必须跳过这些容器</b>：
         *                          它们的类还在制品里，但那一份不该被定义——同一 FQN 两份字节会让
         *                          {@code HOST_CLASS_CONFLICT} 把整件制品拒掉，而玩家看到的是
         *                          「加载器拒了我的模组」。清单在这一个地方给出，装配层不许自己再从
         *                          notes 里解析（那是同一条判据的第二份实现，两份早晚分叉）。
         */
        record Collected(List<Entry> entries, List<String> notes, List<String> droppedContainers)
                implements Result {

            public Collected {
                entries = List.copyOf(entries);
                notes = List.copyOf(notes);
                droppedContainers = List.copyOf(droppedContainers);
            }

            /** 没有多份载荷要丢的调用方（测试与单层制品）用的形状。 */
            public Collected(List<Entry> entries, List<String> notes) {
                this(entries, notes, List.of());
            }

            /**
             * 给依赖求值用的夹带清单：外层制品文件名 → （它夹带的载荷 modId → 载荷版本）。
             *
             * <p>为什么由本类出这一份：哪些条目算「被夹带的一层载荷」、外层是谁，只有 {@link NestedModules}
             * 定义过。让消费方自己去解析 {@code outer!/inner} 字符串，就是同一条判据的第二份实现——
             * 两份判据早晚分叉，而分叉的表现是「夹带里明明带着的依赖被判成缺失」。
             *
             * <p>形状与 {@code depend/DependencySources.Candidate#bundled()} 一致，装配层直接搬过去即可
             * （配合 {@code DependencySources(..., allTiers=true)}，第 3 档才真正参与判定）。
             * 外层制品即使什么都没夹带也会出现，值为空表——这样装配层按文件名一一对应，不必判空。
             */
            public java.util.Map<String, java.util.Map<String, String>> bundledByArtifact() {
                java.util.Map<String, java.util.Map<String, String>> byOuter = new java.util.TreeMap<>();
                for (Entry entry : entries) {
                    java.util.Map<String, String> bundled =
                            byOuter.computeIfAbsent(entry.outerArtifact(), outer -> new java.util.TreeMap<>());
                    if (entry.nested()) {
                        // 同一外层里同 id 出现两次（复式夹带）：**留下哪一份必须显式**，不许 putIfAbsent
                        // 吃掉第二份不说一声。依据是声明序（上游 JarJar 也是「求交后取第一个命中」），
                        // 而「丢掉了哪些版本」由 collectBundledFacts 逐条印出来。
                        bundled.putIfAbsent(entry.modId(), entry.version());
                    }
                }
                java.util.Map<String, java.util.Map<String, String>> frozen = new java.util.TreeMap<>();
                byOuter.forEach((outer, bundled) ->
                        frozen.put(outer, java.util.Collections.unmodifiableMap(bundled)));
                return java.util.Collections.unmodifiableMap(frozen);
            }
        }

        record Refused(LoadRefusal refusal) implements Result {}
    }

    /** 单层转换的结局：要么给一组清单项（多模组的制品一层出多条），要么给拒绝记录。 */
    private sealed interface Step {

        record One(List<Entry> entries) implements Step {}

        record Stop(LoadRefusal refusal) implements Step {}
    }

    private NestedModules() {}

    /**
     * 降级观测的出口：把「我们读不出来」<b>立刻</b>写进调用方的输出通道并记一行，然后继续，绝不因此拒绝任何制品。
     *
     * <p><b>为什么不只是 {@code notes.add}</b>：notes 是启动摘要/报表那一栏，它的可见性取决于下游有没有遍历它——
     * 一处只进 notes 的观测，等于把「这条字符串出现在任何人眼前」交给下游的实现细节。这里把同一行同时交给
     * 调用方的 {@code out}（产品路径是 {@code HostJournal.out()::println}），于是<b>记录的那一刻就已经可见</b>，
     * 不以「下游是否遍历 notes」为条件。{@code out} 缺省是 {@code NO_OUT}（用例/探针），此时仍进 notes。
     *
     * <p>名字取 {@code reportDefect} 是静态检查（SC002/SC008）认可的失败汇名：这里记的是<b>我们的</b>读取缺陷
     * （启动器元数据/分类缓存坏了），不是制品的缺陷，所以它不进拒绝通道、也不改变判决——制品照常装载，
     * 玩家在诊断里多看到一行。别名（{@code reportFailure} 之类）会被 SC008 拦：失败汇只许这一个名字。
     */
    private static void reportDefect(List<String> notes, Consumer<String> out, String line) {
        notes.add(line);
        out.accept(line);
    }

    /**
     * 反射样字符串的观测行（D7-9）：外层与每一层内嵌一起扫，只在认出符号或读不出来时才印。
     *
     * <p>为什么印在转换这一层：这些符号只活在常量池的一条字符串里，过了这次读取就再也拿不到；
     * 而「哪些符号跨版本会变」由符号表那一侧判，本层只交事实。
     *
     * <p><b>只在「有类读不出来」时印</b>（{@code unreadable>0}）。这个通道的每一行都会被
     * {@code HostLauncher#nestedGaps} 变成缺口记录表里的一行，而 {@code gaps>0} 就是「加载器自己的问题」——
     * 把「这个制品有 N 条反射字符串」印进去，等于给每一件用了 {@code Class.forName} 的正常模组记一笔债：
     * 45 件里 xaerominimap 47 条、lithium 8 条，全都会被算成部分生效。符号本身不是债
     * （要等符号表那一侧判出「这条会变」才是），所以在这里只记真正的「我们没读到」。
     */
    private static void reportReflectiveSymbols(SourceJar jar, List<String> notes) {
        List<ReflectiveSymbols.Scan> scans = new ArrayList<>();
        scanReflectiveSymbols(jar, 0, scans);
        ReflectiveSymbols.Scan combined = ReflectiveSymbols.merge(scans);
        if (combined.unresolvedClasses() == 0) {
            return;
        }
        notes.add(combined.reportLine(jar.fileName()));
    }

    /**
     * 反射样字符串的扫描也跟着递归：只扫外层与直接子层时，第 2 层里的 {@code Class.forName}
     * 一条都看不到，而「哪些符号跨版本会变」正需要全量事实。
     *
     * <p>深度用 {@link #MAX_MODULE_DEPTH} 同一个数：扫描面与展开面不许各有一套上限，
     * 否则会出现「展开了但没扫」的层，那比不扫更容易误导。
     */
    private static void scanReflectiveSymbols(SourceJar view, int depth, List<ReflectiveSymbols.Scan> scans) {
        scans.add(ReflectiveSymbols.scan(view));
        if (depth >= MAX_MODULE_DEPTH) {
            return;
        }
        for (String nestedPath : view.nestedJars()) {
            view.sub(nestedPath).ifPresent(child -> scanReflectiveSymbols(child, depth + 1, scans));
        }
    }

    /**
     * 本地分类缓存：没有这个文件是常态，安静跳过；文件在但读不了时记一行降级并退回无缓存。
     *
     * <p>为什么「缺失安静、损坏留痕」：缓存是我们自己的产物，没有它只是少一次加速；
     * 而一个坏掉的缓存文件会让同一批制品按过期结论装载，那必须出现在诊断里。
     */
    private static ClassificationCache cacheOrDefault(List<String> notes, Consumer<String> out) {
        Path file = ClassificationCache.defaultFile();
        if (!Files.isRegularFile(file)) {
            return ClassificationCache.empty();
        }
        try {
            return ClassificationCache.read(file);
        } catch (IOException unreadable) {
            reportDefect(notes, out, "INSTANCE_CACHE_UNREADABLE file=" + file.getFileName()
                    + " reason=分类缓存文件在但读不了，本次按无缓存判："
                    + unreadable.getClass().getSimpleName() + ": " + unreadable.getMessage());
            return ClassificationCache.empty();
        }
    }

    /**
     * 定位实例证据：只在「文件在但读不了」时接住并记一行降级，其余情形由分类层自己留观测行。
     *
     * <p>家族是 {@code Optional}，判不出来就是空——<b>这里绝不替它填一个格式</b>。
     * 填了就等于把「我们不知道」写成「就是那个格式」，而这正是今天两件正常制品被判成模组缺陷的形态。
     */
    private static InstanceEvidence evidenceOrDefault(List<String> notes, Path jarPath, Consumer<String> out) {
        try {
            InstanceLocator.Located located = InstanceLocator.locate(jarPath);
            notes.addAll(located.observations());
            return located.evidence();
        } catch (IOException | IllegalStateException unreadable) {
            // 两种形态都要接住：启动器清单是 IOException，版本 json 解析失败是 IllegalStateException
            // （分类层原话：「读不了与没有是两件事，抛出并让装配点带文件路径报出来」）。
            reportDefect(notes, out, "INSTANCE_EVIDENCE_UNREADABLE artifact=" + jarPath.getFileName()
                    + " reason=启动器元数据读不出来（文件在但读不了），按字节证据判："
                    + unreadable.getClass().getSimpleName() + ": " + unreadable.getMessage());
            return InstanceEvidence.unknown();
        }
    }

    /**
     * 装配入口：自己定位实例证据与本地分类缓存。
     *
     * <p>这是一份证据与一份缓存对<b>整份制品</b>成立的入口：外层与每层内嵌共用同一份，
     * 不按层重判（外层分类与内嵌分类各判一次会让同一份制品的两层得出不同来源结论）。
     */
    public static Result collect(Path jarPath) throws IOException {
        return collect(jarPath, MappingProfile.minecraft1201());
    }

    /**
     * 带版本档案的入口：命名空间与映射方向由档案给出，转换器不自己决定「哪个版本」。
     *
     * <p>档案只在这里往下传，本类不解释它——「运行期是哪套命名空间」是各转换器照着档案做的判断。
     */
    public static Result collect(Path jarPath, MappingProfile profile) throws IOException {
        List<String> notes = new ArrayList<>();
        InstanceEvidence instance = evidenceOrDefault(notes, jarPath, NO_OUT);
        ClassificationCache cache = cacheOrDefault(notes, NO_OUT);
        return collect(jarPath, profile, instance, cache, notes, NO_OUT);
    }

    /** 调用方已定位过实例证据的入口：本类不再自己定位一遍。 */
    public static Result collect(Path jarPath, MappingProfile profile, InstanceEvidence instance)
            throws IOException {
        List<String> notes = new ArrayList<>();
        ClassificationCache cache = cacheOrDefault(notes, NO_OUT);
        return collect(jarPath, profile, instance, cache, notes, NO_OUT);
    }

    /**
     * 装配层传映射表的入口：与属性来源（{@link TargetProjection#shared(MappingProfile)}）共用同一份判据。
     *
     * <p>两种来源只决定「表从哪来」，判断只有 {@link TargetProjection} 一份。
     */
    public static Result collect(Path jarPath, MappingProfile profile, TargetProjection targetProjection)
            throws IOException {
        return collect(jarPath, AdapterRegistry.defaults(profile, targetProjection));
    }

    /**
     * 装配层已经建过登记表的入口：与装配层用**同一个** {@link AdapterRegistry} 实例。
     *
     * <p>为什么必须能传进来：登记表里「某个格式的适配器不在」是本次构建的事实。两处各建一份，
     * 就会出现「装配层说这一版不带 Forge、内嵌层却按 Forge 转」这种自相矛盾的读数。
     */
    public static Result collect(Path jarPath, AdapterRegistry adapters) throws IOException {
        return collect(jarPath, adapters, NO_OUT);
    }

    /**
     * 产品路径：除登记表外再带<b>调用方的输出通道</b>，把逐层身份自证行与 {@code LINE_ROUTED} 改判行交出去。
     *
     * <p>不给通道（上面的便捷入口）意味着逐层身份行被丢弃——那正是这条通道要堵的洞：内嵌层的 NeoForge
     * 路由此前只写 {@code System.out}，启动日志与用例两处都看不到。{@code LoaderPipeline} 传
     * {@code HostJournal.out()::println}，与本类其余自证行同一条流。
     */
    public static Result collect(Path jarPath, AdapterRegistry adapters, Consumer<String> out) throws IOException {
        List<String> notes = new ArrayList<>();
        InstanceEvidence instance = evidenceOrDefault(notes, jarPath, out);
        ClassificationCache cache = cacheOrDefault(notes, out);
        return collect(jarPath, adapters, instance, cache, notes, out);
    }

    private static Result collect(
            Path jarPath,
            MappingProfile profile,
            InstanceEvidence instance,
            ClassificationCache cache,
            List<String> notes,
            Consumer<String> out)
            throws IOException {
        return collect(
                jarPath, AdapterRegistry.defaults(profile, TargetProjection.shared(profile)), instance, cache, notes, out);
    }

    private static Result collect(
            Path jarPath,
            AdapterRegistry adapters,
            InstanceEvidence instance,
            ClassificationCache cache,
            List<String> notes,
            Consumer<String> out)
            throws IOException {
        SourceJar jar = SourceJar.open(jarPath);
        reportReflectiveSymbols(jar, notes);
        List<Entry> entries = new ArrayList<>();
        Context context = new Context(jar.fileName(), adapters, instance, cache, out);
        if (descriptorOf(jar).isPresent()) {
            Step outer = convertOne(jar, jar.fileName(), "", notes, context);
            if (outer instanceof Step.Stop stop) {
                return new Result.Refused(stop.refusal());
            }
            entries.addAll(((Step.One) outer).entries());
        }
        // 展开链的起点是外层容器本身：第一个「链上重复」的比较对象就包括它，
        // 所以 A!/B!/A 这种自相似在第一次回指时就停，不必等到第二次绕圈。
        expandLayer(jar, "", 0, List.of(jar.sha256()), List.of(""), entries, notes, context);
        // 顺序先定死再判重：同 id 留哪一份、载荷清单取哪一份，全都按这一个序（不靠枚举运气）。
        entries.sort(Comparator.comparingInt(Entry::depth).thenComparing(Entry::origin));
        Map<String, List<Entry>> grouped = byModId(entries);
        notes.addAll(collisionNotes(grouped));
        // 载荷清单的去重事实要在**去重之前**取：去重之后同一外层里就不再有第二份可说了。
        notes.addAll(bundledDuplicateFacts(
                grouped.values().stream().flatMap(List::stream).toList()));
        Optional<LoadRefusal> declaredTwice = collisionRefusal(grouped, jar);
        if (declaredTwice.isPresent()) {
            return new Result.Refused(declaredTwice.get());
        }
        // 判决没拒（含「同 id 同 payload」那一档）之后再去重：留下的那一份进装配，
        // 丢掉的来源已经写在 collisionNotes 的 kept/dropped 行里，不静默。
        List<String> droppedContainers = new ArrayList<>();
        entries = dropDuplicatedPayloads(grouped, droppedContainers);
        if (entries.isEmpty()) {
            // 「零条目 + 零说明」是静默少算：调用方拿到空清单时无法区分「这件不是模组」和
            // 「我们把它丢了」。外层与内嵌都没有描述符时必须有这一行，且在条数上自证扫过哪几层。
            //
            // 注意这一行的**判决含义**：「什么都没找到」不等于「不是模组」。按 2026-11-30 收窄的口径，
            // 「不是模组」只在有正面证据时成立（MANIFEST 的 FMLModType ∈ LIBRARY/GAMELIBRARY/LANGPROVIDER，
            // 或外层无描述符但装着内嵌 jar），纯缺席仍是 `MOD_METADATA_MISSING` 拒绝——把「我们不认识它」
            // 写成「它不存在」是更坏的错。所以这里只留观测，不改判决。
            notes.add("NO_DESCRIPTOR_FOUND artifact=" + jar.fileName()
                    + " nestedJars=" + jar.nestedJars().size()
                    + " reason=外层没有模组描述符，内嵌的 " + jar.nestedJars().size()
                    + " 层里也没有带描述符的模组：这是「加载器没找到」，不是「它不存在」，"
                    + "判决仍按制品级元数据缺失拒绝");
        }
        return new Result.Collected(entries, notes, droppedContainers);
    }

    /**
     * 同一外层制品夹带同一个 mod id 两次（复式夹带）时的**留痕**：留下哪一份、丢掉了哪些版本、依据是什么。
     *
     * <p>为什么必须有这一行：载荷清单（{@code bundledByArtifact}）每个 id 只留一个版本，另一个被吃掉——
     * 而玩家/报表拿到的只是「由 X 夹带了 id@v」。留下的是哪一份、另一份是什么版本，此前一个字都没有，
     * 于是「依赖被另一个版本的载荷满足」这件事在日志里不可见。上游同样是「求交后取第一个命中」，
     * 不是取最高，所以这一行还必须写清依据，让读的人不必去猜我们用的是哪条规则。
     */
    static List<String> bundledDuplicateFacts(List<Entry> entries) {
        Map<String, List<Entry>> byOuterAndId = new LinkedHashMap<>();
        for (Entry entry : entries) {
            if (!entry.nested()) {
                continue;
            }
            byOuterAndId.computeIfAbsent(entry.outerArtifact() + "\u0000" + entry.modId(),
                    unused -> new ArrayList<>()).add(entry);
        }
        List<String> facts = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> group : byOuterAndId.entrySet()) {
            List<Entry> same = group.getValue();
            if (same.size() < 2) {
                continue;
            }
            // 与去重走同一个序（最浅层优先）：两处各算一遍就会给出互相矛盾的「留下了哪一份」。
            // 字段沿用既有形状（kept/dropped 写**版本**），来源另加 keptFrom/droppedFrom：
            // 多层展开之后同一个版本号可能来自两处，「哪个版本」与「哪一层」是两件事，混成一个字段
            // 会让读的人分不清该删哪一份。
            List<Entry> ordered = keepOrder(same);
            List<String> droppedVersions = new ArrayList<>();
            List<String> droppedFrom = new ArrayList<>();
            for (Entry candidate : ordered.subList(1, ordered.size())) {
                droppedVersions.add(candidate.version());
                droppedFrom.add(origin(candidate.outerArtifact(), candidate.innerPath()));
            }
            facts.add(EventCodes.NESTED_MOD_ID_COLLIDES + " artifact=" + ordered.get(0).outerArtifact()
                    + " id=" + ordered.get(0).modId()
                    + " jij-same-id kept=" + ordered.get(0).version()
                    + " dropped=" + String.join(",", droppedVersions)
                    + " keptFrom=" + origin(ordered.get(0).outerArtifact(), ordered.get(0).innerPath())
                    + " droppedFrom=" + String.join(",", droppedFrom)
                    + " rule=" + KEEP_RULE
                    + " reason=同一外层制品夹带了同一个 mod id 的多份载荷，载荷清单每个 id 只留一份；"
                    + "留下哪一份与去重同一个序（见 rule），被丢掉的逐条见 dropped 与 droppedFrom");
        }
        facts.sort(String::compareTo);
        return facts;
    }

    /**
     * 同一制品里两处声明同一个 mod id：一条观测行，带回两处来源。
     *
     * <p>为什么必须在这里写一行：上层装配按 id 去重（{@code LoaderPipeline} 的 {@code present.add}），
     * 于是第二条会被丢掉——而丢掉这件事此前一行都不留。玩家看到的是一份被装上了、另一份不见了，
     * 报表上看不出我们做过选择。上游遇到同一作用域的同名 id 也是硬失败，不是先到者胜。
     *
     * <p>观测与判决分两条出口：本方法只写 {@link EventCodes#NESTED_MOD_ID_COLLIDES} 观测行（哪一层、
     * 哪两处、各自什么来源）；<b>判决</b>由 {@link #collisionRefusal} 产出——来源不同才是
     * {@code MOD_ID_DECLARED_TWICE}（归模组缺陷），同一来源读两遍只留观测。跨制品的同 id 仍归
     * {@code Arbitrator} 判 {@code MOD_ID_DUPLICATE}，两件事不并成一个码。
     */
    private static List<String> collisionNotes(Map<String, List<Entry>> byModId) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> group : byModId.entrySet()) {
            List<Entry> same = group.getValue();
            if (same.size() < 2) {
                continue;
            }
            List<String> origins = new ArrayList<>();
            for (Entry entry : same) {
                origins.add(origin(entry.outerArtifact(), entry.innerPath()));
            }
            List<String> payloads = payloadHashes(same);
            if (payloads.size() == 1) {
                // 同一份载荷被打了两遍（同一个内嵌库出现在两个来源里）：不是冲突，去重即可。
                // kept 写留下来的那一处来源、dropped 写被丢掉的来源，玩家据此能看出我们做过选择。
                String keptOrigin = origin(keepOrder(same).get(0).outerArtifact(),
                        keepOrder(same).get(0).innerPath());
                List<String> dropped = new ArrayList<>();
                for (String candidate : origins) {
                    if (!candidate.equals(keptOrigin)) {
                        dropped.add(candidate);
                    }
                }
                lines.add(EventCodes.NESTED_MOD_ID_COLLIDES + " artifact=" + same.get(0).outerArtifact()
                        + " id=" + group.getKey()
                        + " kept=" + keptOrigin
                        + " dropped=" + String.join(",", dropped)
                        + " payload=" + payloads.get(0)
                        + " reason=同 id 同 payload（逐字节相同的那一份），已去重只装一份；"
                        + "这不是冲突，拒掉它等于把同一个库打了两次的制品判死");
                continue;
            }
            if (declaresOuter(same)) {
                lines.add(EventCodes.NESTED_MOD_ID_COLLIDES + " artifact=" + same.get(0).outerArtifact()
                        + " id=" + group.getKey()
                        + " sources=" + String.join(",", origins)
                        + " payloads=" + String.join(",", payloads)
                        + " reason=外层制品自己声明的 mod id 又在它夹带的内嵌 jar 里出现，且 payload 不同；"
                        + "这是冲突不是能力缺口，判决按冲突规则显式拒绝而不是先到者胜");
                continue;
            }
            // 全部落在内嵌层、且载荷不同：这是「嵌套同 id」那一族，按最浅层优先选一份，留痕但不拒。
            // 展开多层之后这是**常态**，不是制品写错：create-fabric 一件里 14 个 id 在 depth 1 与
            // depth ≥2 同时出现（各自带的版本不同），另有 14 组同深度冲突（同一库被两个上游模块各带一份）。
            // 拒掉它们等于把「最常见的打包形态」判死，而玩家看到的是「加载器拒了我的模组」。
            List<Entry> ordered = keepOrder(same);
            lines.add(EventCodes.NESTED_MOD_ID_COLLIDES + " artifact=" + same.get(0).outerArtifact()
                    + " id=" + group.getKey()
                    + " nested-same-id kept=" + describe(ordered.get(0))
                    + " dropped=" + joined(ordered.subList(1, ordered.size()))
                    + " depths=" + depths(same)
                    + " family=" + (distinctDepths(same) == 1 ? "same-depth" : "cross-depth")
                    + " payloads=" + String.join(",", payloads)
                    + " rule=" + KEEP_RULE
                    + " reason=同一个制品的多处内嵌层带了同一个 mod id 且载荷不同，运行期只能装一份："
                    + "按上面的规则选一份、其余丢掉的逐个点名，不拒绝整件制品");
        }
        return lines;
    }

    /**
     * 同 id 多份载荷时留下的那一份按什么规则选：<b>最浅层优先，同层按来源路径字典序</b>。
     *
     * <p>为什么不是「版本最高」：版本比较要解析上游的各种版本串（{@code 2.3.13+1.20.1}、
     * {@code 0.4.0-beta.2}），猜错一次就会静默换掉玩家本来在用的那份；而「制品自己声明的版本
     * 优先于传递夹带的副本」不需要解析版本，也符合打包者的意图（上游 JarJar 同样是「求交后取第一个命中」，
     * 不是取最高）。
     */
    private static final String KEEP_RULE = "最浅层优先，同层按来源路径字典序（上游 JarJar 求交后取第一个命中）";

    /** 这一组里有没有哪一份是外层制品自己的声明。 */
    private static boolean declaresOuter(List<Entry> same) {
        for (Entry entry : same) {
            if (!entry.nested()) {
                return true;
            }
        }
        return false;
    }

    /** 条目的一行身份：{@code 来源@版本}（报表里读的人据此判断该删哪一份）。 */
    private static String describe(Entry entry) {
        return origin(entry.outerArtifact(), entry.innerPath()) + "@" + entry.version();
    }

    private static String joined(List<Entry> entries) {
        List<String> described = new ArrayList<>();
        for (Entry entry : entries) {
            described.add(describe(entry));
        }
        return String.join(",", described);
    }

    private static String depths(List<Entry> same) {
        List<String> values = new ArrayList<>();
        for (Entry entry : same) {
            String value = String.valueOf(entry.depth());
            if (!values.contains(value)) {
                values.add(value);
            }
        }
        return String.join(",", values);
    }

    private static long distinctDepths(List<Entry> same) {
        return same.stream().mapToInt(Entry::depth).distinct().count();
    }

    /**
     * 同一制品里同一个 id 来自<b>两处不同来源</b>：整件拒绝（{@code MOD_ID_DECLARED_TWICE}）。
     *
     * <p>判据只有一条，而且必须与观测行分开数：<b>来源</b>（外层/内层路径）不同才是「声明了两遍」。
     * 同一来源读两遍（同一个描述符里写了两段、或同一份内嵌 jar 被枚举两次）不构成这个判决——
     * 那种形态的产物是同一份声明，拒掉它等于把读法的重复放大成制品缺陷，只留观测行。
     *
     * <p>归因是 {@code MOD_DEFECT} 而不是冲突：冲突的举证要求「两个互不相同的成员各自单独存在时都通过」，
     * 而 {@code List.of(a.jar, a.jar)} 去重后只剩一个成员，见证永远凑不齐，{@code FailureClassifier}
     * 会把这条降级成「加载器未证」——把模组写重记成我们的错。模组作者看到的是「你把这个 id 写了两遍」。
     *
     * <p><b>「同一来源读两遍」当前为什么不可达</b>（这三条是它的上游判据，任何一条被放宽都会让它重新可达）：
     * ① Forge 的 {@code identitiesOf}（{@code ForgeConverter:419} 起）对同一 {@code modId} 的第二个
     * {@code [[mods]]} 表直接判 {@code FORGE_MOD_METADATA_INVALID}；② NeoForge 对
     * {@code modTables().size() > 1} 直接判 {@code NEOFORGE_MOD_METADATA_INVALID}（{@code NeoForgeConverter:341}）；
     * ③ Fabric 一份 {@code fabric.mod.json} 只有一个 id，而内嵌 jar 由 {@code SourceJar#nestedJars()} 从
     * {@code entries} 的键枚举，天然去重。
     *
     * <p><b>若上述任一条被放宽（例如将来支持「一个描述符多个模组」），这里必须仍然拒同一来源的重复</b>：
     * 放过去等于把两份声明并成一份、装配层按 id 去重后静默少一个模组——玩家少功能且日志里什么都没有。
     * 所以这个守卫是防御，不是死代码；它现在的用途是保证那条判据的方向不会随上游放宽而反转。
     */
    private static Optional<LoadRefusal> collisionRefusal(Map<String, List<Entry>> byModId, SourceJar jar) {
        for (Map.Entry<String, List<Entry>> group : byModId.entrySet()) {
            List<Entry> same = group.getValue();
            if (same.size() < 2) {
                continue;
            }
            List<String> origins = new ArrayList<>();
            for (Entry entry : same) {
                String origin = origin(entry.outerArtifact(), entry.innerPath());
                if (!origins.contains(origin)) {
                    origins.add(origin);
                }
            }
            if (origins.size() < 2) {
                continue;
            }
            List<String> payloads = payloadHashes(same);
            if (payloads.size() == 1) {
                // 同 id 同 payload：不是两份声明，是同一份载荷被打了两遍。去重在 collect 里做，
                // 这里不拒——拒掉等于把「同一个库随包带了两次」判成制品缺陷。
                continue;
            }
            if (!declaresOuter(same)) {
                // 全部落在内嵌层且载荷不同：这是「嵌套同 id」，按 {@link #KEEP_RULE} 选一份并留痕
                // （观测行由 {@link #collisionNotes} 产出）。判据的分界线是**外层自己有没有参与**——
                // 外层自己也被写重了才是制品缺陷；夹带里两份不同版本的同一个库是打包常态。
                continue;
            }
            String detail = "制品 " + jar.fileName() + " 把模组 id \"" + group.getKey() + "\" 声明了 "
                    + same.size() + " 次：" + String.join(" 与 ", origins)
                    + "，两份载荷逐字节不同（sha256=" + String.join(" / ", payloads) + "）"
                    + "。同一个制品里同一个 id 只能装一份，这是制品自己写重了——不是两个模组撞车，"
                    + "也不是加载器没有承载；按既定口径显式拒绝，不做先到者胜，也不静默丢掉其中一份";
            return Optional.of(Refusals.refuse(new FailureClassifier.Draft(
                    Refusals.MOD_ID_DECLARED_TWICE,
                    jar.fileName(),
                    "CLS-004",
                    detail,
                    new Attribution.SingleModArtifact(jar.fileName(), METADATA_SPEC, origins))));
        }
        return Optional.empty();
    }

    /**
     * 一组同 id 条目各自的载荷 sha256（去重后，按出现序）。
     *
     * <p>载荷身份取 {@code UmIr.Artifact#sha256()}：它就是这一层容器的内容摘要（外层制品或内嵌 jar），
     * 现成的，不为这条判据多读一次盘。<b>用它区分「同一份库打了两遍」与「两份不同的载荷」</b>——
     * 前者是我们该去重的读法重复，后者才是制品写重了。
     */
    private static List<String> payloadHashes(List<Entry> same) {
        List<String> hashes = new ArrayList<>();
        for (Entry entry : same) {
            String sha = entry.ir().artifact().sha256();
            if (!hashes.contains(sha)) {
                hashes.add(sha);
            }
        }
        return hashes;
    }

    /**
     * 同组条目的固定顺序：先层深、再来源串，与枚举顺序无关（去重留哪一份不能靠枚举的运气）。
     *
     * <p>层深必须排在来源串前面：来源串是字符串序，{@code META-INF/jars/Ponder…} 会排在
     * {@code META-INF/jars/base…} 前面，于是一份 depth 2 的传递副本会把 depth 1 的正本挤掉。
     * 两层排序合起来正是 {@link #KEEP_RULE}。
     */
    private static List<Entry> keepOrder(List<Entry> same) {
        List<Entry> ordered = new ArrayList<>(same);
        ordered.sort(Comparator.comparingInt(Entry::depth).thenComparing(Entry::origin));
        return ordered;
    }

    /**
     * 同一 id 的重复条目只留一份，其余来源已在观测行里逐个点名。
     *
     * <p>三种同 id 形态在这里各有归宿，且都走同一个序（{@link #keepOrder}）：
     * 同 payload → 去重（读法重复）；全部内嵌且 payload 不同 → 按 {@link #KEEP_RULE} 选一份（嵌套同 id）；
     * 外层参与且 payload 不同 → 已经由 {@link #collisionRefusal} 整件拒绝，走不到这里。
     */
    private static List<Entry> dropDuplicatedPayloads(
            Map<String, List<Entry>> grouped, List<String> droppedContainers) {
        List<Entry> kept = new ArrayList<>();
        for (List<Entry> same : grouped.values()) {
            if (same.size() < 2) {
                kept.addAll(same);
                continue;
            }
            List<Entry> ordered = keepOrder(same);
            kept.add(ordered.get(0));
            // 丢掉的那几份容器要单独交出去：它们的类还在制品里，装配层建类集合时按这个集合跳过，
            // 否则同一 FQN 会有两份字节（HOST_CLASS_CONFLICT），整件制品被我们自己的读法拒掉。
            for (Entry dropped : ordered.subList(1, ordered.size())) {
                droppedContainers.add(dropped.origin());
            }
        }
        droppedContainers.sort(String::compareTo);
        return kept;
    }

    /** 按 mod id 归组，插入序即条目序（外层在前、内嵌按路径字典序），判决因此与排序无关。 */
    private static Map<String, List<Entry>> byModId(List<Entry> entries) {
        Map<String, List<Entry>> byId = new LinkedHashMap<>();
        for (Entry entry : entries) {
            byId.computeIfAbsent(entry.modId(), unused -> new ArrayList<>()).add(entry);
        }
        return byId;
    }

    /**
     * 一条内层载荷没承载下来的记录行：外层制品 + 内层路径 + 内层自己的码与理由。
     *
     * <p>为什么把内层的码抄进来：不抄就只能写「这层我们没转」，下一个人还得自己重跑一遍才知道为什么。
     * 码是<b>内层载荷的</b>判决（它自己的元数据问题、或我们对它的判断还没做到），
     * 外层制品的判决由外层自己的证据决定——两件事不许并成一个码。
     */
    private static String nestedSkipLine(
            String outerArtifact, String nestedPath, String innerCode, String innerDetail) {
        return "NESTED_JAR_UNSUPPORTED outer=" + outerArtifact + " nested=" + nestedPath
                + " innerCode=" + innerCode + " reason=内层载荷没承载下来，已跳过它继续装载外层："
                + innerDetail;
    }

    /**
     * 一次展开的不变量：外层制品名 + 转换这一层所需的三份输入。
     *
     * <p>收成一个记录而不是十一个参数：递归每下一层都要带同一份，参数表散开时「漏带一个」的表现
     * 是内层按默认适配器转、而不是报错。
     */
    private record Context(
            String outerArtifact,
            AdapterRegistry adapters,
            InstanceEvidence instance,
            ClassificationCache cache,
            Consumer<String> out) {}

    /**
     * 递归展开一层内嵌 jar：逐个处理这一层的子容器，再进到每个子容器里做同一件事。
     *
     * <p>三件事在这里各管一段，且<b>都不许升级成整件拒绝</b>：环（同一载荷在同一条链上重复）、
     * 超深（超过 {@link #MAX_MODULE_DEPTH}）、这一层自己转不过。它们是我们的策略边界或这一层的事，
     * 外层本来能跑的模组不该跟着消失——玩家看到的是「加载器拒了我的模组」。
     *
     * @param layerPath  相对外层制品的路径（外层为空串），多层用 {@code !/} 连接
     * @param depth      层深（外层 0）
     * @param chainShas  从外层到本层的载荷摘要链；「链上重复」就是环的判据
     * @param chainPaths 与 {@code chainShas} 一一对应的路径，用来写可重算的环见证
     */
    private static void expandLayer(
            SourceJar view,
            String layerPath,
            int depth,
            List<String> chainShas,
            List<String> chainPaths,
            List<Entry> entries,
            List<String> notes,
            Context context)
            throws IOException {
        for (String childName : view.nestedJars()) {
            String childPath = layerPath.isEmpty() ? childName : layerPath + "!/" + childName;
            int childDepth = depth + 1;
            SourceJar child = view.sub(childName).orElseThrow(() -> new IllegalStateException(
                    "嵌套 jar " + origin(context.outerArtifact(), childPath)
                            + " 已被枚举却取不到视图：条目在、内容不在，这是加载器的读取缺陷"));
            String payloadSha = child.sha256();
            Optional<String> cycle = cycleWitnessIfRepeated(chainShas, chainPaths, payloadSha, childPath);
            if (cycle.isPresent()) {
                // 环：这一支再展开就是无界递归。带码停下，其余层照常。
                notes.add(nestedGapCode(CODE_CYCLE) + " kind=cycle outer=" + context.outerArtifact()
                        + " depth=" + childDepth + " nested=" + childPath
                        + " payloadSha=" + payloadSha
                        + " cycle=" + cycle.get()
                        + " reason=这条展开链上已经展开过逐字节相同的载荷（sha256 相同），继续下去会无限递归："
                        + "停止这一支，其余层照常装载");
                continue;
            }
            if (childDepth > MAX_MODULE_DEPTH) {
                // 超深：带码留痕后跳过这一层，同一层的兄弟与已经展开的层都不受影响。
                notes.add(nestedGapCode(CODE_DEPTH_LIMIT) + " kind=depth-limit outer=" + context.outerArtifact()
                        + " depth=" + childDepth + " limit=" + MAX_MODULE_DEPTH
                        + " nested=" + childPath + " payloadSha=" + payloadSha
                        + " reason=这一层超过了本加载器的展开上限 " + MAX_MODULE_DEPTH
                        + " 层，已跳过它继续装载其余层");
                continue;
            }
            List<String> childShas = appended(chainShas, payloadSha);
            List<String> childPaths = appended(chainPaths, childPath);
            if (descriptorOf(child).isEmpty()) {
                // 不是模组就是随包库；但它自己内嵌的层照常展开——库的壳里也可能装着模组。
                notes.add(CapabilityGapCodes.Code.NESTED_LIBRARY_SKIPPED.code() + " "
                        + origin(context.outerArtifact(), childPath) + " depth=" + childDepth
                        + " reason=内嵌 jar 没有自己的模组描述符，是随包依赖库，不是模组");
            } else {
                Step step = convertOne(child, context.outerArtifact(), childPath, notes, context);
                if (step instanceof Step.Stop stop) {
                    // 内层载荷转不过，绝不连坐外层制品：载荷是外层模组随包带来的依赖库，
                    // 它的元数据坏（或我们对它的判断还没做到）是这一层的事，不是外层模组的缺陷——
                    // 把外层判成 MOD_DEFECT，玩家会去换一个本来没问题的 jar。
                    notes.add(nestedSkipLine(context.outerArtifact(), childPath,
                            stop.refusal().code(), stop.refusal().detail()));
                } else {
                    List<Entry> layer = ((Step.One) step).entries();
                    entries.addAll(layer);
                    notes.addAll(expandedLines(context.outerArtifact(), childPath, childDepth, payloadSha, layer));
                }
            }
            expandLayer(child, childPath, childDepth, childShas, childPaths, entries, notes, context);
        }
    }

    /**
     * 每个真正展开的层留一行 {@code nested-expanded}。
     *
     * <p>为什么按 mod id 一行、而不是按层一行：一个 Forge 描述符可以声明多个模组（{@code [[mods]]} 多表），
     * 那一层的「展开了什么」就不是一个 id 能说完的。{@code payloadSha} 让读的人能拿同一份字节复算
     * 「这一层到底是哪一个包」。
     */
    private static List<String> expandedLines(
            String outerArtifact, String layerPath, int depth, String payloadSha, List<Entry> layer) {
        List<String> lines = new ArrayList<>();
        for (Entry entry : layer) {
            lines.add("nested-expanded outer=" + outerArtifact
                    + " depth=" + depth
                    + " nested=" + layerPath
                    + " modid=" + entry.modId()
                    + " payloadSha=" + payloadSha);
        }
        return lines;
    }

    /**
     * 环判据的唯一实现：同一条展开链上出现同一份载荷即命中，并给出可重算的见证。
     *
     * <p>为什么单独成一个方法：{@code A!/B!/A} 这种形态**没法用一个真的 zip 造出来**
     * （容器里装着逐字节相同的自己，是自指的固定点，字节上不存在），所以这条判据只能靠直接调用
     * 它来钉住；写在递归体里就等于「只有无限递归那天才会被执行到」。
     */
    static Optional<String> cycleWitnessIfRepeated(
            List<String> chainShas, List<String> chainPaths, String payloadSha, String childPath) {
        int repeatedAt = chainShas.indexOf(payloadSha);
        if (repeatedAt < 0) {
            return Optional.empty();
        }
        return Optional.of(cycleWitness(chainPaths, repeatedAt, childPath));
    }

    /**
     * 环见证：从链上第一次出现的那一层，一路走到这次回指的那一层。
     *
     * <p>只写「检测到环」等于把复算的工作丢给读的人。这里给的是最小可复算路径
     * （{@code A -> A!/B -> A}），照它逐层解开就能自己看到同一份字节。
     */
    static String cycleWitness(List<String> chainPaths, int repeatedAt, String repeatedPath) {
        List<String> steps = new ArrayList<>(chainPaths.subList(repeatedAt, chainPaths.size()));
        steps.add(repeatedPath);
        return String.join(" -> ", steps);
    }

    /**
     * 环/超深专用的缺口码：登记表里有就用它，没有就退回笼统码 {@code NESTED_JAR_UNSUPPORTED}。
     *
     * <p>为什么允许退回而不是直接写专用码：登记表在 {@code failure/**}（不属本层路径），
     * 而<b>一个没登记的码会被报表当成「未登记码」</b>、从缺口里消失——那比笼统码更糟。
     * 退回时行内仍带 {@code kind=cycle|depth-limit}，两种结局今天就能分开数；专用码登记之后，
     * 同一段代码自动改用它，不必回来改这里。
     */
    static String nestedGapCode(String preferred) {
        return CapabilityGapCodes.all().contains(preferred)
                ? preferred
                : CapabilityGapCodes.Code.NESTED_JAR_UNSUPPORTED.code();
    }

    /** 链追加一节：链本身不可变（同一条链被多个兄弟分支共用，改它就是给兄弟分支伪造祖先）。 */
    private static List<String> appended(List<String> chain, String next) {
        List<String> grown = new ArrayList<>(chain);
        grown.add(next);
        return List.copyOf(grown);
    }

    /** 该视图自己的模组描述符条目；不是模组就空。 */
    private static Optional<String> descriptorOf(SourceJar jar) {
        for (String candidate :
                List.of(LoaderClaims.FABRIC_DESCRIPTOR, LoaderClaims.NEOFORGE_DESCRIPTOR, LoaderClaims.FORGE_DESCRIPTOR)) {
            if (jar.has(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** 按实质化判定选转换器，把这一层转成 IR 并包成一条清单项。 */
    private static Step convertOne(
            SourceJar jar,
            String outerArtifact,
            String innerPath,
            List<String> notes,
            Context context)
            throws IOException {
        LoaderClaims.Selection selection =
                LoaderClaims.selectWithSink(jar, context.instance(), context.cache(), context.out());
        java.util.Optional<LoadRefusal> refusal = LoaderClaims.refusalFor(jar, selection);
        if (refusal.isPresent()) {
            return new Step.Stop(refusal.get());
        }
        if (selection instanceof LoaderClaims.NotAMod notAMod) {
            // 这一层是随包库，不是模组：这一层不产出条目，说清依据后继续处理其余层。
            notes.add(CapabilityGapCodes.Code.NESTED_LIBRARY_SKIPPED.code() + " " + origin(outerArtifact, innerPath)
                    + " reason=" + notAMod.basisText());
            return new Step.One(List.of());
        }
        LoaderClaims.Chosen chosen = (LoaderClaims.Chosen) selection;
        notes.addAll(chosen.notes());
        // 格式特定的证据行由**产出它的单元**给（Forge 线的「身份分不清」那条），本类只接收。
        notes.addAll(context.adapters()
                .evidenceNotes(chosen.effectiveFormat(), jar, chosen, origin(outerArtifact, innerPath)));
        LayerOutcome outcome = converted(context.adapters().convert(chosen.effectiveFormat(), jar));
        if (outcome instanceof LayerOutcome.Rejected rejected) {
            return new Step.Stop(rejected.refusal());
        }
        List<Produced> produced = ((LayerOutcome.Mods) outcome).produced();
        String descriptorEntry = descriptorOf(jar).orElseThrow(() -> new IllegalStateException(
                "已判定为实质化的制品必须有描述符条目：" + origin(outerArtifact, innerPath)));
        String descriptorText = new String(jar.requireEntry(descriptorEntry), StandardCharsets.UTF_8);
        List<Entry> entries = new ArrayList<>();
        for (Produced one : produced) {
            UmIr.Mod ir = one.ir();
            if (ir.entrypoints().isEmpty()) {
                // metadata-only stub（Forge 的 rubidium 这类兼容 modId）：身份照常进来，但它没有代码可执行。
                // 这不是我们的缺口，也不该安静——报告里要能读到这一层为什么没有入口点。
                notes.add("制品 " + origin(outerArtifact, innerPath) + " 声明的模组 " + ir.mod().id()
                        + " 没有可执行入口（" + chosen.effectiveFormat() + " 的元数据 stub 模组，只为让其他制品看见这个 modId），"
                        + "本次按「只有身份、没有入口点」装载");
            }
            entries.add(new Entry(
                    outerArtifact, innerPath, descriptorEntry, descriptorText, chosen.effectiveFormat(), ir,
                    one.reconciliation(), one.gaps()));
        }
        return new Step.One(entries);
    }

    private static String origin(String outerArtifact, String innerPath) {
        return innerPath.isEmpty() ? outerArtifact : outerArtifact + "!/" + innerPath;
    }

    /** 单层转换的结局：要么给 IR（一个模组一份），要么给拒绝记录——拒绝不许折成空值。 */
    /** 一个内嵌模组的转换产物：IR 连同它的逐段对账与缺口（装配层要把对账一起带进 Planned，否则内嵌 mod 记成 unaccounted）。 */
    private record Produced(UmIr.Mod ir, GapLedger.Reconciliation reconciliation,
            List<dev.unimute.failure.CapabilityGap> gaps) {}

    private sealed interface LayerOutcome {

        record Mods(List<Produced> produced) implements LayerOutcome {}

        record Rejected(LoadRefusal refusal) implements LayerOutcome {}
    }

    /**
     * 三种转换结果的统一出口：成功给 IR，失败给拒绝记录。
     *
     * <p>拒绝记录不能折成空值：那是把「这一层被拒绝」静默成「这条不是模组」，装配层会以为
     * 加载集合里少的是随包库。
     */
    private static LayerOutcome converted(List<AdapterOutcome> outcomes) {
        List<Produced> produced = new ArrayList<>();
        List<LoadRefusal> refusals = new ArrayList<>();
        for (AdapterOutcome outcome : outcomes) {
            switch (outcome) {
                case AdapterOutcome.Converted converted -> produced.add(new Produced(
                        converted.ir(), converted.reconciliation(), converted.gaps()));
                case AdapterOutcome.Refused refused -> refusals.add(refused.refusal());
            }
        }
        if (!refusals.isEmpty()) {
            return new LayerOutcome.Rejected(refusals.get(0));
        }
        if (produced.isEmpty()) {
            throw new IllegalStateException("适配器对已判定为实质化的制品给不出任何结果：退回拒绝或给出 IR，不许空表");
        }
        return new LayerOutcome.Mods(List.copyOf(produced));
    }
}
