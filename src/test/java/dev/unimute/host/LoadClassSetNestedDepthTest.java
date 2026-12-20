package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.corpus.RealCorpus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 类集合必须下钻到**第 2 层**嵌套容器：那一层的类在制品里，就不许答 {@code Absent}。
 *
 * <h2>为什么这条用例存在</h2>
 *
 * <p>2026-12-20 之前 {@code LoadClassSet.ofJar} 只遍历一次 {@code nestedJars()}，于是
 * {@code create.jar!/META-INF/jarjar/mixinextras-forge-0.4.1.jar!/META-INF/jars/MixinExtras-0.4.1.jar}
 * 里的 126 个类（{@code Operation}、{@code WrapOperationRuntime}、{@code sugar/*}）全部查不到，
 * 而 {@code Absent} 的语义是「枚举过的容器都成功、确实不在」——**把视野缺口答成事实**，
 * 下游就会把「模组缺依赖」判成结论。这不是能力缺口，是我们的判据错。
 *
 * <h2>两层证据</h2>
 *
 * <ol>
 *   <li>合成夹具：{@code outer!/META-INF/jars/mid.jar!/META-INF/jars/inner.jar} 里放两个类，
 *       断言它们 {@link LoadClassSet.Lookup.Found} 且位置指到那一层容器；</li>
 *   <li>真实制品 {@code create-fabric-6.0.8.1}：{@code Operation} 必须 {@code Found}，
 *       并给出「第 2 层容器里的类有多少条进了集合」的读数。</li>
 * </ol>
 *
 * <p>语料缺席按 {@link RealCorpus#require1201()} 的规矩**红**（那一族不留「静默跳过」的口子）。
 */
class LoadClassSetNestedDepthTest {

    @Test
    void classTwoLevelsDeepIsFoundWithItsContainer(@TempDir Path directory) throws IOException {
        Path jar = twoLevelJar(directory);

        LoadClassSet set = LoadClassSet.ofJar(jar);
        LoadClassSet.Lookup deep = set.lookup("deep/pkg/Deep");
        LoadClassSet.Lookup shallow = set.lookup("shallow/Shallow");

        LoadClassSet.Entry deepEntry = assertInstanceOf(LoadClassSet.Lookup.Found.class, deep,
                "第 2 层容器里的类必须查得到；答 Absent 就是把我们的视野缺口说成「不存在」").entry();
        assertTrue(deepEntry.location().contains("META-INF/jars/mid.jar!/META-INF/jars/inner.jar"),
                "位置要指到真正装它的那一层：" + deepEntry.location());
        assertEquals("deep/pkg/Deep.class", deepEntry.entry(), "entry 是相对容器的条目名，容器位置在 location 里");

        assertInstanceOf(LoadClassSet.Lookup.Found.class, shallow, "第 1 层照旧要答在");
    }

    @Test
    void everyClassOfTheSecondLevelContainerEntersTheSet(@TempDir Path directory) throws IOException {
        Path jar = twoLevelJar(directory);
        LoadClassSet set = LoadClassSet.ofJar(jar);

        long fromInner = set.byContainer().entrySet().stream()
                .filter(container -> container.getKey().endsWith("META-INF/jars/inner.jar"))
                .mapToLong(container -> container.getValue().size())
                .sum();
        assertEquals(2, fromInner, "inner.jar 里两个类都要进集合，一个都不许漏");
        assertEquals(3, set.byContainer().size(),
                "三个容器：外层 + mid + inner；少一层就是这次要修的那个缺陷");
    }

    /**
     * 真实制品：{@code create-fabric-6.0.8.1} 的 {@code wrapoperation/Operation}。
     *
     * <p>读数一起打出来：这个类所在的那一层 jar 里共有多少类进了集合——它同时证明「不是只有这一个类碰巧进来」。
     */
    @Test
    void realCreateFabricResolvesMixinExtrasOperation() throws IOException {
        Path corpus = RealCorpus.require1201();
        Path jar = RealCorpus.requireArtifact(corpus, "create-fabric-6.0.8.1+build.1744-mc1.20.1.jar");

        LoadClassSet set = LoadClassSet.ofJar(jar);
        LoadClassSet.Lookup operation = set.lookup("com/llamalad7/mixinextras/injector/wrapoperation/Operation");

        LoadClassSet.Entry entry = assertInstanceOf(LoadClassSet.Lookup.Found.class, operation,
                "create-fabric 把 mixinextras 放在第 2 层（外层!/META-INF/jars/<lib>.jar!/META-INF/jars/<inner>.jar），"
                        + "Operation 必须解析出来").entry();
        assertTrue(entry.location().contains("mixinextras"),
                "位置要指到 mixinextras 那一层：" + entry.location());

        long fromSameContainer = set.byContainer().getOrDefault(entry.location(), java.util.Map.of()).size();
        System.out.println("LOADCLASSSET depth2 container=" + entry.location() + " classes=" + fromSameContainer
                + " operation=" + entry.entry());
        assertTrue(fromSameContainer >= 100,
                "同一层容器里的类应当成批进来（真实值是 126 上下），实际 " + fromSameContainer
                        + "：太少说明只捞到了个别条目");
    }

    /** 外层 + 两层嵌套：{@code outer!/META-INF/jars/mid.jar!/META-INF/jars/inner.jar!/…}。 */
    private static Path twoLevelJar(Path directory) throws IOException {
        byte[] inner = zip(java.util.Map.of(
                "deep/pkg/Deep.class", new byte[] {1, 2, 3},
                "deep/pkg/Other.class", new byte[] {4, 5, 6}));
        byte[] mid = zip(java.util.Map.of(
                "META-INF/jars/inner.jar", inner,
                "mid/pkg/Mid.class", new byte[] {7}));
        byte[] outer = zip(java.util.Map.of(
                "META-INF/jars/mid.jar", mid,
                "shallow/Shallow.class", new byte[] {8},
                "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8)));
        Path jar = directory.resolve("nested-depth.jar");
        Files.write(jar, outer);
        return jar;
    }

    private static byte[] zip(java.util.Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(buffer)) {
            for (java.util.Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return buffer.toByteArray();
    }
}
