package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 对照用例：上游「声明的变压器按顺序改字节，改不好就是失败」→ 我们「同一位置、同一顺序，
 * 失败按模组级停用并留码」。
 *
 * <p>上游依据：{@code FMLServiceProvider.java:80-83} 交出 coremod 变压器，modlauncher
 * 的 {@code ITransformer#transform} 在 define 之前跑；{@code ModFileParser.java:58-76} 读
 * {@code META-INF/coremods.json}。四条用例各只动一处，断言「只有对应那一项变」。
 */
class EarlyInterventionChainTest {

    private static final String TARGET = "net/minecraft/class_310";

    @AfterEach
    void clear() {
        EarlyTransforms.reset();
    }

    @Test
    void transformersRunInInstallOrderAndOnlyOnTheirTargets() {
        EarlyTransforms.install(List.of(
                transformer("first", TARGET, bytes -> append(bytes, (byte) 1)),
                transformer("second", TARGET, bytes -> append(bytes, (byte) 2))));

        byte[] input = {9};
        byte[] result = EarlyTransforms.apply(TARGET, input);

        assertEquals(3, result.length, "两个变压器各加一个字节");
        assertEquals(1, result[1], "登记序在前的那一个先落");
        assertEquals(2, result[2], "后登记的看见前一个的结果");
        List<String> lines = EarlyTransforms.evidenceLines();
        assertTrue(lines.get(0).startsWith("early-transform chain=installed count=2"), "安装行必须在最前: " + lines);
        assertTrue(lines.get(1).contains("order=0 id=first"), "第一行是登记序 0: " + lines);
        assertTrue(lines.get(2).contains("order=1 id=second"), "第二行是登记序 1: " + lines);
    }

    @Test
    void aClassNobodyTargetsComesBackAsTheSameArray() {
        EarlyTransforms.install(List.of(transformer("only", TARGET, bytes -> append(bytes, (byte) 1))));
        byte[] input = {7};

        byte[] untouched = EarlyTransforms.apply("net/minecraft/class_9999", input);

        assertSame(input, untouched, "没声明这个类时必须原样返回同一个数组：拷贝一份会让「零作用」看起来像一次改写");
        assertTrue(EarlyTransforms.evidenceLines().stream().noneMatch(line -> line.contains("class_9999")),
                "没改过的类不许留改写行: " + EarlyTransforms.evidenceLines());
    }

    @Test
    void aThrowingTransformerIsDisabledAndTheRestStillApply() {
        EarlyTransforms.install(List.of(
                transformer("broken", TARGET, bytes -> {
                    throw new IllegalStateException("u314: transformer exploded");
                }),
                transformer("healthy", TARGET, bytes -> append(bytes, (byte) 4))));

        byte[] result = EarlyTransforms.apply(TARGET, new byte[] {1});

        assertEquals(2, result.length, "坏的那个被停用，好的那个照旧生效");
        assertEquals(4, result[1], "生效的必须是好的那个");
        assertTrue(EarlyTransforms.disabled().contains("broken"), "抛出的变压器要进停用集合");
        assertTrue(EarlyTransforms.evidenceLines().stream().anyMatch(line -> line.contains("id=broken")
                        && line.contains("code=" + EarlyTransforms.THREW)),
                "停用必须留码与证据: " + EarlyTransforms.evidenceLines());
        // 再跑一次同一个类：停用是持久的，不再重复抛。
        byte[] again = EarlyTransforms.apply(TARGET, new byte[] {1});
        assertEquals(2, again.length, "停用之后不再参与，类字节仍由其余变压器产出");
    }

    @Test
    void duplicateTransformerIdsAreRejected() {
        EarlyTransforms.install(List.of(transformer("same", TARGET, bytes -> bytes)));
        IllegalArgumentException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> EarlyTransforms.install(List.of(transformer("same", TARGET, bytes -> bytes))));
        assertTrue(refused.getMessage().contains("same"), "要点名重复的 id: " + refused.getMessage());
    }

    @Test
    void coreModDeclarationsAreReadAndSorted(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, "probe.jar", """
                {
                  "zeta": "coremods/zeta.js",
                  "alpha": "coremods/alpha.js"
                }
                """);

        CoreMods.Result result = CoreMods.read(jar, "probe.jar");

        assertTrue(result.clean(), "合法声明必须读得出来: " + result.problemDetail());
        assertEquals(2, result.declarations().size(), "两条都要读到");
        assertEquals("alpha", result.declarations().get(0).name(), "按名字排序，输出确定性不靠 map 的迭代序");
        assertEquals("coremods/alpha.js", result.declarations().get(0).scriptPath());
        assertEquals("probe.jar", result.declarations().get(0).artifact());
    }

    @Test
    void anArtifactWithoutTheKeyDeclaresNothing(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, "plain.jar", null);

        CoreMods.Result result = CoreMods.read(jar, "plain.jar");

        assertTrue(result.clean(), "没有这个键不是缺陷");
        assertTrue(result.declarations().isEmpty(), "没有这个键就是零条声明");
        assertNull(result.problemCode(), "不许给出码——那会把「没声明」印成「读不懂」");
    }

    @Test
    void aMalformedDeclarationIsUnreadableNotAbsent(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, "broken.jar", "{\"no_end\": \"coremods/x.js\"");

        CoreMods.Result result = CoreMods.read(jar, "broken.jar");

        assertFalse(result.clean(), "坏 JSON 必须与「没有这个键」分开");
        assertEquals(CoreMods.DECLARATION_UNREADABLE, result.problemCode(), "码要指明是「读不懂」这一档");
        assertFalse(result.problemDetail().isBlank(), "读不懂要带原文/异常的说明");
    }

    // ---------------------------------------------------------------- fixtures

    private static EarlyTransforms.Transformer transformer(
            String id, String target, java.util.function.UnaryOperator<byte[]> body) {
        return new EarlyTransforms.Transformer() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Set<String> targets() {
                return Set.of(target);
            }

            @Override
            public byte[] apply(String internalName, byte[] bytes) {
                return body.apply(bytes);
            }
        };
    }

    private static byte[] append(byte[] bytes, byte extra) {
        byte[] grown = java.util.Arrays.copyOf(bytes, bytes.length + 1);
        grown[bytes.length] = extra;
        return grown;
    }

    private static Path jar(Path directory, String name, String coreModsJson) throws IOException {
        Path jar = directory.resolve(name);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write("{\"schemaVersion\":1,\"id\":\"corprobe\",\"version\":\"1.0.0\"}"
                    .getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            if (coreModsJson != null) {
                out.putNextEntry(new ZipEntry("META-INF/coremods.json"));
                out.write(coreModsJson.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return jar;
    }
}
