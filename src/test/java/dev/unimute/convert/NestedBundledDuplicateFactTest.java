package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 同一外层制品夹带同一个 mod id 的多份载荷时，**留下哪一份必须写出来**。
 *
 * <p>缺陷形态：载荷清单（{@code bundledByArtifact}）每个 id 只留一个版本，实现是 {@code putIfAbsent}——
 * 第二份被吃掉，而它在任何日志里都不存在。于是「依赖由哪个版本满足」这件事不可见，读报表的人只能猜。
 * 上游（JarJar）的规则是「区间求交后取第一个命中」，不是取最高，所以这一行还必须写出**依据**。
 *
 * <p>本用例只钉「一行存在且字段齐全」：留下/丢掉哪个版本、依据是什么。版本大小的判据不在这里，
 * 它在 {@code DependencySources}/{@code VersionRange} 那一侧。
 */
class NestedBundledDuplicateFactTest {

    @Test
    void sameIdBundledTwiceLeavesOneFactLineWithKeptDroppedAndRule(@TempDir Path directory) throws IOException {
        byte[] payload = innerJar(directory, "same-lib", "1.0.0");
        Path outer = outerWithNested(directory, Map.of(
                "META-INF/jars/a.jar", payload,
                "META-INF/jars/b.jar", payload));

        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class,
                NestedModules.collect(outer),
                "同 id 同 payload 是同一个库被打了两遍，不该整件拒");

        String fact = collected.notes().stream()
                .filter(note -> note.contains("jij-same-id"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("夹带同 id 多份时必须留一行事实，实际：" + collected.notes()));
        assertTrue(fact.contains("id=same-lib"), "必须点名是哪个 id：" + fact);
        assertTrue(fact.contains("kept=1.0.0"), "必须写清留下的是哪个版本：" + fact);
        assertTrue(fact.contains("dropped="), "必须写清丢掉了哪些版本：" + fact);
        assertTrue(fact.contains("rule="), "必须写清依据（求交后声明序 / 仅此一份），不许只写「由冲突判据管」：" + fact);

        // 载荷清单本身仍然每 id 一条：事实行是**附加证据**，不改变消费方拿到的形状。
        Map<String, String> bundled = collected.bundledByArtifact().get(outer.getFileName().toString());
        assertTrue(bundled != null && bundled.containsKey("same-lib"),
                "载荷清单必须仍然回答「这个外层带了哪个版本的 same-lib」：" + collected.bundledByArtifact());
    }

    private static byte[] innerJar(Path directory, String id, String version) throws IOException {
        String descriptor = "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"version\":\"" + version
                + "\",\"name\":\"" + id + "\",\"entrypoints\":{\"main\":[\"com.example.Inner\"]}}";
        Path inner = ModJarBuilder.write(
                Files.createDirectories(directory.resolve("inner-" + version)),
                "inner.jar",
                Map.of(
                        "fabric.mod.json", descriptor.getBytes(StandardCharsets.UTF_8),
                        "com/example/Inner.class", plain("com/example/Inner")));
        return Files.readAllBytes(inner);
    }

    private static Path outerWithNested(Path directory, Map<String, byte[]> nested) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"outer-mod\",\"version\":\"1.0.0\",\"name\":\"outer\","
                                + "\"entrypoints\":{\"main\":[\"com.example.Outer\"]}}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/Outer.class", plain("com/example/Outer"));
        entries.putAll(nested);
        return ModJarBuilder.write(Files.createDirectories(directory.resolve("mod")), "outer.jar", entries);
    }

    private static byte[] plain(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
