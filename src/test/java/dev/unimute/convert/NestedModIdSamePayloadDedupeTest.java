package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.EventCodes;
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
 * 同一父制品里同一个 mod id 出现两处：<b>payload 逐字节相同就去重、不同才拒</b>。
 *
 * <p>此前这条判据只看来源（{@code 外层!/内层}）是否不同，完全不看 payload —— 于是「同一个内嵌库被打了两遍」
 * （随包带的 API 库很常见）与外层描述符撞上时会被判成制品写重、整件拒绝。玩家看到的是「你的模组写错了」，
 * 而实际上那两份是同一份字节，去重即可。
 *
 * <p>两条用例必须成对：只测去重，会把「真撞车」也放过；只测拒，就没证明重复读法不再误杀。
 *
 * <p>2026-12-20 起判重分界线再收一档：<b>只有外层自己参与同 id 才是制品缺陷</b>。两份不同载荷都落在
 * 内嵌层是打包常态（create-fabric 一件里 14 个 id 在 depth 1 与 depth ≥2 同时出现，另有 14 组同深度冲突），
 * 拒掉它们等于把最常见的打包形态判死。所以本类第二条用例的期望从「拒绝」翻成「选一份 + 留痕」，
 * 而真撞车那一档改由外层参与来证（见 {@code NestedModIdCollisionTest}）。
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
     * 两份不同载荷都落在<b>内嵌层</b>：按最浅层优先选一份、留痕，**不拒**。
     *
     * <p>这一档此前拒（{@code MOD_ID_DECLARED_TWICE}）。翻过来的依据不是「放宽」，而是判据换了一个更准的
     * 分界：外层自己没参与时，这不是「制品把 id 写重了」，而是「夹带里两份不同版本的同一个库」——
     * 上游打包常态。拒掉它，玩家看到的是「加载器拒了我的模组」，而模组本身在主流加载器上是能起的。
     * 真写重那一档（外层自己也声明同一 id）仍然整件拒绝，由 {@code NestedModIdCollisionTest} 钉住。
     */
    @Test
    void twoDifferentNestedPayloadsWithTheSameIdKeepOneAndNameBothHashes(@TempDir Path directory)
            throws IOException {
        byte[] first = innerJar(directory, "same-mod", "1.0.0");
        byte[] second = innerJar(directory, "same-mod", "2.0.0");
        Path outer = outerWithNested(directory, Map.of(
                "META-INF/jars/a.jar", first,
                "META-INF/jars/b.jar", second));

        NestedModules.Result result = NestedModules.collect(outer);

        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class, result,
                () -> "外层没参与同 id 的碰撞是嵌套常态，不许整件拒绝：" + result);
        assertEquals(
                1,
                collected.entries().stream().filter(entry -> entry.modId().equals("same-mod")).count(),
                "同一个 id 只许装一份（按最浅层优先），不能两份都进装配：" + collected.entries());
        String collision = collected.notes().stream()
                .filter(note -> note.startsWith(EventCodes.NESTED_MOD_ID_COLLIDES))
                .filter(note -> note.contains("id=same-mod"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("嵌套同 id 必须留痕，不许静默选一份：" + collected.notes()));
        assertTrue(
                collision.contains("nested-same-id"),
                () -> "留痕要写明这是「内嵌层同 id」那一族，而不是外层写重：" + collision);
        assertTrue(
                collision.contains("sha256") || collision.contains("payloads="),
                () -> "两份载荷的摘要都要在行里，玩家才知道我们做过选择：" + collision);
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
