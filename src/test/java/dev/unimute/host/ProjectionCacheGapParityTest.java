package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.cache.LoadCache;
import dev.unimute.plan.MemberKey;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A2：**缓存开 / 关两跑，`gap` 集合必须逐项相等**（键与原因都要相等，不只是条数）。
 *
 * <h2>这条用例此前必红，红在哪</h2>
 *
 * <p>投影的持久化缓存命中时，`MemberNamespace.rewrite` 那一跳被整条跳过——而「判不出来的引用」
 * （{@code MEMBER_NAMESPACE_AMBIGUOUS_REFERENCE}）正是那一跳顺带记下的。于是同一份制品、同一套表、
 * 同一个名字表：
 *
 * <ul>
 *   <li>缓存未命中（冷）：改写跑了一遍，风险行进了「本次放弃了什么」；</li>
 *   <li>缓存命中（热）：字节是现成的、改写没人跑，风险行**一条都没有**。</li>
 * </ul>
 *
 * <p>这不是「少打一行日志」：读台账的人会得出「第二次启动什么都没放弃」，而事实是同一处仍然判不出来。
 * 「本次放弃了什么」随缓存状态漂移，等于把缓存变成了判决的一部分——缓存只该复用确定性产物，
 * 不许参与判决。
 *
 * <h2>修法与判据为什么这么选</h2>
 *
 * <p>走的是「缓存只缓存字节与投影结果，缺口记账每次重放」这一条：命中路径按**同一份判据**
 * （{@code MemberNamespace#verify}）重放一遍记账，不改字节。另一条路（把缺口集合存进缓存值）被否掉，
 * 原因是键只覆盖「投影语义包 + 映射表」——成员命名空间的判据将来一变，旧值仍会命中，
 * 于是它会把一份**过期**的放弃清单当成这一次的事实重放，那比少记更糟。
 *
 * <p>用例断言的是**逐项相等**（{@code assertEquals(List, List)}，不是比条数）：键不同、原因不同都必须红。
 */
class ProjectionCacheGapParityTest {

    private static final String MOJMAP_KEY = "net/minecraft/resources/ResourceKey";

    private static final String INTERMEDIARY_KEY = "net/minecraft/class_5321";

    private static final String PROBE = "com.example.Probe";

    /** 计划里的成员：同名、**不同描述符**。它就是「同一个 owner 上还有被改的同名成员」那一档。 */
    private static final String PLANNED_DESCRIPTOR = "Ljava/lang/Object;";

    /** 引用侧的描述符：与计划里那条不同，于是改写改不到它，判据必须把它交出去。 */
    private static final String REFERENCE_DESCRIPTOR = "J";

    @TempDir
    Path directory;

    private String previousRoot;

    private List<Path> productionEntriesBefore;

    @BeforeEach
    void redirectCacheRoot() throws IOException {
        previousRoot = System.getProperty(LoadCache.ROOT_PROPERTY);
        System.setProperty(LoadCache.ROOT_PROPERTY, directory.resolve("cache").toString());
        productionEntriesBefore = entriesUnder(LoadCache.productionRoot());
        ModByteProjection.resetForTest();
        MemberNamespace.reset();
        ModByteProjection.drainHostGaps();
    }

    @AfterEach
    void restore() throws IOException {
        MemberNamespace.reset();
        ModByteProjection.resetForTest();
        if (previousRoot == null) {
            System.clearProperty(LoadCache.ROOT_PROPERTY);
        } else {
            System.setProperty(LoadCache.ROOT_PROPERTY, previousRoot);
        }
        assertEquals(
                productionEntriesBefore,
                entriesUnder(LoadCache.productionRoot()),
                "用例只许写覆盖根：生产缓存目录（用户家目录）一个文件都不许被碰");
    }

    @Test
    void theSameInputYieldsTheSameGapSetWhetherTheCacheIsColdOrWarm() throws IOException {
        installTable();
        MemberNamespace.install(Map.of(
                new MemberKey(PROBE.replace('.', '/'), "x", PLANNED_DESCRIPTOR, MemberKey.Kind.FIELD), "abc"));
        Path artifact = directory.resolve("probe.jar");
        Files.write(artifact, new byte[] {1, 2, 3});
        ModByteProjection.installLoadCache(null);

        // 第一次：真的一次未命中（缓存目录里还什么都没有）。
        byte[] cold = ModByteProjection.project(ambiguousBytes(), PROBE, "probe", artifact);
        String coldSummary = ModByteProjection.summaryLine();
        List<String> coldHostGaps = ModByteProjection.drainHostGaps();
        List<HostRunner.Gap> coldGaps = ModByteProjection.takeGaps();

        // 第二次：新的表实例 = 真的第二次启动（内存里的投影结果作废，持久化缓存留着）。
        ModByteProjection.reloadProjectionForTest();
        byte[] warm = ModByteProjection.project(ambiguousBytes(), PROBE, "probe", artifact);
        String warmSummary = ModByteProjection.summaryLine();
        List<String> warmHostGaps = ModByteProjection.drainHostGaps();
        List<HostRunner.Gap> warmGaps = ModByteProjection.takeGaps();

        // 前置事实：冷的那一次必须真的没命中、热的那一次必须真的命中，否则这条用例没验到缓存本身。
        assertTrue(coldSummary.contains("hits=0"), () -> "第一次必须是未命中: " + coldSummary);
        assertTrue(warmSummary.contains("hits=1"), () -> "第二次必须真的走缓存: " + warmSummary);
        org.junit.jupiter.api.Assertions.assertArrayEquals(cold, warm, "冷热两跑的字节必须逐字节相同");

        // 前置事实二：这份输入必须真的产出一条「判不出来的引用」，否则「集合相等」是空相等。
        assertFalse(coldHostGaps.isEmpty(), "这份输入必须产出一条风险行，否则本用例什么都没验");
        assertTrue(
                coldHostGaps.stream().anyMatch(line -> line.contains("MEMBER_NAMESPACE_AMBIGUOUS_REFERENCE")),
                () -> "风险行的码要原样在台账里: " + coldHostGaps);

        // 判据：逐项相等，键与原因都要相等。
        assertEquals(coldHostGaps, warmHostGaps, "同一输入、同一套表：缓存关 / 开两跑的宿主缺口集合必须逐项相等");
        assertEquals(coldGaps, warmGaps, "同一输入、同一套表：缓存关 / 开两跑的制品缺口集合必须逐项相等");
    }

    /** 同一份字节里的两组引用都不许因为缓存状态而消失（逐条而不是「至少一条」）。 */
    @Test
    void replayingTheAccountingKeepsEveryReferenceItCouldNotDecide() throws IOException {
        installTable();
        MemberNamespace.install(Map.of(
                new MemberKey(PROBE.replace('.', '/'), "x", PLANNED_DESCRIPTOR, MemberKey.Kind.FIELD), "abc",
                new MemberKey(PROBE.replace('.', '/'), "y", PLANNED_DESCRIPTOR, MemberKey.Kind.FIELD), "def"));
        Path artifact = directory.resolve("probe-two.jar");
        Files.write(artifact, new byte[] {4, 5, 6});
        ModByteProjection.installLoadCache(null);

        ModByteProjection.project(twoAmbiguousReferencesBytes(), PROBE, "probe", artifact);
        List<String> cold = ModByteProjection.drainHostGaps();

        ModByteProjection.reloadProjectionForTest();
        ModByteProjection.project(twoAmbiguousReferencesBytes(), PROBE, "probe", artifact);
        List<String> warm = ModByteProjection.drainHostGaps();

        assertEquals(2, cold.size(), () -> "两处判不出来的引用各占一行，不许合并: " + cold);
        assertEquals(cold, warm, "命中缓存时同样两行，逐项相同");
    }

    private void installTable() throws IOException {
        Path tiny = directory.resolve("map.tiny");
        Files.writeString(tiny, "tiny\t2\t0\tofficial\tmojmap\tintermediary\n"
                + "c\tacp\t" + MOJMAP_KEY + "\t" + INTERMEDIARY_KEY + "\n");
        HostNameMappings table =
                HostNameMappings.fromTinyV2AllPairs(tiny).pair("mojmap", "intermediary").orElseThrow();
        ModByteProjection.installTableForTest(table);
    }

    private static List<Path> entriesUnder(Path root) throws IOException {
        List<Path> entries = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return entries;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.forEach(entries::add);
        }
        entries.sort(java.util.Comparator.comparing(Path::toString));
        return entries;
    }

    /**
     * 一份「既有一处真的被投影、又有一处判不出来」的字节。
     *
     * <p>字段 {@code x} 用计划里的描述符声明（会被改名），字段访问用的是同名的**另一个描述符**——
     * 那一处 ASM 改不到，正是判据要交出去的那一条。
     */
    private static byte[] ambiguousBytes() {
        return probeBytes(List.of("x:Ljava/lang/Object;"), List.of("x:J"));
    }

    private static byte[] twoAmbiguousReferencesBytes() {
        return probeBytes(List.of("x:Ljava/lang/Object;", "y:Ljava/lang/Object;"), List.of("x:J", "y:J"));
    }

    private static byte[] probeBytes(List<String> declaredFields, List<String> ambiguousReferences) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, PROBE.replace('.', '/'), null, "java/lang/Object", null);
        for (String declared : declaredFields) {
            String[] parts = declared.split(":");
            writer.visitField(Opcodes.ACC_PUBLIC, parts[0], parts[1], null, null).visitEnd();
        }
        // 一处 mojmap 类型引用：让投影这一跳真的有活干（否则本用例只验了改写那一跳）。
        writer.visitField(Opcodes.ACC_PUBLIC, "key", "L" + MOJMAP_KEY + ";", null, null).visitEnd();
        MethodVisitor read = writer.visitMethod(Opcodes.ACC_PUBLIC, "read", "()V", null, null);
        read.visitCode();
        for (String reference : ambiguousReferences) {
            String[] parts = reference.split(":");
            read.visitFieldInsn(Opcodes.GETFIELD, PROBE.replace('.', '/'), parts[0], parts[1]);
            // 指令与描述符不配套也无妨：判据读的是指令里的 owner/名字/描述符三样，不是 JVM 语义。
            read.visitInsn(parts[1].equals("J") ? Opcodes.POP2 : Opcodes.POP);
        }
        read.visitInsn(Opcodes.RETURN);
        read.visitMaxs(2, 1);
        read.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
