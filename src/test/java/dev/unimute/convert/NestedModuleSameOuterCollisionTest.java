package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.EventCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 「同一件外层里同一个 mod id 出现两次」仍按既有判据处理——这次改动**没有**放宽它。
 *
 * <h2>为什么需要这条用例</h2>
 *
 * <p>报表那一侧改的是「两件**不同外层**夹带同一份嵌套模块」：那种形态按跨父同名库继续加载，
 * 报表把嵌套模块折进各自外层那一行。改动落在装配层，而「同一件外层内部重复声明」的判据在
 * {@link NestedModules}：两个方向只差一个字（外层是不是同一个），**放宽一次就会把「制品自己写重了」
 * 静默并成一份**——玩家少一个模组，而日志里什么都没有。
 *
 * <p>两个方向各钉一条：
 *
 * <ul>
 *   <li>两个**内嵌层**同 id 且载荷不同（外层自己没声明这个 id）：按最浅层优先留一份，留痕不拒；</li>
 *   <li>**外层自己**也声明了这个 id，载荷不同：整件拒绝 {@code MOD_ID_DECLARED_TWICE}（制品自己写重了）。</li>
 * </ul>
 */
class NestedModuleSameOuterCollisionTest {

    private static final String FABRIC_ITF = "net/fabricmc/api/ModInitializer";

    private static final String DUP_ID = "dup-lib";

    /** 同一外层里两个内嵌层带同一个 id、载荷不同：只留一份 + 一条点名 kept/dropped 的观测行，不拒。 */
    @Test
    void twoNestedLayersWithTheSameIdKeepOneAndLeaveATrace(@TempDir Path directory) throws Exception {
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        // 两份载荷必须逐字节不同，否则走的是「同一份载荷打了两遍」那条（也是既有判据，见下一条用例的注释）。
        outer.put("META-INF/jars/a.jar", jar(modEntries(DUP_ID, "1.0.0", "com/example/DupA")));
        outer.put("META-INF/jars/b.jar", jar(modEntries(DUP_ID, "1.0.0", "com/example/DupB")));
        Path artifact = write(directory, "outer.jar", outer);

        NestedModules.Result.Collected collected =
                assertInstanceOf(NestedModules.Result.Collected.class, NestedModules.collect(artifact));

        List<NestedModules.Entry> sameId = collected.entries().stream()
                .filter(entry -> entry.modId().equals(DUP_ID))
                .toList();
        assertEquals(1, sameId.size(), "同一个制品里同名 id 只能留一份进装载集：" + collected.entries());
        assertTrue(
                collected.notes().stream().anyMatch(note -> note.startsWith(EventCodes.NESTED_MOD_ID_COLLIDES)
                        && note.contains("id=" + DUP_ID)
                        && note.contains("nested-same-id")
                        && note.contains("kept=")
                        && note.contains("dropped=")),
                "留下哪一份、丢掉哪一份必须逐个点名（不许静默少装一层）：" + collected.notes());
        assertEquals(1, collected.droppedContainers().size(),
                "被丢掉的那份容器要单独交出去（类集合按它跳过）：" + collected.droppedContainers());
        assertTrue(
                collected.notes().stream().noneMatch(note -> note.startsWith("nested-same-id")),
                "留痕行的码前缀必须是登记过的观测码：" + collected.notes());
    }

    /** 外层自己也声明了这个 id、与内嵌层的载荷不同：整件拒绝，码是 {@code MOD_ID_DECLARED_TWICE}。 */
    @Test
    void anOuterThatDeclaresTheSameIdAsItsOwnNestedLayerIsRefused(@TempDir Path directory) throws Exception {
        Map<String, byte[]> outer = modEntries(DUP_ID, "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/a.jar", jar(modEntries(DUP_ID, "1.0.0", "com/example/DupA")));
        Path artifact = write(directory, "outer.jar", outer);

        NestedModules.Result.Refused refused =
                assertInstanceOf(NestedModules.Result.Refused.class, NestedModules.collect(artifact));
        LoadRefusal refusal = refused.refusal();
        assertEquals(Refusals.MOD_ID_DECLARED_TWICE, refusal.code(),
                "同一件外层里同一个 id 两份不同载荷 = 制品自己写重了：" + refusal);
        assertTrue(refusal.detail().contains(DUP_ID), "理由里必须写出是哪个 id：" + refusal.detail());
        assertTrue(
                refusal.detail().contains("META-INF/jars/a.jar"),
                "理由里必须写出第二处来源（玩家要知道改哪儿）：" + refusal.detail());
        assertFalse(refusal.detail().isBlank());
    }

    /** 同一份载荷被打了两遍（逐字节相同）：不拒，只留痕——那是读法重复，不是制品缺陷。 */
    @Test
    void theSamePayloadTwiceIsDeduplicatedInsteadOfRefused(@TempDir Path directory) throws Exception {
        byte[] payload = jar(modEntries(DUP_ID, "1.0.0", "com/example/DupA"));
        Map<String, byte[]> outer = modEntries("top-mod", "1.0.0", "com/example/Top");
        outer.put("META-INF/jars/a.jar", payload);
        outer.put("META-INF/jars/b.jar", payload);
        Path artifact = write(directory, "outer.jar", outer);

        NestedModules.Result.Collected collected =
                assertInstanceOf(NestedModules.Result.Collected.class, NestedModules.collect(artifact));

        assertEquals(1, collected.entries().stream()
                .filter(entry -> entry.modId().equals(DUP_ID))
                .count(), "逐字节相同的两份只留一份：" + collected.entries());
        assertTrue(
                collected.notes().stream().anyMatch(note -> note.startsWith(EventCodes.NESTED_MOD_ID_COLLIDES)
                        && note.contains("payload=")
                        && note.contains("已去重只装一份")),
                "去重要留痕（这是读法重复，拒掉等于把同一个库打了两遍的制品判死）：" + collected.notes());
    }

    // ---- 夹具：与 NestedModulesRecursiveTest 同一套写法 ----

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
        Path directory = Files.createTempDirectory("same-outer-fixture");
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
