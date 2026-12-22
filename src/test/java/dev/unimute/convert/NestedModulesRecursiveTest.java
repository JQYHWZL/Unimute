package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 多层嵌套：递归展开、环检测、深度上限、同 id 留痕。
 *
 * <p>判据的来历是真实语料：{@code create-fabric-6.0.8.1+build.1744-mc1.20.1.jar} 一件里 123 个载荷层，
 * 只展开一层时 16 个内嵌模块被整层放弃（含 14 个 porting_lib 模块与 ponder/registrate 的传递载荷）。
 * 所以这里同时钉两件事：<b>该展开的都展开</b>（深度 2、3 的模块进清单、来源路径记全），以及
 * <b>展开面不会无界</b>（环带码停、超深带码停、其余层照常）。
 */
class NestedModulesRecursiveTest {

    private static final String FABRIC_ITF = "net/fabricmc/api/ModInitializer";

    /** 1.20.1 语料里 Create 那一件（按文件名找，组子目录由 {@code RealCorpus.requireArtifact} 回答）。 */
    private static final String ARTIFACT = "create-fabric-6.0.8.1+build.1744-mc1.20.1.jar";

    /** 深度 2 的模组要进清单，来源路径必须是 {@code 中间.jar!/META-INF/jars/深.jar}，且层深报 2。 */
    @Test
    void secondLevelModuleIsExpandedWithFullOriginPath(@TempDir Path directory) throws Exception {
        Map<String, byte[]> deep = modEntries("deep-mod", "1.0.0", "com/example/Deep");
        Map<String, byte[]> middle = modEntries("middle-mod", "1.0.0", "com/example/Middle");
        middle.put("META-INF/jars/deep.jar", jar(deep));
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/middle.jar", jar(middle));
        Path artifact = write(directory, "outer.jar", outer);

        NestedModules.Result.Collected collected = collect(artifact);

        assertEquals(3, collected.entries().size(), () -> "外层 + 两层内嵌 = 3 条：" + collected.entries());
        NestedModules.Entry deepEntry = collected.entries().stream()
                .filter(entry -> entry.modId().equals("deep-mod"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("深度 2 的模组没进清单：" + collected.entries()));
        assertEquals(2, deepEntry.depth(), () -> "层深由路径现算：" + deepEntry.origin());
        assertTrue(
                deepEntry.origin().endsWith("META-INF/jars/middle.jar!/META-INF/jars/deep.jar"),
                () -> "来源路径要记全，否则台账定位不到那一层：" + deepEntry.origin());
        assertTrue(
                collected.notes().stream().anyMatch(note -> note.startsWith("nested-expanded ")
                        && note.contains("depth=2")
                        && note.contains("modid=deep-mod")
                        && note.contains("payloadSha=")),
                () -> "每个被展开的层要留一行 nested-expanded（深度、id、载荷摘要）：" + collected.notes());
        assertFalse(
                collected.notes().stream().anyMatch(note -> note.startsWith("NESTED_JAR_UNSUPPORTED")),
                () -> "能展开的层不许再记「不支持」：" + collected.notes());
    }

    /** 超过 {@link NestedModules#MAX_MODULE_DEPTH} 的层带码留痕，前 8 层与其余部分照常装载（不整件拒）。 */
    @Test
    void depthBeyondTheLimitIsTracedAndEverythingElseStillLoads(@TempDir Path directory) throws Exception {
        int layers = NestedModules.MAX_MODULE_DEPTH + 1;
        byte[] current = jar(modEntries("layer-" + layers, "1.0.0", "com/example/Layer" + layers));
        for (int level = layers - 1; level >= 1; level--) {
            Map<String, byte[]> entries = modEntries("layer-" + level, "1.0.0", "com/example/Layer" + level);
            entries.put("META-INF/jars/child.jar", current);
            current = jar(entries);
        }
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/child.jar", current);
        Path artifact = write(directory, "deep-outer.jar", outer);

        NestedModules.Result.Collected collected = collect(artifact);

        // 外层 + 前 MAX_MODULE_DEPTH 层
        assertEquals(NestedModules.MAX_MODULE_DEPTH + 1, collected.entries().size(),
                () -> "超深只该砍掉超出上限的那一层，已经展开的层必须留下：" + collected.entries());
        assertTrue(
                collected.entries().stream().anyMatch(entry -> entry.depth() == NestedModules.MAX_MODULE_DEPTH),
                () -> "上限那一层要真的在清单里：" + collected.entries());
        String depthNote = collected.notes().stream()
                .filter(note -> note.contains("kind=depth-limit"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("超深必须带码留痕：" + collected.notes()));
        assertTrue(
                depthNote.startsWith(NestedModules.CODE_DEPTH_LIMIT),
                () -> "专用码登记之后必须真用它，不许还挂在笼统码上：" + depthNote);
        assertTrue(
                depthNote.contains("depth=" + (NestedModules.MAX_MODULE_DEPTH + 1))
                        && depthNote.contains("limit=" + NestedModules.MAX_MODULE_DEPTH),
                () -> "留痕要写清第几层、上限是几：" + depthNote);
    }

    /**
     * 同 id 出现在不同内嵌层、载荷不同：按最浅层优先留一份并逐个点名，<b>不拒整件</b>。
     *
     * <p>展开多层之后这是常态而不是制品写错：create-fabric 一件里 23 个 id 各带多份版本。
     */
    @Test
    void nestedSameIdKeepsTheShallowestAndNamesWhatItDropped(@TempDir Path directory) throws Exception {
        Map<String, byte[]> deepDuplicate = modEntries("dup-mod", "2.0.0", "com/example/DupDeep");
        Map<String, byte[]> carrier = modEntries("carrier-mod", "1.0.0", "com/example/Carrier");
        carrier.put("META-INF/jars/dup.jar", jar(deepDuplicate));
        Map<String, byte[]> shallowDuplicate = modEntries("dup-mod", "1.0.0", "com/example/DupShallow");

        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/a-dup.jar", jar(shallowDuplicate));
        outer.put("META-INF/jars/b-carrier.jar", jar(carrier));
        Path artifact = write(directory, "duplicate.jar", outer);

        NestedModules.Result.Collected collected = collect(artifact);

        List<NestedModules.Entry> dups = collected.entries().stream()
                .filter(entry -> entry.modId().equals("dup-mod"))
                .toList();
        assertEquals(1, dups.size(), () -> "同 id 只能留一份进装配，实际：" + dups);
        assertEquals("1.0.0", dups.get(0).version(),
                () -> "留下的是最浅层那一份（depth 1 优先于 depth 2），不是路径字典序的副产品");
        String resolution = collected.notes().stream()
                .filter(note -> note.contains("nested-same-id"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("选了一份就必须留痕：留下了哪份、丢了哪份、按什么规则"));
        assertTrue(resolution.contains("kept=") && resolution.contains("dropped="),
                () -> "kept/dropped 都要写出来：" + resolution);
        assertTrue(resolution.contains("@2.0.0"), () -> "被丢掉的版本要逐个点名：" + resolution);
        assertTrue(resolution.contains("family=cross-depth"), () -> "跨深度的重复要标出是哪一族：" + resolution);
        assertTrue(resolution.contains("rule="), () -> "留下哪一份的依据要写清：" + resolution);
    }

    /**
     * 被丢掉的那几份容器要单独交出去：装配层建类集合时按它跳过，否则同一个 FQN 有两份字节。
     *
     * <p>没有这条出口时，展开多层之后 {@code LoadClassSet} 会把两份 mixinextras 的类都收进来，
     * {@code HOST_CLASS_CONFLICT} 直接把整件制品拒掉——玩家看到的是「加载器拒了我的模组」，
     * 而根因是我们自己把丢掉的那一份也算进了视野。
     */
    @Test
    void droppedContainersAreExposedForTheAssemblyClassSet(@TempDir Path directory) throws Exception {
        Map<String, byte[]> deepDuplicate = modEntries("dup-mod", "2.0.0", "com/example/DupDeep");
        Map<String, byte[]> carrier = modEntries("carrier-mod", "1.0.0", "com/example/Carrier");
        carrier.put("META-INF/jars/dup.jar", jar(deepDuplicate));
        Map<String, byte[]> shallowDuplicate = modEntries("dup-mod", "1.0.0", "com/example/DupShallow");
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/a-dup.jar", jar(shallowDuplicate));
        outer.put("META-INF/jars/b-carrier.jar", jar(carrier));

        NestedModules.Result.Collected collected = collect(write(directory, "dropped.jar", outer));

        assertEquals(1, collected.droppedContainers().size(), () -> "只有被丢掉的那一份容器进这张表："
                + collected.droppedContainers());
        assertTrue(
                collected.droppedContainers().get(0).endsWith("b-carrier.jar!/META-INF/jars/dup.jar"),
                () -> "被丢掉的来源要写成完整路径，装配层据此跳过：" + collected.droppedContainers());
    }

    /** 外层自己声明的 id 又在夹带里出现、且载荷不同：仍然整件拒（这条判据不随展开层数一起放宽）。 */
    @Test
    void outerDeclarationCollidingWithNestedStillRefuses(@TempDir Path directory) throws Exception {
        Map<String, byte[]> nested = modEntries("same-mod", "2.0.0", "com/example/Inner");
        Map<String, byte[]> outer = modEntries("same-mod", "1.0.0", "com/example/Outer");
        outer.put("META-INF/jars/inner.jar", jar(nested));
        Path artifact = write(directory, "collide.jar", outer);

        NestedModules.Result result = NestedModules.collect(artifact);

        NestedModules.Result.Refused refused = assertInstanceOf(
                NestedModules.Result.Refused.class, result, () -> "外层自己写重了仍然是制品缺陷：" + result);
        assertEquals(Refusals.MOD_ID_DECLARED_TWICE, refused.refusal().code());
    }

    /** 两次展开给出同一份顺序：清单顺序不靠枚举运气。 */
    @Test
    void expansionIsDeterministicAcrossTwoRuns(@TempDir Path directory) throws Exception {
        Map<String, byte[]> deep = modEntries("deep-mod", "1.0.0", "com/example/Deep");
        Map<String, byte[]> middleA = modEntries("middle-a", "1.0.0", "com/example/MiddleA");
        middleA.put("META-INF/jars/deep.jar", jar(deep));
        Map<String, byte[]> middleB = modEntries("middle-b", "1.0.0", "com/example/MiddleB");
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/z-middle.jar", jar(middleB));
        outer.put("META-INF/jars/a-middle.jar", jar(middleA));
        Path artifact = write(directory, "deterministic.jar", outer);

        List<String> first = origins(collect(artifact));
        List<String> second = origins(collect(artifact));

        assertEquals(first, second, () -> "同一制品的两次展开顺序必须一致：" + first + " vs " + second);
        assertEquals(
                List.of("deterministic.jar",
                        "deterministic.jar!/META-INF/jars/a-middle.jar",
                        "deterministic.jar!/META-INF/jars/z-middle.jar",
                        "deterministic.jar!/META-INF/jars/a-middle.jar!/META-INF/jars/deep.jar"),
                first,
                "顺序既定：外层 → 各层按路径字典序；深度只在同路径的兄弟之间让位");
    }

    /**
     * 环判据：链上出现同一份载荷即命中，见证是「从第一次出现走到回指」的那条路径。
     *
     * <p>为什么直接调判据而不是造一个自包含的 jar：容器里装着逐字节相同的自己是自指的固定点，
     * zip 的字节上不存在这种文件（任何再包一层的写法都会改变字节）。判据写死在递归体里，
     * 就等于它只在「无限递归那天」才被执行一次。
     */
    @Test
    void cycleWitnessNamesThePathThatRepeatsThePayload() {
        List<String> shas = List.of("outer-sha", "a-sha", "b-sha");
        List<String> paths = List.of("", "a.jar", "a.jar!/META-INF/jars/b.jar");

        Optional<String> witness = NestedModules.cycleWitnessIfRepeated(
                shas, paths, "a-sha", "a.jar!/META-INF/jars/b.jar!/META-INF/jars/a.jar");

        assertEquals(
                Optional.of("a.jar -> a.jar!/META-INF/jars/b.jar -> "
                        + "a.jar!/META-INF/jars/b.jar!/META-INF/jars/a.jar"),
                witness,
                "见证必须从重复点开始写，读的人照它逐层解开就能看到同一份字节");
        assertEquals(
                Optional.empty(),
                NestedModules.cycleWitnessIfRepeated(shas, paths, "fresh-sha", "a.jar!/c.jar"),
                "新载荷不是环");
    }

    /**
     * 真实语料：{@code create-fabric-6.0.8.1} 的内嵌模块一个都不许再被整层放弃。
     *
     * <p>真值来自制品本身（逐个 zip 解开数出来的 id 集）：外层 1 + 第 1 层 22 + 更深的 18 个新 id = 41。
     * 少一个是还漏、多一个是误展开。语料没落盘时跳过并打一行，不记通过。
     */
    @Test
    void realCreateFabricArtifactExpandsEveryNestedModule() throws Exception {
        // 语料位置由 RealCorpus 一处回答（环境变量 UNIMUTE_MC_CORPUS_1_20_1 指到语料根）。
        // 此前这里拼的是 user.home + "/.capy/work/corpus1201/..."：别的机器上永远「语料没到」。
        java.util.Optional<Path> corpus = dev.unimute.corpus.RealCorpus.find1201();
        Assumptions.assumeTrue(
                corpus.isPresent(),
                () -> "corpus-absent family=nested-modules expect="
                        + dev.unimute.corpus.RealCorpus.ENV_1_20_1 + "：语料没到，这条用例本轮没跑");
        // 按文件名递归找，**不按平铺查**：`scripts/fetch-mc-corpus.sh` 落盘是 `<into>/<group>/<filename>`，
        // 这一件在 `create/` 下（ci run 51088096705 的 CI_CORPUS_ARTIFACT 行：
        // `path=/home/runner/.capy/work/corpus1201/create/create-fabric-6.0.8.1+build.1744-mc1.20.1.jar`）。
        // 平铺查的后果不是「少一条结论」，而是把一个齐全的语料读成「语料被改坏了」——缺件归因错了一次，
        // 后面整条链的读法就都跟着错。
        Path artifact = dev.unimute.corpus.RealCorpus.requireArtifact(corpus.orElseThrow(), ARTIFACT);

        NestedModules.Result.Collected collected = collect(artifact);

        Set<String> ids = new TreeSet<>();
        for (NestedModules.Entry entry : collected.entries()) {
            ids.add(entry.modId());
        }
        assertEquals(EXPECTED_IDS, ids, "内嵌模块的 id 集必须恰好是这 41 个（少=还漏，多=误展开）");
        assertEquals(41, collected.entries().size(), () -> "去了重之后每件只剩一份：" + collected.entries());
        assertFalse(
                collected.notes().stream().anyMatch(note -> note.startsWith("NESTED_JAR_UNSUPPORTED")),
                () -> "这一件里不该再有「整层放弃」：" + collected.notes().stream()
                        .filter(note -> note.startsWith("NESTED_JAR_UNSUPPORTED"))
                        .toList());
        long expanded = collected.notes().stream()
                .filter(note -> note.startsWith("nested-expanded "))
                .count();
        assertEquals(122, expanded, "122 个内嵌载荷层（外层不算）都要留展开行");
        assertEquals(origins(collected), origins(collect(artifact)),
                "同一件制品两次展开，清单与顺序必须一字不差");
    }

    // ---- 期望集与夹具 ----

    /** 真值：外层 23 个 id（含外层自己）加更深的 18 个。 */
    private static final Set<String> EXPECTED_IDS = new TreeSet<>(List.of(
            "create",
            "ponder",
            "registrate-fabric",
            "porting_lib_accessors",
            "porting_lib_base",
            "porting_lib_brewing",
            "porting_lib_client_events",
            "porting_lib_entity",
            "porting_lib_extensions",
            "porting_lib_model_generators",
            "porting_lib_models",
            "porting_lib_networking",
            "porting_lib_obj_loader",
            "porting_lib_tags",
            "porting_lib_tool_actions",
            "porting_lib_transfer",
            "flywheel",
            "forgeconfigapiport",
            "milk",
            "reach-entity-attributes",
            "com_electronwill_night-config_core",
            "com_electronwill_night-config_toml",
            "com_google_code_findbugs_jsr305",
            // 更深一层才看得见的 18 个
            "mixinextras",
            "com_github_llamalad7_mixinextras",
            "dripstone_fluid_lib",
            "fabric-data-generation-api-v1",
            "javax_annotation_javax_annotation-api",
            "porting_lib_attributes",
            "porting_lib_common",
            "porting_lib_config",
            "porting_lib_core",
            "porting_lib_data",
            "porting_lib_fluids",
            "porting_lib_gametest",
            "porting_lib_gui_utils",
            "porting_lib_lazy_registration",
            "porting_lib_mixin_extensions",
            "porting_lib_model_loader",
            "porting_lib_model_materials",
            "porting_lib_utility"));

    private static List<String> origins(NestedModules.Result.Collected collected) {
        List<String> origins = new ArrayList<>();
        for (NestedModules.Entry entry : collected.entries()) {
            origins.add(entry.origin());
        }
        return origins;
    }

    private static NestedModules.Result.Collected collect(Path artifact) throws IOException {
        return assertInstanceOf(
                NestedModules.Result.Collected.class, NestedModules.collect(artifact), artifact::toString);
    }

    private static Path write(Path directory, String name, Map<String, byte[]> entries) throws IOException {
        return ModJarBuilder.write(Files.createDirectories(directory.resolve("mod")), name, entries);
    }

    private static Map<String, byte[]> modEntries(String id, String version, String className) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", descriptor(id, version, className).getBytes(StandardCharsets.UTF_8));
        entries.put(className + ".class", implementing(className));
        return entries;
    }

    private static String descriptor(String id, String version, String className) {
        return """
                {"schemaVersion":1,"id":"%s","version":"%s","name":"%s","entrypoints":{"main":["%s"]}}
                """.formatted(id, version, id, className.replace('/', '.'));
    }

    private static byte[] jar(Map<String, byte[]> entries) throws IOException {
        Path directory = Files.createTempDirectory("nested-fixture");
        Path written = ModJarBuilder.write(directory, "payload.jar", entries);
        return Files.readAllBytes(written);
    }

    private static byte[] implementing(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(
                Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", new String[] {FABRIC_ITF});
        writer.visitEnd();
        return writer.toByteArray();
    }
}
