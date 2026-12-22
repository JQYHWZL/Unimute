package dev.unimute.host;

import dev.unimute.convert.AccessWidenerFile;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 生成「加宽后的编译视图」：把随加载器发布的 Forge AT 应用到原版索引 jar 上，只改访问标志，产出一份供
 * {@code build.gradle} 的 {@code compileOnly} 使用的 jar。
 *
 * <h2>它解决的是什么</h2>
 * 原版索引 jar 里有些类型的访问标志是包内可见，而 Forge 的 AT（我们原封不动捆着的那 457 条，例如
 * {@code forge-47.4.28.cfg:98} 把 {@code ParticleEngine$SpriteParticleRegistration} 放宽成 {@code public}）
 * 在**运行期**会把它们加宽。也就是说：**运行期是 public，编译面是包内可见**——源码里写不出那个类型，
 * 于是垫片要么缺一档、要么被迫用 {@code Object} 改描述符（后者会让模组按上游签名调用时仍然
 * {@code NoSuchMethodError}）。
 *
 * <p>正确做法是让**运行期与编译面消费同一份 AT、同一个函数**，而不是另写一份「加宽索引」——
 * 两份真相必然在某天分叉（L3 已经为这类事付过一次账）。
 *
 * <h2>不变式（生成时逐类校验，违反就抛）</h2>
 * <ol>
 *   <li><b>条目集合与顺序完全一致</b>：输出 jar 的条目列表与源 jar 逐个相同（副本条目按原顺序）；</li>
 *   <li><b>除访问标志外字节等价</b>：把两边的类模型里的 access 清零后重新序列化，字节必须逐字节相同——
 *       这条比「看起来一样」强：常量池、指令、注解、签名、帧，任何一项不同都会被它抓住；</li>
 *   <li><b>只放宽、不收紧</b>：每个被改的成员，新的可见性不低于原来的（AT 语义是 widening）；</li>
 *   <li>provenance：源 jar 与 AT 数据资产的 sha256 写进 {@value #PROVENANCE}，消费方可以核对。</li>
 * </ol>
 *
 * <h2>用法</h2>
 * <pre>
 * java -Dunimute.modMappings='mojmap-intermediary.tiny;srg-intermediary.tiny;mojmap-srg.tiny' \
 *      -cp … dev.unimute.host.CompileView \
 *      --source build/…/minecraft-1.20.1-intermediary.jar \
 *      --out    build/at-view/minecraft-1.20.1-intermediary-forge-widened.jar \
 *      --at     src/main/resources/dev/unimute/host/at/forge-47.4.28.cfg \
 *      --shim-source src/main/java
 * </pre>
 *
 * <p>{@code --shim-source} 决定「表里那个 IForge* 我们有吗」怎么答：本进程 classpath 看不到主输出
 * （{@code atgen} 不带它），所以还要问这棵树里的源码。不给就按 {@code src/main/java} 算，找不到即带码拒。
 *
 * <p>{@code --at} 是构建期必须给的那一项：构建用的 source set（例如 `atgen`）往往只编代码、不带
 * {@code src/main/resources}，靠 classpath 读 AT 会读到 0 条规则，于是产出与源 jar 逐字节相同——
 * 而它看起来完全正常。给了文件路径，「从哪儿读」就不再取决于打包形状。
 * 映射表也可以走 {@code --mappings}，等价于设那个系统属性（AT 的类名按 mojmap 写，必须翻到 intermediary 才能命中）。
 */
public final class CompileView {

    private static final String PROVENANCE = "META-INF/unimute-compile-view.properties";

    private CompileView() {}

    public static void main(String[] args) throws IOException {
        Path source = null;
        Path out = null;
        Path mappingsDir = null;
        Path atAsset = null;
        Path verify = null;
        List<Path> awFiles = new ArrayList<>();
        for (int index = 0; index < args.length; index++) {
            String argument = args[index];
            String value = index + 1 < args.length ? args[index + 1] : "";
            switch (argument) {
                case "--source" -> {
                    source = Path.of(value);
                    index++;
                }
                case "--aw" -> {
                    awFiles.add(Path.of(value));
                    index++;
                }
                case "--shim-source" -> {
                    shimSource = Path.of(value);
                    index++;
                }
                case "--out" -> {
                    out = Path.of(value);
                    index++;
                }
                case "--mappings" -> {
                    System.setProperty(ModByteProjection.SETTING_PROPERTY, value);
                    index++;
                }
                case "--mappings-dir" -> {
                    mappingsDir = Path.of(value);
                    index++;
                }
                case "--at" -> {
                    atAsset = Path.of(value);
                    index++;
                }
                case "--verify" -> {
                    verify = Path.of(value);
                    index++;
                }
                default -> throw new IllegalArgumentException(
                        "未知参数: " + argument
                                + "（只接受 --source / --out / --mappings / --mappings-dir / --at / --aw / --shim-source / --verify）");
            }
        }
        if (verify != null) {
            verify(verify, source, atAsset, awFiles);
            return;
        }
        if (source == null || out == null) {
            throw new IllegalArgumentException("用法: CompileView --source <原版索引 jar> --out <输出 jar>"
                    + " [--mappings <a;b;c> | --mappings-dir <目录>] [--aw <文件>.accesswidener]…；"
                    + "核对既有产物用 --verify <widened jar>");
        }
        if (System.getProperty(ModByteProjection.SETTING_PROPERTY) == null) {
            System.setProperty(ModByteProjection.SETTING_PROPERTY, mappingsFrom(mappingsDir));
        }
        Report report = generate(source, out, atAsset, awFiles);
        HostJournal.out().println("compile-view out=" + out + " entries=" + report.entries() + " classes=" + report.classes()
                + " widened=" + report.widened() + " at-innerclasses=" + report.innerEntries() + " entries"
                + " at-skips=" + report.skippedClass() + "(类)/"
                + report.skippedMember() + "(成员)" + " rules-sources=" + report.ruleSources()
                + " source.sha256=" + report.sourceSha() + " at.sha256=" + report.rulesSha()
                + " aw.declarations=" + AccessWidenerEngine.declaredCount()
                + " aw.matched=" + AccessWidenerEngine.matchedDeclarationCount()
                + " aw.inner.entries.widened=" + AccessWidenerEngine.innerEntriesWidened());
    }

    /**
     * 映射表从哪儿来：AT 文件的类名是 mojmap（{@code net.minecraft.client.particle.ParticleEngine}），
     * jar 里是 intermediary（{@code net/minecraft/class_702}），没有映射表就一条规则都命不中——
     * 产出的 jar 与源 jar 一模一样，而**它看起来完全正常**（条目数、类数都对，只有 {@code widened=0}）。
     * 所以这里缺失就带码拒，绝不静默产出「没加宽的加宽视图」。
     *
     * @param dir 显式目录（{@code --mappings-dir}）；{@code null} 时取系统属性 {@code unimute.mappingsDir}，
     *            再退到 {@code ~/.unimute/maps/derived}（用户目录下我们自己的一格；
     *            原先指向开发机的 {@code ~/.capy/work/host-jar/maps/derived}）
     */
    private static String mappingsFrom(Path dir) throws IOException {
        Path resolved = dir;
        if (resolved == null) {
            String configured = System.getProperty("unimute.mappingsDir");
            resolved = configured == null
                    ? Path.of(System.getProperty("user.home"), ".unimute", "maps", "derived")
                    : Path.of(configured);
        }
        if (!Files.isDirectory(resolved)) {
            throw new IllegalStateException(dev.unimute.failure.CapabilityGapCodes.Code.COMPILE_VIEW_MAPPINGS_ABSENT.code() + ": 映射表目录不存在 " + resolved
                    + "（AT 的类名是 mojmap、jar 里是 intermediary，没有映射表就一条规则都命不中；"
                    + "用 --mappings 或 --mappings-dir 指定）");
        }
        List<String> chosen = new ArrayList<>();
        for (String prefix : List.of("mojmap-intermediary-", "srg-intermediary-", "mojmap-srg-")) {
            List<Path> matches = new ArrayList<>();
            try (var listing = Files.list(resolved)) {
                for (Path candidate : (Iterable<Path>) listing::iterator) {
                    String name = candidate.getFileName().toString();
                    if (name.startsWith(prefix) && name.endsWith(".tiny")) {
                        matches.add(candidate);
                    }
                }
            }
            matches.sort(java.util.Comparator.comparing(Path::toString));
            if (matches.isEmpty()) {
                throw new IllegalStateException(dev.unimute.failure.CapabilityGapCodes.Code.COMPILE_VIEW_MAPPINGS_ABSENT.code() + ": " + resolved + " 里没有 " + prefix
                        + "*.tiny —— 缺这一张表，AT 里那部分规则会整批命不中");
            }
            if (matches.size() > 1) {
                throw new IllegalStateException("COMPILE_VIEW_MAPPINGS_AMBIGUOUS: " + resolved + " 里有 " + matches.size()
                        + " 份 " + prefix + "*.tiny（" + matches + "）：映射表按内容寻址，"
                        + "「取最新那一份」在这个位置没有意义，请用 --mappings 明确指定");
            }
            chosen.add(matches.get(0).toString());
        }
        return String.join(java.io.File.pathSeparator, chosen);
    }

    /**
     * 核对一份既有产物：provenance 里的源 jar 与 AT 指纹必须与**现在**这一份对得上，且它确实加宽过。
     *
     * <p>为什么需要它：{@code build.gradle} 里那份 jar 是生成物，稍有 stale 就会让源码引用到一份旧的访问标志。
     * 这里不重新生成，只回答「它是不是由当前的源与 AT 产出、有没有真的加宽」——{@code widened=0} 是
     * 「AT 一条都没命中」的直接证据，那种产物必须拒，不能被当成合格的编译视图。
     */
    private static void verify(Path jar, Path source, Path atAsset) throws IOException {
        verify(jar, source, atAsset, List.of());
    }

    /**
     * 同 {@link #verify(Path, Path, Path)}，另外核对**编译期 AW 清单**：给了 {@code --aw} 就要求产物里的
     * {@code aw.sha256} 与现在这份一致，且 {@code aw.applied>0}（与生成期的同一条判据，只是这次读的是产物自述）。
     */
    private static void verify(Path jar, Path source, Path atAsset, List<Path> awFiles) throws IOException {
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("COMPILE_VIEW_ABSENT: 找不到 " + jar);
        }
        java.util.Properties recorded = new java.util.Properties();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(PROVENANCE);
            if (entry == null) {
                throw new IllegalStateException("COMPILE_VIEW_UNPROVENANCED: " + jar + " 里没有 " + PROVENANCE
                        + "，它不是 CompileView 的产物");
            }
            try (InputStream input = zip.getInputStream(entry)) {
                recorded.load(new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
            }
        }
        String atSha = AccessTransformers.bundledFingerprint(atAsset);
        if (!atSha.equals(recorded.getProperty("at.sha256"))) {
            throw new IllegalStateException("COMPILE_VIEW_STALE: " + jar + " 的 AT 指纹是 "
                    + recorded.getProperty("at.sha256") + "，现在是 " + atSha + "——AT 资产变了，重新生成");
        }
        if (source != null) {
            String sourceSha = sha256(source);
            if (!sourceSha.equals(recorded.getProperty("source.sha256"))) {
                throw new IllegalStateException("COMPILE_VIEW_STALE: " + jar + " 的源 jar 指纹是 "
                        + recorded.getProperty("source.sha256") + "，现在是 " + sourceSha + "——源 jar 变了，重新生成");
            }
        }
        int widened = Integer.parseInt(recorded.getProperty("classes.widened", "0"));
        if (widened == 0) {
            throw new IllegalStateException("COMPILE_VIEW_UNWIDENED: " + jar + " 的 classes.widened=0，"
                    + "说明生成时 AT 一条都没命中（通常是缺映射表）——它不能当编译视图用");
        }
        if (!awFiles.isEmpty()) {
            String expected = awFingerprint(awFiles);
            String recordedAw = recorded.getProperty("aw.sha256", "none");
            if (!expected.equals(recordedAw)) {
                throw new IllegalStateException("COMPILE_VIEW_STALE: " + jar + " 的 AW 指纹是 " + recordedAw
                        + "，现在是 " + expected + "——编译期 access widener 变了，重新生成");
            }
            int awMatched = Integer.parseInt(recorded.getProperty("aw.declarations.matched", "0"));
            if (awMatched == 0) {
                throw new IllegalStateException("COMPILE_VIEW_AW_UNWIDENED: " + jar + " 的 aw.declarations.matched=0，"
                        + "给过 AW 却一条声明都没命中任何目标（declared=" + recorded.getProperty("aw.declarations", "?")
                        + "）——它不能当编译视图用");
            }
        }
        // 加宽只能是**超集**：AT 就语义而言只放宽访问位、不改成员集，补丁面只加成员、绝不减成员。
        // 少了成员的视图会让 javac 报 cannot find symbol，而那条错误看起来像「我们缺这个垫片」——
        // 于是修的人去改垫片，真正的原因（视图丢了成员）永远没人查。这条判据就是为那种情形立的。
        Optional<SupersetReport> superset = source == null
                ? Optional.empty()
                : Optional.of(requireSuperset(source, jar));
        HostJournal.out().println("compile-view verify=ok jar=" + jar + " widened=" + widened
                + " classes.checked=" + superset.map(SupersetReport::classes).orElse(-1)
                + " members.checked=" + superset.map(SupersetReport::members).orElse(-1)
                + " superset=" + (superset.isPresent() ? "yes" : "unchecked(未给 --source)")
                + " at.sha256=" + recorded.getProperty("at.sha256")
                + " source.sha256=" + recorded.getProperty("source.sha256"));
    }

    /** 核对的自证数据：比过几个类、几个成员。{@code -1} 表示没比（未给源 jar）。 */
    record SupersetReport(int classes, int members) {}

    /**
     * 加宽视图必须是源 jar 的**超集**：类条目逐个都在，且每个类的「名字+描述符」成员集一个不少。
     *
     * <p>只允许两处不同：成员的 access 位更宽（AT 的语义），以及多出成员（补丁面）。**少一个成员就是缺陷**——
     * 这条判据的读者不是生成器，是 javac：它只看得见我们给它的那份视图。
     *
     * @param source  源索引 jar
     * @param widened 加宽后的视图
     * @return 比过的类数与成员数（报告里原样打出来，0 与「没比」必须能分开）
     */
    static SupersetReport requireSuperset(Path source, Path widened) throws IOException {
        List<String> problems = new ArrayList<>();
        int classes = 0;
        int members = 0;
        try (ZipFile from = new ZipFile(source.toFile()); ZipFile to = new ZipFile(widened.toFile())) {
            java.util.Set<String> present = new java.util.LinkedHashSet<>();
            for (ZipEntry entry : java.util.Collections.list(to.entries())) {
                present.add(entry.getName());
            }
            for (ZipEntry entry : java.util.Collections.list(from.entries())) {
                String name = entry.getName();
                if (!name.endsWith(".class")) {
                    continue;
                }
                if (!present.contains(name)) {
                    problems.add("缺类条目 " + name);
                    continue;
                }
                ClassNode original = parse(from.getInputStream(entry).readAllBytes());
                ClassNode view = parse(to.getInputStream(to.getEntry(name)).readAllBytes());
                classes++;
                java.util.Set<String> viewMembers = memberKeys(view);
                for (String key : memberKeys(original)) {
                    members++;
                    if (!viewMembers.contains(key)) {
                        problems.add(name + " 少了成员 " + key);
                    }
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("COMPILE_VIEW_NARROWED: 加宽视图比源 jar 少了东西（前几条："
                    + String.join("；", problems.subList(0, Math.min(problems.size(), 5)))
                    + "，共 " + problems.size() + " 条）——AT 只放宽 access、补丁面只加成员，"
                    + "少了成员的视图会让 javac 报 cannot find symbol，而那条错误看起来像「加载器缺垫片」");
        }
        return new SupersetReport(classes, members);
    }

    /** 一个类的成员键集（{@code 名字+描述符}；字段与方法同表，同名不同描述符算两个）。 */
    private static java.util.Set<String> memberKeys(ClassNode node) {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        for (FieldNode field : node.fields) {
            keys.add("F:" + field.name + field.desc);
        }
        for (MethodNode method : node.methods) {
            keys.add("M:" + method.name + method.desc);
        }
        return keys;
    }

    /** 生成一次，返回自证数据（调用方打印；测试可以直接读）。 */
    /**
     * 生成一次。
     *
     * @param atAsset 显式 AT 文件；{@code null} 时从 classpath 资源读。构建期必须给文件——
     *                `atgen` 那个 source set 不带 resources，靠 classpath 会读到 0 条规则
     */
    static Report generate(Path source, Path out, Path atAsset) throws IOException {
        return generate(source, out, atAsset, List.of());
    }

    /**
     * 生成加宽视图，并把**编译期的 access widener** 一并落地。
     *
     * <p>为什么编译期也要这一路：上游模组（indigo/sodium 一类）靠自带 AW 放宽原版私有成员，
     * 运行期由 {@link AccessWidenerEngine} 落地、编译期却一直空着——{@code AccessWidenerEngine.apply}
     * 在 {@code CompileView} 里早就被调用（与 AT 同一条链），但那个进程里**从来没有人 install 过计划**，
     * 于是它恒是 no-op。结果是「上游能调、我们编译不过」（实例：{@code aocalc/VanillaAoHelper} 调
     * {@code class_778.method_3364}）。所以这里不是新加能力，是把一条一直空着的线接通。
     *
     * @param awFiles 编译期 AW 清单（上游原文，intermediary 命名空间）；空列表表示不启用这一路
     */
    static Report generate(Path source, Path out, Path atAsset, List<Path> awFiles) throws IOException {
        // 同一套规则的装配点：编译视图现在也装类级摘位白名单与接口注入表——运行期早就装了它们，
        // 而编译视图只装了 AT，于是 `extends class_1856`（Ingredient，原版 final）在 javac 眼里仍然编不过。
        // 两条路装的是同一批规则、走的是同一条次序（{@code ViewPatches}）。
        ClassTransforms.install();
        installStaticMemberPatches();
        installInterfaceInjection();
        // 这条事实必须印：接口注入的判据是「本进程 classpath + 本树源码」两路，路径给错时第二路恒空，
        // 而症状是「一条都没补」与「我们真没这个垫片」长得一模一样。
        HostJournal.out().println("compile-view shim-source=" + shimSource.toAbsolutePath()
                + " exists=" + Files.isDirectory(shimSource)
                + "（表里那批 IForge* 只在这一路里；atgen 的 classpath 上没有主输出）");
        int awDeclarations = installAccessWideners(awFiles);
        // 编译期需求=全量：我们的垫片要能编过，就必须看见上游补丁后的完整面（A 案）。
        // 判据与运行期同一条（demandsEntry），只是需求源换成「全部」——同一份规则、两份需求。
        dev.unimute.host.patch.UpstreamPatchLayer.install(dev.unimute.host.patch.UpstreamPatchDemand.Plan.all());
        AccessTransformers transformers = AccessTransformers.parse(List.of(), atAsset);
        // 同一份 AT 规则挂到补丁流水线上：编译视图与运行期读到的是**同一份计划**（AT 与 AW 合并后那一份），
        // 不再是「编译视图直接 apply、运行期走另一条链」。
        transformers.attach();
        if (transformers.ruleCount() == 0) {
            throw new IllegalStateException("COMPILE_VIEW_UNWIDENED: AT 表里一条规则都没落到 intermediary 名上"
                    + "（at=" + (atAsset == null ? "classpath" : atAsset) + "，映射=" 
                    + System.getProperty(ModByteProjection.SETTING_PROPERTY) + "）。"
                    + "两种成因：AT 资产没读到（classpath 上缺 resources），或映射表缺失/不匹配。"
                    + "无论哪种，产物都与源 jar 逐字节相同却被当成加宽视图——源码里照样写不出被 AT 放宽的类型");
        }
        // 指纹算一次：provenance 里写的和返回给调用方的必须是同一个值，否则两边各算一遍就成了两份判断。
        String rulesSha = AccessTransformers.bundledFingerprint(atAsset);
        String sourceSha = sha256(source);
        List<String> entryOrder = new ArrayList<>();
        int classes = 0;
        int widened = 0;
        Files.createDirectories(out.toAbsolutePath().getParent());
        try (ZipFile in = new ZipFile(source.toFile());
                ZipOutputStream result = new ZipOutputStream(Files.newOutputStream(out))) {
            Enumeration<? extends ZipEntry> entries = in.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                entryOrder.add(entry.getName());
                byte[] bytes;
                try (InputStream input = in.getInputStream(entry)) {
                    bytes = input.readAllBytes();
                }
                byte[] written = bytes;
                if (entry.getName().endsWith(".class")) {
                    classes++;
                    String internal = internalNameOf(bytes);
                    // 与运行期同一条流水线：放宽（AT ∪ AW）→ 类级摘位 → 静态成员补丁 → 接口注入。
                    // 前两步只有访问位会变（不变式逐字节校验）；后两步会**增加**成员/接口，不变式换成
                    // 「只许增，不许删」——两套视图对同一批类必须落出同一份结果。
                    byte[] accessOnly = ViewPatches.applyAccessOnly(internal, bytes);
                    requireOnlyAccessDiffers(entry.getName(), bytes, accessOnly);
                    byte[] patched = ViewPatches.apply(internal, bytes, COMPILE_VIEW_RESOLUTION);
                    requireNoMemberRemoval(entry.getName(), bytes, patched);
                    if (patched != bytes) {
                        widened++;
                        written = patched;
                    }
                }
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTime(0L);
                result.putNextEntry(copy);
                result.write(written);
                result.closeEntry();
            }
            requireAccessWidenerApplied(awFiles);
            // 时间戳也是确定性的一部分：其余条目都写了 setTime(0)，provenance 这一条也必须写，
            // 否则同一份输入两次生成的 jar 只有这一条的时间不同——sha 变了，看起来像「产物不稳定」。
            ZipEntry provenanceEntry = new ZipEntry(PROVENANCE);
            provenanceEntry.setTime(0L);
            result.putNextEntry(provenanceEntry);
            result.write(provenance(source, sourceSha, rulesSha, entryOrder.size(), classes, widened, transformers,
                            awDeclarations, awFingerprint(awFiles))
                    .getBytes(StandardCharsets.UTF_8));
            result.closeEntry();
        }
        // 接口注入这一路的自证行：分母是表里声明的接口总数。修前这一行是 `2/51`（只有 JDK 那两个命中），
        // 修后应当是 `51/51`——「编译期漏了 49 条」与「补上了」的差别只在这一个数上，不在日志的措辞里。
        HostJournal.out().println(InterfaceInjection.line("compile-view"));
        return new Report(entryOrder.size() + 1, classes, widened, transformers.innerEntriesRewritten(),
                transformers.skippedClassRules(),
                transformers.skippedMemberRules(), transformers.summary(), sourceSha, rulesSha);
    }

    /** 一份自证数据的形状（{@code entries} 含 provenance 文件本身）。 */
    record Report(int entries, int classes, int widened, int innerEntries, int skippedClass, int skippedMember,
            String ruleSources, String sourceSha, String rulesSha) {}

    /**
     * 把编译期 AW 清单装进 {@link AccessWidenerEngine}，返回声明条数。
     *
     * <p>{@code --aw} 没给时**装一份空计划**（而不是保留上一次的）：同一个 JVM 里它的 plan 是静态的，
     * 不显式清空就会出现「上一次生成用过 AW、这一次没用却仍然放宽」——那种历史依赖只会在用例之间显形。
     *
     * <p>文件不存在与「没给这个参数」是两件事：后者按不启用处理，前者必须拒（给了一个不存在的路径，
     * 静默当成没给会让调用方以为放宽已经生效）。
     */
    static int installAccessWideners(List<Path> awFiles) throws IOException {
        AccessWidenerEngine.reset();
        if (awFiles.isEmpty()) {
            AccessWidenerEngine.install(List.of());
            return 0;
        }
        List<UmIr.AccessWidener> wideners = new ArrayList<>();
        int declarations = 0;
        for (Path file : awFiles) {
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException("COMPILE_VIEW_AW_ABSENT: 找不到 access widener 文件 " + file);
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            AccessWidenerFile.Outcome parsed = AccessWidenerFile.parse(file.getFileName().toString(), text);
            if (parsed instanceof AccessWidenerFile.Outcome.Refused refused) {
                throw new IllegalStateException("COMPILE_VIEW_AW_INVALID: " + file + " 第 " + refused.line()
                        + " 行不可解析：" + refused.detail());
            }
            AccessWidenerFile.Outcome.Parsed ok = (AccessWidenerFile.Outcome.Parsed) parsed;
            declarations += ok.declarations().size();
            wideners.add(new UmIr.AccessWidener(
                    file.getFileName().toString(),
                    new UmIr.Origin(
                            "compile-view", file.toAbsolutePath().toString(), file.getFileName() + "#declarations"),
                    ok.declarations()));
        }
        AccessWidenerEngine.install(wideners);
        return declarations;
    }

    /**
     * 编译视图的「这个类型我们有吗」：两条来源，缺一条就会把**存在**报成**没有**。
     *
     * <p><b>为什么不能只用 classpath</b>：编译视图由 `atgen` 那个 source set 跑（见 {@code build.gradle}），
     * 它的 runtimeClasspath 里**没有本工程主输出**——也就是没有 {@code src/main/java/net/**} 下那批垫片。
     * 于是「我们有 {@code IForgeLivingEntity}」被 {@code getResource(...) == null} 判成「我们没实现它」，
     * 表里 51 个接口有 49 个在**编译期**被跳过（运行期用 {@code HostClassLoader#definable} 问自己的字节，
     * 同一个类却能注入）——同一个宿主类在两种视图里落出不同的 {@code interfaces} 集合。
     *
     * <p><b>为什么不能换成「一律 true」</b>：表里点名的接口如果我们真的没有，把它写进 {@code interfaces}
     * 会让 javac 直接编不过——那是把一个「少一个垫片」的缺口变成本次构建失败。
     *
     * <p><b>为什么问源码而不是问编译产物</b>：主输出依赖编译视图（{@code compileJava} dependsOn
     * {@code widenCompileView}），编译视图再依赖主输出就成了环。而「我们到底有没有这个垫片」在构建期
     * 恰好有一个不环的答案：**这批源码就在本棵树里**。判据落到「源码定义了这个类型」上，与 javac 编我们
     * 垫片时看到的是同一份输入，所以两者不会各说一套。
     *
     * <p>回答的仍然是「我们有没有」，不是「这一行我们想不想补」：取不到就不补，并逐行留一条带码的事实
     * （{@code InterfaceInjection} 打 {@code reason=interface-shim-absent}）。
     */
    private static final ViewPatches.Resolution COMPILE_VIEW_RESOLUTION = new ViewPatches.Resolution() {
        @Override
        public boolean resolvable(String internalName) {
            return classPresent(internalName);
        }

        @Override
        public boolean resolvableInterface(String internalName) {
            return suppliesInCompileView(internalName);
        }

        @Override
        public boolean strictSuperReplacement() {
            return false;
        }
    };

    /**
     * 本视图里这个类型取不取得：**本进程 classpath**（JDK 与依赖 jar）或**本树源码**（我们自己的垫片）。
     *
     * <p>两条都要问，因为它们各自覆盖对方看不见的那一半：{@code java/util/function/Supplier}（表里第 13 行）
     * 只有 classpath 上有；{@code net/minecraftforge/**} 那批只有源码里有。
     */
    static boolean suppliesInCompileView(String internalName) {
        return classPresent(internalName) || sourceDefines(internalName);
    }

    /** 我们的 classpath 上有没有这个类：问资源而不是 `Class.forName`，免得把「没有」写成一次异常兜底。 */
    private static boolean classPresent(String internalName) {
        return CompileView.class.getClassLoader().getResource(internalName + ".class") != null;
    }

    /**
     * 这份源码树里定义了这个类型吗：{@code <shim-source>/<内部名>.java} 在不在。
     *
     * <p>嵌套类（内部名里带 {@code $}）落在外层那个文件里——表里目前没有嵌套接口，但判据不能靠这个巧合。
     * 源码根不存在时**带码抛**，不退回「只看 classpath」：那正好是本方法要修的那个静默形态。
     */
    static boolean sourceDefines(String internalName) {
        Path root = shimSource;
        if (root == null || !Files.isDirectory(root)) {
            // 与 COMPILE_VIEW_AW_ABSENT / COMPILE_VIEW_NARROWED 同族：构建期用法错误，不进面向模组的缺口码表。
            throw new IllegalStateException("COMPILE_VIEW_SHIM_SOURCE_ABSENT"
                            + ": 找不到垫片源码根 " + (root == null ? "(未指定)" : root.toAbsolutePath())
                            + "——编译视图靠它回答「表里这个接口我们有吗」。缺了它就只能靠本进程 classpath，"
                            + "而 atgen 的 classpath 上没有主输出，于是全部接口注入会在编译期被静默跳过"
                            + "（运行期照样注入，两套视图从此不一致）。用 --shim-source 指定，默认 src/main/java");
        }
        int nested = internalName.indexOf('$');
        String outer = nested < 0 ? internalName : internalName.substring(0, nested);
        return Files.isRegularFile(root.resolve(outer + ".java"));
    }

    /** 垫片源码根：默认 {@code src/main/java}（构建脚本以 {@code --shim-source} 显式给出同一份）。 */
    private static volatile Path shimSource = Path.of("src", "main", "java");

    /** 测试与 {@code main} 用：换一份源码根（不换就一直是仓库布局）。 */
    static void shimSource(Path root) {
        shimSource = root;
    }

    static Path shimSource() {
        return shimSource;
    }

    /**
     * 装**静态成员补丁**：运行期在 {@code HostPatches.install} 里装，编译视图此前没装过。
     *
     * <p>后果与接口注入那条一模一样：模组与我们的垫片调的是原版类上的补丁成员（{@code ItemStack#getCapability}、
     * {@code BlockEntity#getCapability} 这类），而编译视图里那些成员**根本不存在**，于是「垫片里写一句真实现」
     * 会在编译期就编不过——只有运行期做得到。两套视图对同一批类必须落出同一份成员集合。
     *
     * <p><b>判据与运行期共用同一份</b>：同一张 {@code ForgeVanillaPatchTable}、同一个 {@code ForgePatchMembers}、
     * 同一个 {@code StaticMemberPatch.install}。唯一差别是「需求」：运行期按本次制品真正引用的成员过滤，
     * 编译视图按**全量**（与上面 {@code UpstreamPatchLayer} 的 {@code Plan.all()} 同一条理由——垫片要能编过，
     * 就得看见上游补丁后的完整面）。这里不另写一份「哪些成员要长上去」。
     *
     * <p>donor 产物不在时**带码抛**：静默少一档正是这条修复要消灭的形态（`COMPILE_VIEW_PATCH_DONORS_ABSENT`）。
     */
    static void installStaticMemberPatches() {
        if (!dev.unimute.host.patch.ForgePatchMembers.donorsBundled()) {
            throw new IllegalStateException("COMPILE_VIEW_PATCH_DONORS_ABSENT: 编译视图的 classpath 上没有 "
                    + dev.unimute.host.patch.ForgePatchMembers.DONOR_PROVENANCE
                    + "（补丁 donor 产物）。缺了它，原版类上的那些补丁成员一个都不会长出来，"
                    + "而编译视图看起来完全正常——垫片里写一句「取 ItemStack 的能力」就编不过。"
                    + "构建脚本要把 libs/patch-donors 下的 donor jar 挂到 atgen 的 classpath 上");
        }
        StaticMemberPatch.install(List.of(new dev.unimute.host.patch.ForgePatchMembers(
                dev.unimute.host.patch.ForgePatchMembers.bundledDonors(), null)));
        HostJournal.out().println("compile-view static-member-patch targets=" + StaticMemberPatch.targetCount()
                + " table-rows=" + dev.unimute.inject.patch.ForgeVanillaPatchTable.entries().size()
                + " demand=all（与运行期同一张表、同一个 ForgePatchMembers；运行期按制品引用过滤，编译期全量）");
    }

    /**
     * 装接口注入表：运行期在装配点装它，编译视图此前一条也没有——于是「实现/继承原版类的垫片要拿到
     * Forge 补的接口」只能靠运行期，编译期编不过。表不在时**带码抛**：编译视图是构建期产物，缺数据
     * 必须看得见，但它不该以「静默少一档」的形式过去。
     */
    private static void installInterfaceInjection() {
        try {
            InterfaceInjection.installForStartup(java.util.Optional.empty());
        } catch (IOException missing) {
            // 编译视图是构建期产物：表读不到就**必须停下**。少装一条规则不会让构建失败，只会让某一类垫片
            // 在 javac 眼里仍然编不过——那正是「编译期与运行期两套视图」最初的病。带码抛出，别静默少一档。
            throw new IllegalStateException(
                    "COMPILE_VIEW_INTERFACE_TABLE_ABSENT: 读不到接口注入表（" + missing.getMessage() + "）。"
                            + "编译视图不补接口会让「实现原版类 + 拿 Forge 补的接口」的垫片编不过，"
                            + "而产物看起来完全正常；表随加载器发布，缺它就是 classpath 上少了 resources",
                    missing);
        }
    }

    /**
     * 不变式：补丁只许**增加**成员与接口，不许删、不许改描述符。
     *
     * <p>为什么不能沿用「除访问位外逐字节相同」：静态成员补丁与接口注入的意义就是加东西，
     * 拿只许改访问位那把尺去量它们必然红。但「加了什么」必须可复核，所以这里逐项比对
     * （字段名+描述符、方法名+描述符、接口名），只允许后者是前者的超集。
     */
    private static void requireNoMemberRemoval(String entry, byte[] before, byte[] after) {
        if (before == after) {
            return;
        }
        java.util.Set<String> earlier = membersOf(before);
        java.util.Set<String> later = membersOf(after);
        if (!later.containsAll(earlier)) {
            java.util.Set<String> lost = new java.util.TreeSet<>(earlier);
            lost.removeAll(later);
            throw new IllegalStateException("COMPILE_VIEW_MEMBERS_LOST: " + entry
                    + " 补丁之后少了 " + lost.size() + " 个成员：" + lost
                    + "。补丁只许增加成员与接口；少了一个说明原版成员被改没了");
        }
    }

    /** 一个类的成员与接口（名字+描述符）；用来做「只许增」的比对。 */
    private static java.util.Set<String> membersOf(byte[] bytes) {
        java.util.Set<String> members = new java.util.TreeSet<>();
        org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(bytes);
        // 接口逐个入集合，不把整张表折成一个元素：折成一个时「加了一个接口」会让那个元素整个变样，
        // 于是「只许增」被读成「少了一个成员」——CI 上 `class_3917` 就是这么红的第一版。
        for (String implemented : reader.getInterfaces()) {
            members.add("interface:" + implemented);
        }
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.FieldVisitor visitField(
                    int access, String name, String descriptor, String signature, Object value) {
                members.add("field:" + name + descriptor);
                return null;
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                members.add("method:" + name + descriptor);
                return null;
            }
        }, 0);
        return members;
    }

    /** 清单指纹：多份按 {@code ;} 连接；没给时写 {@code none}（「没给」与「给了一份空清单」不同）。 */
    private static String awFingerprint(List<Path> awFiles) throws IOException {
        if (awFiles.isEmpty()) {
            return "none";
        }
        List<String> parts = new ArrayList<>();
        for (Path file : awFiles) {
            parts.add(sha256(file));
        }
        return String.join(";", parts);
    }

    /**
     * 给了 AW 却一条访问位都没放宽就拒——与 AT 的 {@code widened=0} 同形。
     *
     * <p>那种产物看起来完全正常（条目数、类数都对），只有 javac 在垫片里碰到那个成员时才报
     * 「private 访问控制」；而读到的人会以为我们缺垫片。三种成因各写一句，读日志的人不用猜：
     * 类不在这份源 jar 里 / 成员名或描述符与字节对不上 / 清单命名空间不是 intermediary。
     */
    private static void requireAccessWidenerApplied(List<Path> awFiles) {
        if (awFiles.isEmpty() || AccessWidenerEngine.matchedDeclarationCount() > 0) {
            return;
        }
        throw new IllegalStateException("COMPILE_VIEW_AW_UNWIDENED: 给了 " + awFiles.size() + " 份 access widener，"
                + "但一条声明都没命中任何目标（declared=" + AccessWidenerEngine.declaredCount()
                + " matched=0 reached.classes=" + AccessWidenerEngine.reachedCount() + "）。"
                + "三种成因：清单里的类不在这份源 jar 里、成员名/描述符与字节对不上、清单命名空间不是 intermediary");
    }

    private static String provenance(Path source, String sourceSha, String rulesSha, int entries, int classes,
            int widened, AccessTransformers transformers, int awDeclarations, String awSha) {
        return String.join("\n",
                "# 加宽后的编译视图（生成物，不入库）",
                "generator=dev.unimute.host.CompileView",
                "invariant=entries-identical;access-only-differs",
                "source.jar=" + source.getFileName(),
                "source.sha256=" + sourceSha,
                "at.sha256=" + rulesSha,
                "at.sources=" + transformers.summary(),
                // 编译期 AW：与 AT 并列的另一路输入。三格单位不同，分开写**并且**各自带单位名——
                // 挨着打印的两个数读者一定会相减，所以「声明条数」与「改了的位置数」不许看起来像同一种计数。
                "aw.sha256=" + awSha,
                "aw.declarations=" + awDeclarations,
                "aw.declarations.matched=" + AccessWidenerEngine.matchedDeclarationCount(),
                "aw.declarations.changed=" + AccessWidenerEngine.changedDeclarationCount(),
                "aw.members.widened=" + AccessWidenerEngine.appliedCount(),
                "aw.inner.entries.widened=" + AccessWidenerEngine.innerEntriesWidened(),
                "aw.classes.reached=" + AccessWidenerEngine.reachedCount(),
                "entries=" + entries,
                "classes=" + classes,
                "classes.widened=" + widened,
                "at.innerclasses=" + transformers.innerEntriesRewritten(),
                "") + "\n";
    }

    private static String internalNameOf(byte[] bytes) {
        return new ClassReader(bytes).getClassName();
    }

    /**
     * 不变式 2 与 3：除访问标志外逐字节等价；且每一次改动都是**放宽**。
     *
     * <p>为什么要求「逐字节等价」而不是「看起来一样」：这个产物会被 javac 当真相读，
     * 一旦哪次 AT 改写顺手动了常量池或指令（例如将来有人给 {@link AccessTransformers#apply} 加了
     * {@code COMPUTE_FRAMES}），那编译面与运行期就不再是同一份字节，而症状是「编译过了、运行期 NoSuchMethodError」。
     */
    private static void requireOnlyAccessDiffers(String entry, byte[] before, byte[] after) {
        if (before == after) {
            return;
        }
        ClassNode original = parse(before);
        ClassNode changed = parse(after);
        // Arrays.equals，不是 byte[].equals：后者比的是数组身份，任何一份字节都会判「不等」，
        // 于是这条不变式会永远报错——「判据恒假」与「判据恒真」一样，等于没有判据。
        if (!java.util.Arrays.equals(canonical(original), canonical(changed))) {
            throw new IllegalStateException("AT 改动了访问标志之外的东西: " + entry
                    + "（不变式：只许改 access；内容包括类头、成员表、签名、指令、注解）");
        }
        requireNotNarrowed(entry, original, changed);
    }

    private static void requireNotNarrowed(String entry, ClassNode before, ClassNode after) {
        requireNotNarrowed(entry, "类", before.access, after.access);
        for (int index = 0; index < before.fields.size(); index++) {
            FieldNode left = before.fields.get(index);
            FieldNode right = after.fields.get(index);
            requireNotNarrowed(entry, "字段 " + left.name, left.access, right.access);
        }
        for (int index = 0; index < before.methods.size(); index++) {
            MethodNode left = before.methods.get(index);
            MethodNode right = after.methods.get(index);
            requireNotNarrowed(entry, "方法 " + left.name, left.access, right.access);
        }
        for (int index = 0; index < before.innerClasses.size(); index++) {
            InnerClassNode left = before.innerClasses.get(index);
            InnerClassNode right = after.innerClasses.get(index);
            requireNotNarrowed(entry, "内层条目 " + left.name, left.access, right.access);
        }
    }

    private static void requireNotNarrowed(String entry, String what, int before, int after) {
        int beforeRank = visibilityRank(before);
        int afterRank = visibilityRank(after);
        if (afterRank < beforeRank) {
            throw new IllegalStateException("AT 收窄了可见性: " + entry + " 的 " + what
                    + "（" + beforeRank + " → " + afterRank + "）；AT 的语义是 widening，收紧会让运行期多出 IllegalAccessError");
        }
    }

    private static int visibilityRank(int access) {
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return 3;
        }
        if ((access & Opcodes.ACC_PROTECTED) != 0) {
            return 2;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return 1;
        }
        return 0;
    }

    /**
     * 类模型 → 去掉访问标志后的规范字节（用于「只有 access 不同」的判定）。
     *
     * <p>{@code innerClasses} 的 access 也要清零：嵌套类的可见性在 {@code InnerClasses} 条目里另有一份，
     * AT 放宽它同样是「只改 access」。漏掉这一处，正确的 AT 会被判成「改了访问标志之外的东西」。
     */
    private static byte[] canonical(ClassNode node) {
        for (FieldNode field : node.fields) {
            field.access = 0;
        }
        for (MethodNode method : node.methods) {
            method.access = 0;
        }
        for (InnerClassNode inner : node.innerClasses) {
            inner.access = 0;
        }
        node.access = 0;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode parse(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    static String sha256(Path path) throws IOException {
        MessageDigest digest = digest();
        try (InputStream input = new DigestInputStream(Files.newInputStream(path), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return hex(digest.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：加宽编译视图的 provenance 无法生成", absent);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16)).append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }
}
