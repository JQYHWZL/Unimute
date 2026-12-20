package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * 同一父制品里同一个 mod id 出现两处：<b>payload 逐字节相同就去重；不同则按最浅层优先选一份并留痕</b>。
 *
 * <p>此前这条判据只看来源（{@code 外层!/内层}）是否不同，完全不看 payload —— 于是「同一个内嵌库被打了两遍」
 * （随包带的 API 库很常见）与外层描述符撞上时会被判成制品写重、整件拒绝。玩家看到的是「你的模组写错了」，
 * 而实际上那两份是同一份字节，去重即可。
 *
 * <p>两条用例必须成对：只测「同字节去重」，会把「两份不同版本」也放过；只测「不同版本选一份」，
 * 就没证明同一份字节的重复读法不再误杀。外层自己参与撞车那一条在
 * {@link NestedModIdDeclaredTwiceTest}（仍是整件拒）。
 */
class NestedModIdSamePayloadDedupeTest {

    @Test
    void twoCopiesOfTheSamePayloadAreDedupedWithATraceableNote(@TempDir Path directory) throws IOException {
        byte[] payload = innerJar(directory, "same-mod", "1.0.0");
        Path outer = outerWithNested(directory, Map.of(
                "META-INF/jars/a.jar", payload,
                "META-INF/jars/b.jar", payload));

        NestedModules.Result result = NestedModules.collect(outer);

        NestedModules.Result.Collected collected =
                assertInstanceOf(NestedModules.Result.Collected.class, result,
                        () -> "同 id 同 payload 是同一个库被打了两遍，不该按制品缺陷整件拒：" + result);
        List<NestedModules.Entry> sameId = collected.entries().stream()
                .filter(entry -> entry.modId().equals("same-mod"))
                .toList();
        assertEquals(1, sameId.size(), () -> "去重之后只留一份进装配，实际条目：" + collected.entries());

        String dedupeNote = collected.notes().stream()
                .filter(note -> note.startsWith("NESTED_MOD_ID_COLLIDES") && note.contains("kept="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("去重必须留一行可追溯的观测（kept/dropped），实际：" + collected.notes()));
        assertTrue(dedupeNote.contains("dropped="), "丢掉了哪一份要写出来，否则「我们做过选择」在报表里看不见：" + dedupeNote);
        assertTrue(dedupeNote.contains("same-mod"), () -> dedupeNote);
    }

    /**
     * 两份不同载荷的内嵌层撞同一个 id：<b>按最浅层优先选一份并留痕，不拒整件</b>。
     *
     * <p>方向翻转过一次（2026-12-20）：递归展开之后「同一库被两个上游模块各带一份、版本不同」是
     * create-fabric 这类制品的常态（一件里 23 个 id 各带多份），拒掉它等于把最常见的打包形态判死。
     * 判据的分界线落在**外层自己有没有参与**：外层自己也被写重了仍是制品缺陷
     * （{@link NestedModIdDeclaredTwiceTest} 钉那一条），夹带内部的多版本按规则选一份。
     */
    @Test
    void twoDifferentPayloadsWithTheSameIdKeepOneAndNameTheDroppedHash(@TempDir Path directory) throws IOException {
        byte[] first = innerJar(directory, "same-mod", "1.0.0");
        byte[] second = innerJar(directory, "same-mod", "2.0.0");
        Path outer = outerWithNested(directory, Map.of(
                "META-INF/jars/a.jar", first,
                "META-INF/jars/b.jar", second));

        NestedModules.Result result = NestedModules.collect(outer);

        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class, result,
                () -> "夹带内部的两份不同载荷不是制品缺陷，不能整件拒：" + result);
        assertEquals(
                1,
                collected.entries().stream().filter(entry -> entry.modId().equals("same-mod")).count(),
                () -> "运行期只能装一份，去重后只剩一条：" + collected.entries());
        String resolution = collected.notes().stream()
                .filter(note -> note.contains("nested-same-id"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("选了一份就要留痕（kept/dropped/rule）：" + collected.notes()));
        assertTrue(resolution.contains("payloads="), "两份载荷的摘要都要点名，玩家才知道该删哪一份：" + resolution);
        assertTrue(resolution.contains("dropped="), () -> resolution);
        assertTrue(resolution.contains("rule="), () -> resolution);
    }

    /** 内嵌载荷：一份带描述符与一个类的小 jar（内容随版本串变化，用来造「不同 payload」）。 */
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
