package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.host.LoaderPipeline;
import dev.unimute.preflight.InjectionTargetRegistry;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 真宿主索引端到端：Minecraft 1.20.1 客户端 jar 按两套真实映射投影成索引，再让真实模组制品走完整生产入口。
 *
 * <h2>输入与去向</h2>
 *
 * <p>输入全部是 <b>CI 一定有的那几件</b>，由 {@link dev.unimute.host.RealHostInputs} 一处定位：
 * 客户端 jar 与 Mojang 映射取 {@code scripts/fetch-mojang-inputs.sh} 落到
 * {@code build/mojang-inputs/artifacts/1.20.1/} 的 {@code client.jar} 与 {@code client-mappings.txt}
 * （CI 的 build 作业在 {@code Test} 之前就跑它），intermediary 表取随仓的
 * {@code libs/maps/official-mojmap-intermediary-d725f882.tiny}，语料取 {@code mc-inputs} 导出的
 * {@code UNIMUTE_MC_CORPUS_1_20_1}。两份索引由 {@code HostIndexJarBuilder} 就地生成到
 * {@code build/test-host-index/}（按输入内容寻址）。
 *
 * <p><b>任何一个输入缺失，这条用例红</b>并报出缺的是哪一件、怎么产。此前这里写的是
 * {@code Assumptions.assumeTrue}：注释说「红着报未验」，行为却是跳过——注释与行为相反，
 * 于是「没跑」和「验过了」在报表上是同一个数（T-01）。现在注释与行为一致：缺输入 = FAILED。
 *
 * <h2>为什么两个命名空间各一份索引</h2>
 *
 * <p>NeoForge 制品（Jade / balm / curios）用 mojmap 名，Fabric 制品（ferritecore）用 intermediary 名。
 * 客户端 jar 里有 13 个类 intermediary 不给对照（例如 {@code com.mojang.blaze3d.systems.RenderSystem}），
 * 它们的类名两套命名空间相同而方法名不同，所以 {@link #unmappedClassesAreWhyOneIndexServesOneNamespace()} 直接断言
 * 这件事，防止有人把它们合成一个 jar。
 *
 * <h2>判据</h2>
 *
 * <p>「宿主里没有这个类」这类拒绝只允许落在<b>非 vanilla 命名空间</b>的类上：那些类由 NeoForge/别的模组提供，
 * 不在本机的客户端 jar 里，属于真实缺失。任何 {@code net.minecraft.*} 或 {@code net.minecraft.class_*} 的
 * 类仍然解析不到，就是索引没建对。
 */
class RealHostIndexTest {

    /**
     * 1.20.1 真实语料目录（{@code mc-inputs} 导出的 {@code UNIMUTE_MC_CORPUS_1_20_1}，缺就红）。
     *
     * <p>这道门要证明的是「真宿主索引把 vanilla 类的类缺失清零」，所以语料**必须**是和索引同版本的
     * 1.20.1 制品；拿 1.21 的料去核 1.20.1 的索引证明不了它。清单与哈希见 docs/real-mod-corpus.md。
     * 按文件名递归找（{@code fetch-mc-corpus.sh} 落盘是 {@code <into>/<group>/<文件名>}）。
     */
    private static final String MOJMAP = "mojmap";
    private static final String INTERMEDIARY = "intermediary";

    private static final String FABRIC_MOD = "lithium-fabric-mc1.20.1-0.11.4.jar";
    private static final String JADE = "Jade-1.20.1-Forge-11.13.3.jar";
    private static final String BALM = "balm-forge-1.20.1-7.3.44.jar";
    private static final String CURIOS = "curios-forge-5.14.1+1.20.1.jar";
    private static final String STUB_HOST_ENTRY = "net/minecraft/client/MinecraftClient.class";
    private static final String CLASS_UNRESOLVED = "MIXIN_TARGET_CLASS_UNRESOLVED";

    /** 解析不到的两档：确实没有 / 我们没看见。对「索引上线前后」是同一件事，两条都要数。 */
    private static final Set<String> UNRESOLVED_CODES =
            Set.of(CLASS_UNRESOLVED, "MIXIN_TARGET_COVERAGE_UNPROVEN");

    @Test
    void realClientJarIsIndexedInBothNamespaces() throws IOException {
        requireInputs();
        Map<String, HostIndexJarBuilder.Projection> projections = projectBoth();

        HostIndexJarBuilder.Projection mojmap = projections.get(MOJMAP);
        HostIndexJarBuilder.Projection intermediary = projections.get(INTERMEDIARY);
        assertEquals(mojmap.sourceClasses(), intermediary.sourceClasses(), "两套命名空间索引的是同一个客户端 jar");
        assertTrue(mojmap.sourceClasses() > 7000, "1.20.1 客户端 jar 的类数应在七千以上，实际 " + mojmap.sourceClasses());
        assertEquals(7436, mojmap.mappedClasses(), "mojmap 对照覆盖客户端 jar 的每一个类");

        HostClassIndex mojmapIndex = HostClassIndex.ofJar(mojmap.jar());
        HostClassIndex intermediaryIndex = HostClassIndex.ofJar(intermediary.jar());

        HostClassIndex.ClassFacts furnace = mojmapIndex
                .facts("net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity")
                .orElseThrow(() -> new AssertionError("mojmap 索引里必须有真实熔炉方块实体类"));
        assertEquals(
                "net.minecraft.world.level.block.entity.BaseContainerBlockEntity",
                furnace.superClassName().orElseThrow(),
                "父类来自字节码 superName，不是映射表猜的");
        assertTrue(
                furnace.methods().contains("getBurnDuration(Lnet/minecraft/world/item/ItemStack;)I"),
                "方法表必须来自 1.20.1 字节码（Jade 的 getCookingProgress 是 1.21.1 才有的成员，见 docs/host-index.md 边界）");

        HostClassIndex.ClassFacts chunkMap = mojmapIndex
                .facts("net.minecraft.server.level.ChunkMap")
                .orElseThrow(() -> new AssertionError("mojmap 索引里必须有真实 ChunkMap"));
        assertTrue(chunkMap.methods().contains("tick()V"), "balm 的目标类必须是真实类且方法表来自字节码");

        HostClassIndex.ClassFacts intermediaryShape =
                intermediaryIndex.facts("net.minecraft.class_245").orElseThrow();
        assertFalse(
                intermediaryShape.methods().isEmpty(),
                "ferritecore 的 class_245 目标必须在 intermediary 索引里带方法表");
        assertEquals("net.minecraft.class_265", intermediaryShape.superClassName().orElseThrow());

        System.out.println("host-index source.classes=" + mojmap.sourceClasses()
                + " mojmap=" + mojmap.mappedClasses()
                + " intermediary=" + intermediary.mappedClasses()
                + " sha256(mojmap)=" + mojmap.sha256()
                + " sha256(intermediary)=" + intermediary.sha256());
    }

    @Test
    void unmappedClassesAreWhyOneIndexServesOneNamespace() throws IOException {
        requireInputs();
        Map<String, HostIndexJarBuilder.Projection> projections = projectBoth();
        HostClassIndex mojmap = HostClassIndex.ofJar(projections.get(MOJMAP).jar());
        HostClassIndex intermediary = HostClassIndex.ofJar(projections.get(INTERMEDIARY).jar());

        String renderSystem = "com.mojang.blaze3d.systems.RenderSystem";
        Optional<HostClassIndex.ClassFacts> mojmapFacts = mojmap.facts(renderSystem);
        Optional<HostClassIndex.ClassFacts> intermediaryFacts = intermediary.facts(renderSystem);
        assertTrue(mojmapFacts.isPresent(), "mojmap 索引必须包含 " + renderSystem);
        assertTrue(intermediaryFacts.isPresent(), "intermediary 索引保留未映射类的原名，同样包含 " + renderSystem);
        assertNotEquals(
                mojmapFacts.orElseThrow().methods(),
                intermediaryFacts.orElseThrow().methods(),
                "同一个类在两个命名空间里的方法名与描述符不同：合并成一份索引只能靠编造，不能靠合并");
    }

    @Test
    void realHostIndexClearsClassUnresolvedForRealArtifacts(@TempDir Path directory) throws IOException {
        requireInputs();
        Map<String, HostIndexJarBuilder.Projection> projections = projectBoth();
        Path stubHost = stubHostJar(directory.resolve("stub"));

        Map<String, String> before = new TreeMap<>();
        Map<String, String> after = new TreeMap<>();
        Map<String, Integer> classGapsBefore = new TreeMap<>();
        Map<String, Integer> vanillaClassGapsAfter = new TreeMap<>();
        List<String> vanillaClassGaps = new ArrayList<>();
        List<String> providerClassGaps = new ArrayList<>();
        List<String> beforeTargets = new ArrayList<>();
        Map<String, Map<String, Integer>> codesBefore = new TreeMap<>();
        Map<String, Map<String, Integer>> codesAfter = new TreeMap<>();
        for (Map.Entry<String, Path> artifact : artifacts().entrySet()) {
            String name = artifact.getKey();
            Path realHost = projections.get(namespaceOf(name)).jar();
            LoaderPipeline.Verdict beforeVerdict = LoaderPipeline.loadAgainstHostJar(List.of(artifact.getValue()), stubHost);
            LoaderPipeline.Verdict afterVerdict = LoaderPipeline.loadAgainstHostJar(List.of(artifact.getValue()), realHost);
            before.put(name, describe(beforeVerdict));
            after.put(name, describe(afterVerdict));

            List<Gap> gapsBefore = gaps(artifact.getValue(), stubHost);
            classGapsBefore.put(name, gapsBefore.size());
            codesBefore.put(name, histogram(gapsBefore));
            beforeTargets.addAll(targetsOf(artifact.getValue()));
            List<Gap> gapsAfter = gaps(artifact.getValue(), realHost);
            codesAfter.put(name, histogram(gapsAfter));
            int vanillaAfter = 0;
            for (Gap gap : gapsAfter) {
                if (isVanilla(classOf(gap.subject()))) {
                    vanillaAfter++;
                    vanillaClassGaps.add(name + " → " + gap.code() + " " + gap.subject());
                } else {
                    providerClassGaps.add(gap.subject() + " [" + gap.code() + "]");
                }
            }
            vanillaClassGapsAfter.put(name, vanillaAfter);
            System.out.println("[host-index] " + name + " 改前: " + before.get(name) + " 解析不到=" + gapsBefore.size()
                    + " 码=" + codesBefore.get(name));
            System.out.println("[host-index] " + name + " 改后: " + after.get(name) + " 解析不到=" + gapsAfter.size()
                    + " 码=" + codesAfter.get(name) + " vanilla 未解析=" + vanillaAfter);
        }

        assertTrue(
                beforeTargets.stream().anyMatch(target -> isVanilla(classOf(target))),
                "改前证据: 语料里至少要有制品把目标打在 vanilla 类上，"
                        + "否则这条用例证明不了「真宿主索引把 vanilla 类的类缺失清零」；实际 " + beforeTargets);
        // 改前证据不钉在某一件制品上：语料里只要**有一个目标在空虚野下解析不到**，「真索引把它清零」
        // 这句话就有内容。此前写的是「Jade 改前至少 1 条」——那是旧判据下一次实测值，判据变了
        // （解析不到现在分 CLASS_UNRESOLVED / COVERAGE_UNPROVEN 两档）之后它就只反映当天的形态。
        assertTrue(
                classGapsBefore.values().stream().anyMatch(count -> count > 0),
                "改前证据: 空虚野下必须至少有一个目标解析不到，否则「两种宿主同一答案」，这条用例等于空话。"
                        + "实际 " + classGapsBefore + " 码=" + codesBefore);
        // 两档分开断言，因为它们的归因不同、修法不同：
        //   ① CLASS_UNRESOLVED：我们看全了、确实没有。真索引下 vanilla 类一定在，出现即「索引或查找写错了」；
        //   ② COVERAGE_UNPROVEN：我们自己没看见。真索引下它仍然出现，说明**成员表覆盖**没到那个成员
        //     （或视野证据没接线），是我方的债——与模组无关，不许写成模组缺陷。
        List<String> vanillaClassUnresolved = vanillaClassGaps.stream()
                .filter(gap -> gap.contains(CLASS_UNRESOLVED))
                .toList();
        List<String> vanillaCoverageUnproven = vanillaClassGaps.stream()
                .filter(gap -> gap.contains("MIXIN_TARGET_COVERAGE_UNPROVEN"))
                .toList();
        assertEquals(List.of(), vanillaClassUnresolved, "真宿主索引上线后，vanilla 类不许再「宿主里没有这个类」："
                + "vanilla 类一定在客户端 jar 里，判成不存在只可能是索引或查找写错了");
        assertEquals(
                List.of(),
                vanillaCoverageUnproven,
                "真索引下仍有 vanilla 目标「我们没看见」（MIXIN_TARGET_COVERAGE_UNPROVEN）：这一档归**我方**"
                        + "（官方→intermediary 成员表没覆盖到这些成员，或 fromHostJar 没接视野证据），不是模组缺陷。"
                        + "四件都是能在上游正常运行的制品，所以「成员不存在」在这里不成立。条数="
                        + vanillaCoverageUnproven.size() + " " + vanillaCoverageUnproven);
        assertTrue(
                providerClassGaps.stream().allMatch(gap -> isOutsideClientJar(classOf(gap))),
                "索引之后剩下的未解析目标只能是客户端 jar 以外的类（modloader 垫片或模组自身的类，属真实缺失），实际 "
                        + providerClassGaps);
        // 「判决文本必须改变」这条已撤，理由写在这里而不是留在报告里：今天四件在两种宿主下都是
        // PLANNED slots=0（注入点还没进计划），判决文本的变化不再能证明这个性质。证据换成了上面两条——
        // 改前至少有一条解析不到、改后 vanilla 归零。这不是放宽：它更贴近用例名说的那件事。
    }

    /**
     * 输入缺席不许变成「模组的问题」：**空虚野与真索引都跑一遍，记到模组头上的码只许减少、不许新增。**
     *
     * <h2>这一条治的是什么</h2>
     *
     * <p>本仓最贵的一类误判不是「我们没做到」，而是「我们没做到」被写成「模组写错了」——玩家会去
     * 删模组、去骂作者，而真正缺的是我们的输入（索引没建、库没并、表没给）。这类形态反复出现过：
     * {@code classCoverage} 没有产出点导致归因分支永假、{@code shim.face} 恒 {@code absent} 导致
     * 「垫片里确实没有」说不出口、以及 T-01 这一整族「输入不存在于 CI，于是跳过」。
     *
     * <h2>判据（两条，都不依赖具体数值）</h2>
     *
     * <ol>
     *   <li><b>不变式</b>：同一件制品，在「宿主里什么 vanilla 类都没有」时被记到模组头上的码集合，
     *       必须是「真索引」下那个集合的<b>子集</b>。多出来一条，就是「我们的视野越窄、越怪模组」；</li>
     *   <li><b>覆盖面相关的两个码</b>（{@code MIXIN_TARGET_CLASS_UNRESOLVED} /
     *       {@code MIXIN_TARGET_MEMBER_UNRESOLVED}）在空虚野下<b>不许</b>归到 {@code MOD_DEFECT}：
     *       这两个码的归因取决于「我们有没有正面证据说明视野完整」，空虚野下我们没有任何凭据。</li>
     * </ol>
     *
     * <p>数值不钉死：这条用例断言的是关系（子集、归因方向），不是某一件制品今天有几条码——
     * 钉死条数会让它在能力推进时莫名其妙地红，那时人会去改数字，而不是去看归因。
     */
    @Test
    void anEmptyHostIndexNeverChargesTheMod(@TempDir Path directory) throws IOException {
        requireInputs();
        Map<String, HostIndexJarBuilder.Projection> projections = projectBoth();
        Path emptyHost = stubHostJar(directory.resolve("empty"));
        List<String> newlyBlamed = new ArrayList<>();
        for (Map.Entry<String, Path> artifact : artifacts().entrySet()) {
            String name = artifact.getKey();
            Path realHost = projections.get(namespaceOf(name)).jar();
            List<LoadRefusal> withoutIndex =
                    refusalsOf(LoaderPipeline.loadAgainstHostJar(List.of(artifact.getValue()), emptyHost));
            List<LoadRefusal> withIndex =
                    refusalsOf(LoaderPipeline.loadAgainstHostJar(List.of(artifact.getValue()), realHost));

            Set<String> blamedWithout = modBlamedCodes(withoutIndex);
            Set<String> blamedWith = modBlamedCodes(withIndex);
            System.out.println("[host-index] " + name + " 记到模组头上的码 空虚野=" + blamedWithout + " 真索引=" + blamedWith);
            for (String code : blamedWithout) {
                if (!blamedWith.contains(code)) {
                    newlyBlamed.add(name + " → " + code + "（真索引下不记模组，空虚野下记了）");
                }
            }
            for (LoadRefusal refusal : withoutIndex) {
                if (!COVERAGE_DEPENDENT.contains(refusal.code())) {
                    continue;
                }
                CodeLabels.Owner owner =
                        FailureClassifier.ownerOf(refusal.attribution()).orElse(null);
                assertNotEquals(
                        CodeLabels.Owner.MOD_DEFECT,
                        owner,
                        "空虚野下不许把「看没看见」判成模组缺陷：" + name + " " + refusal.code()
                                + " owner=" + owner + " detail=" + refusal.detail());
            }
        }
        assertEquals(List.of(), newlyBlamed,
                "同一件制品在「我们没索引」时多出来的、记到模组头上的结论——"
                        + "那是把我们的视野缺口算成了模组的缺陷：");
    }

    /** 覆盖面相关的两个码：归因取决于我们有没有「看全了」的凭据，因此单独列出来。 */
    private static final Set<String> COVERAGE_DEPENDENT = Set.of(
            "MIXIN_TARGET_CLASS_UNRESOLVED", "MIXIN_TARGET_MEMBER_UNRESOLVED");

    /** 这次判决里被记到**模组**头上的码（{@code MOD_DEFECT} 一档；冲突那档另有归因规则，不在此列）。 */
    private static Set<String> modBlamedCodes(List<LoadRefusal> refusals) {
        Set<String> codes = new java.util.TreeSet<>();
        for (LoadRefusal refusal : refusals) {
            if (FailureClassifier.ownerOf(refusal.attribution()).orElse(null) == CodeLabels.Owner.MOD_DEFECT) {
                codes.add(refusal.code());
            }
        }
        return codes;
    }

    /**
     * 制品解析出的全部注入目标（{@code class#member}），不看宿主。
     *
     * <p>「改前有没有这条目标」是**转换侧**的事实，与宿主桩里恰好有哪些类无关。原先拿「宿主桩里没有它
     * 所以它出现在缺口里」当证据，等于把结论押在桩的内容上：桩一变、转换一变，断言就红在一个与它要
     * 证明的东西无关的地方。
     */
    private static List<String> targetsOf(Path modJar) throws IOException {
        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Stage stage = pipeline.convert(LoaderPipeline.ordered(List.of(modJar)));
        if (!(stage instanceof LoaderPipeline.Stage.Converted converted)) {
            return List.of();
        }
        List<String> targets = new ArrayList<>();
        for (dev.unimute.ir.UmIr.Mod mod : converted.mods()) {
            for (dev.unimute.ir.UmIr.MixinConfig config : mod.mixins()) {
                for (dev.unimute.ir.UmIr.MixinClass mixinClass : config.mixins()) {
                    for (dev.unimute.ir.UmIr.InjectionTarget target : mixinClass.injectionTargets()) {
                        targets.add(target.targetClass() + "#" + target.member());
                    }
                }
            }
        }
        return targets;
    }

    /** 一条「解析不到」：码 + 目标。结构化之后，「哪一档、哪个目标」都能进日志，不用去猜字符串。 */
    private record Gap(String code, String subject) {}

    /** 按码计数：只报条数分不清「确实没有」与「我们没看到」。 */
    private static Map<String, Integer> histogram(List<Gap> gaps) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Gap gap : gaps) {
            counts.merge(gap.code(), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * 结构化统计「解析不到」的目标：走与生产入口相同的转换 + 注册表解析，不解析拒绝文案。
     *
     * <p>两档都收：{@code MIXIN_TARGET_CLASS_UNRESOLVED}（我们看全了、确实没有）与
     * {@code MIXIN_TARGET_COVERAGE_UNPROVEN}（我们自己没看见）。对「真宿主索引上线前后」这件事，
     * 两者是同一个事实：这个目标此刻解析不到。只收前一档，会让「改前」在一次判据调整后凭空变成 0
     * 而用例照样绿着——那正是这条用例上一条红被「跳过」抹掉的同一形态。
     *
     * <p>转换阶段就被拒的制品没有注入目标可解析，返回空表——它们的拒绝与宿主索引无关。
     */
    private static List<Gap> gaps(Path modJar, Path hostJar) throws IOException {
        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Stage stage = pipeline.convert(LoaderPipeline.ordered(List.of(modJar)));
        if (!(stage instanceof LoaderPipeline.Stage.Converted converted)) {
            return List.of();
        }
        InjectionTargetRegistry registry = JarInjectionTargetRegistry.fromHostJar(hostJar);
        List<Gap> gaps = new ArrayList<>();
        for (dev.unimute.ir.UmIr.Mod mod : converted.mods()) {
            for (dev.unimute.ir.UmIr.MixinConfig config : mod.mixins()) {
                for (dev.unimute.ir.UmIr.MixinClass mixinClass : config.mixins()) {
                    for (dev.unimute.ir.UmIr.InjectionTarget target : mixinClass.injectionTargets()) {
                        InjectionTargetRegistry.Resolution resolution =
                                registry.resolve(target.targetClass(), target.member());
                        if (resolution instanceof InjectionTargetRegistry.Resolution.Unresolved unresolved
                                && UNRESOLVED_CODES.contains(unresolved.refusal().code())) {
                            gaps.add(new Gap(
                                    unresolved.refusal().code(),
                                    target.targetClass() + "#" + target.member()));
                        }
                    }
                }
            }
        }
        return gaps;
    }

    private static boolean isVanilla(String className) {
        return className.startsWith("net.minecraft.");
    }

    /**
     * 客户端 jar 里不可能有的类：modloader 垫片（{@code net.minecraftforge.*} / {@code net.neoforged.*}）、
     * 平台类（{@code java.*}）与模组自己的类（{@code top.theillusivec4.curios.*} 这类）。
     *
     * <p>它们在运行期由垫片或模组自身提供，出现在类缺失里是**真实缺失**，不是索引没建对。
     * 判据是可证的：这些名字不在客户端 jar 里，而 vanilla 类一定在——vanilla 归零由上面那条断言负责。
     */
    private static boolean isOutsideClientJar(String subject) {
        String className = classOf(subject);
        return !isVanilla(className) && !className.startsWith("java.");
    }

    private static String classOf(String subject) {
        int hash = subject.indexOf('#');
        return hash < 0 ? subject : subject.substring(0, hash);
    }

    /** 紧凑判决摘要：结论 + 顶层码计数 + 内层解析码计数（内层码按 {@link CapabilityGapCodes} 枚举结构化匹配）。 */
    private static String describe(LoaderPipeline.Verdict verdict) {
        if (verdict instanceof LoaderPipeline.Verdict.Planned planned) {
            return "PLANNED modIds=" + planned.modIds() + " slots=" + planned.plan().bySlot().size();
        }
        LoaderPipeline.Verdict.Refused refused = (LoaderPipeline.Verdict.Refused) verdict;
        Map<String, Integer> codes = new TreeMap<>();
        Map<String, Integer> inner = new TreeMap<>();
        for (LoadRefusal refusal : refused.refusals()) {
            codes.merge(refusal.code(), 1, Integer::sum);
            for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
                if (refusal.detail().contains(code.code())) {
                    inner.merge(code.code(), 1, Integer::sum);
                }
            }
        }
        return "REFUSED " + codes + (inner.isEmpty() ? "" : " 内层解析码 " + inner);
    }

    private static List<LoadRefusal> refusalsOf(LoaderPipeline.Verdict verdict) {
        return verdict instanceof LoaderPipeline.Verdict.Refused refused ? refused.refusals() : List.of();
    }

    private static String namespaceOf(String artifact) {
        return FABRIC_MOD.equals(artifact) ? INTERMEDIARY : MOJMAP;
    }

    /**
     * 两套命名空间的索引：由 {@link dev.unimute.host.RealHostInputs} 从 CI 的输入就地生成。
     *
     * <p>同一个 JVM 里只生成一次（两份索引各几千个类条目），三条用例共用一份产物；产物按输入内容寻址，
     * 落在 {@code build/test-host-index/}，不进 git。
     */
    private static Map<String, HostIndexJarBuilder.Projection> projectBoth() {
        Map<String, HostIndexJarBuilder.Projection> projections = new LinkedHashMap<>();
        projections.put(MOJMAP, dev.unimute.host.RealHostInputs.mojmapProjection());
        projections.put(INTERMEDIARY, dev.unimute.host.RealHostInputs.intermediaryProjection());
        return projections;
    }

    private static Path stubHostJar(Path directory) throws IOException {
        return ModJarBuilder.write(
                directory,
                "host.jar",
                Map.of(STUB_HOST_ENTRY, ModJarBuilder.classBytes("net.minecraft.client.MinecraftClient")));
    }

    /**
     * 四件 1.20.1 真实制品：目录由 {@code mc-inputs} 导出，缺件就是语料被改坏了（红）。
     *
     * <p>按文件名递归找而不是平铺查：{@code fetch-mc-corpus.sh} 落盘是 {@code <into>/<group>/<文件名>}。
     */
    private static Map<String, Path> artifacts() {
        Path corpus = dev.unimute.corpus.RealCorpus.require1201();
        Map<String, Path> artifacts = new LinkedHashMap<>();
        for (String name : List.of(FABRIC_MOD, JADE, BALM, CURIOS)) {
            artifacts.put(name, dev.unimute.corpus.RealCorpus.requireArtifact(corpus, name));
        }
        return artifacts;
    }

    /**
     * 输入门槛：缺输入时**红**，并写明缺什么、去哪儿取、怎么产。
     *
     * <p>这里曾经是 {@code Assumptions.assumeTrue}，理由是「记 FAILED 会让失败集合里混进三条永远
     * 修不掉的项」。那个理由不成立：CI 一定会把这几件输入落盘，所以缺输入只可能是环境被改坏了，
     * 它就该红。真正会让「永远修不掉的红」出现的是<b>被测的东西依赖一个没有产出方的路径</b>——
     * 那个滚蛋了（索引现在由 {@link dev.unimute.host.RealHostInputs} 就地生成）。
     *
     * <p>跳过换不来任何东西：{@code skipped} 与「验过了」在计数里长得一样，历史 red
     * {@code realHostIndexClearsClassUnresolvedForRealArtifacts} 就是这么从「红着」变成「没跑」的。
     */
    private static void requireInputs() {
        String missing = missingInputs();
        if (!missing.isEmpty()) {
            throw new AssertionError("input missing（缺输入是红，不是跳过）: " + missing
                    + "；这一条不成立时这组用例无从判断，所以它必须是 FAILED —— 让「没跑」永远进不了绿");
        }
    }

    /** 缺哪些输入、为什么缺、去哪儿取；空串表示齐了。 */
    private static String missingInputs() {
        List<String> missing = new ArrayList<>();
        Path client = dev.unimute.host.RealHostInputs.clientJar();
        if (!Files.isRegularFile(client)) {
            missing.add("缺少 1.20.1 客户端 jar: " + client
                    + "；跑 `bash scripts/fetch-mojang-inputs.sh --require 1.20.1/mojmap`（CI 的 build 作业在 Test 之前就跑它），"
                    + "或把 UNIMUTE_MC_CLIENT_JAR 指到本机某份 1.20.1 client.jar");
        }
        Path mojmapText = dev.unimute.host.RealHostInputs.mojmapText();
        if (!Files.isRegularFile(mojmapText)) {
            missing.add("缺少 Mojang 官方映射文本: " + mojmapText
                    + "；同一个脚本落盘（来源 https://piston-data.mojang.com/v1/objects/6c48521eed01fe2e8ecdadbd5ae348415f3c47da/client.txt）");
        }
        try {
            Path officialToIntermediary = dev.unimute.host.RealHostInputs.officialToIntermediaryTable();
            if (!Files.isRegularFile(officialToIntermediary)) {
                missing.add("缺少随仓 intermediary 表: " + officialToIntermediary);
            }
        } catch (IllegalStateException ambiguousOrAbsent) {
            missing.add(ambiguousOrAbsent.getMessage());
        }
        try {
            Path corpus = dev.unimute.corpus.RealCorpus.require1201();
            for (String name : List.of(FABRIC_MOD, JADE, BALM, CURIOS)) {
                try {
                    dev.unimute.corpus.RealCorpus.requireArtifact(corpus, name);
                } catch (IllegalStateException absent) {
                    missing.add(absent.getMessage());
                }
            }
        } catch (IllegalStateException noCorpus) {
            missing.add(noCorpus.getMessage());
        }
        if (missing.isEmpty() && !corporaShareIndexedVersion()) {
            missing.add("语料声明的 Minecraft 版本是 " + corpusVersions() + "，宿主索引是 1.20.1："
                    + "这条用例要证明的是「真宿主索引把 vanilla 类的类缺失清零」，"
                    + "拿别的版本的制品去核 1.20.1 的索引证明不了它；把 UNIMUTE_MC_CORPUS_1_20_1 指到 1.20.1 语料");
        }
        return String.join("；", missing);
    }

    /** 语料文件名里声明的 Minecraft 版本（制品自己就是这么标的，故按文件名取）。 */
    private static java.util.List<String> corpusVersions() {
        java.util.List<String> versions = new java.util.ArrayList<>();
        // 只取 1.19/1.20/1.21 这种 Minecraft 形态，避开 Forge 版本号里的 47.1.3 之类。
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("1\\.(?:19|20|21)(?:\\.\\d+)?");
        for (String name : artifacts().keySet()) {
            java.util.regex.Matcher matcher = pattern.matcher(name);
            while (matcher.find()) {
                versions.add(matcher.group());
            }
        }
        return versions;
    }

    /** 语料与宿主索引是否同版本；不同版本时跳过，而不是拿别的料判红。 */
    private static boolean corporaShareIndexedVersion() {
        java.util.List<String> versions = corpusVersions();
        return !versions.isEmpty() && versions.stream().allMatch("1.20.1"::equals);
    }

}
