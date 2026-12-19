package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.versions.Versions;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 索引的**来源维度**：同一版生成器产出的、给另一版 Minecraft 建的索引，不许当基准。
 *
 * <p>缺陷形态（实测踩到的那一次）：拿 1.21.1 的索引喂 1.20.1 的判据，未解析构造器从 4 条涨到 24 条，
 * 而结论集体指向模组。当时的自证只看生成器指纹与格式——**两样全对**，因为产它的是同一版生成器；
 * 错的只有「字节是哪一版」。所以「生成器指纹」与「来源指纹」是两条轴，缺一条就只能解释一半。
 *
 * <p>本用例把来源版本改错，断言四件事：带登记在册的码拒；拒绝行写明两边的版本；写明两边的指纹；
 * 以及错误的那一份连档案状态都不是 {@code PRESENT}（三态与拒绝判据必须是同一份）。
 */
class HostIndexSourceVersionRefusalTest {

    @Test
    void indexBuiltForAnotherMinecraftVersionIsRefusedWithBothVersionsAndFingerprints(@TempDir Path directory)
            throws IOException {
        String expectedVersion = Versions.minecraft();
        String otherVersion = "9.99.9".equals(expectedVersion) ? "1.21.1" : "9.99.9";
        Path foreign = rewriteSourceVersion(indexJar(directory), directory.resolve("from-other-version.jar"), otherVersion);

        HostIndexProvenanceMismatch refused = assertThrows(
                HostIndexProvenanceMismatch.class,
                () -> JarInjectionTargetRegistry.fromHostJar(foreign),
                "来源版本对不上的索引不许当基准：拿它判出来的结论会集体指向模组");

        LoadRefusal refusal = refused.refusal();
        assertEquals(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code(), refusal.code(),
                "必须是登记在册的码，不许是裸字符串");
        assertTrue(refusal.detail().contains("dimension=" + HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION)
                        && refusal.detail().contains("expected=" + expectedVersion)
                        && refusal.detail().contains("actual=" + otherVersion),
                "拒绝行必须把两边的版本并排写出来，否则读的人不知道该重建哪一版: " + refusal.detail());
        assertTrue(refusal.detail().contains("dimension=generator.class.sha256")
                        && refusal.detail().contains(HostIndexJarBuilder.generatorFingerprint()),
                "拒绝行必须带生成器指纹这一侧，读的人才能排除「生成器变了」: " + refusal.detail());
        assertTrue(refusal.detail().contains("source.jar.sha256="),
                "拒绝行必须带这份索引的建源指纹，否则「我验的是哪一份」说不清: " + refusal.detail());
        assertTrue(refusal.detail().contains(foreign.getFileName().toString()),
                "拒绝行必须能定位到是哪一份索引: " + refusal.detail());

        assertEquals(
                HostIndexJarBuilder.ProvenanceState.FOREIGN,
                HostIndexJarBuilder.provenanceState(foreign),
                "三态与拒绝判据必须是同一份：拒绝它却印 present，归因行就会替一份过期索引背书");
    }

    /**
     * 没写来源版本（这一格加上之前产出的产物）的处置：**不拒，但也绝不当通过**。
     *
     * <p>把它折成两种都在撒谎：当成对上，等于替一份证明不了来源的索引背书；当成不符而拒，会把字节完全
     * 正常、只是产在加这一格之前的老产物一起判死。所以它单列 {@code absent}，由自检入口与归因行如实印出来。
     */
    @Test
    void indexWithoutItsSourceVersionIsReportedAsAbsentRatherThanPassingQuietly(@TempDir Path directory)
            throws IOException {
        Path stripped = rewriteSourceVersion(indexJar(directory), directory.resolve("no-version.jar"), null);
        Map<String, String> properties = HostIndexJarBuilder.provenanceIfPresent(stripped).orElseThrow();

        HostIndexJarBuilder.ProvenanceCheck versionAxis = HostIndexJarBuilder.provenanceChecks(properties).stream()
                .filter(check -> check.dimension().equals(HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION))
                .findFirst()
                .orElseThrow();
        assertEquals(HostIndexJarBuilder.ProvenanceCheck.State.ABSENT, versionAxis.state(),
                "没写就是没写：既不是对上，也不是不符");
        assertTrue(!versionAxis.ok() && !versionAxis.refuses(),
                "absent 必须「不算对得上、但不拒」——折成任何一头都在撒谎");
        assertTrue(versionAxis.describe().contains("state=absent"),
                "读数里必须印出 absent，读的人才看得见这份索引证明不了来源: " + versionAxis.describe());

        JarInjectionTargetRegistry registry = JarInjectionTargetRegistry.fromHostJar(stripped);
        assertEquals(JarInjectionTargetRegistry.ProvenanceState.PRESENT, registry.indexProvenance().provenance(),
                "老产物仍可消费：它没有「写了但对不上」的问题，只有「没写」的缺口，另有自检入口去印");
    }

    /** 三条轴逐条印出来（自检入口读的就是这份清单）。 */
    @Test
    void checksListEveryAxisWithItsExpectedValue(@TempDir Path directory) throws IOException {
        Map<String, String> properties = HostIndexJarBuilder
                .provenanceIfPresent(indexJar(directory))
                .orElseThrow();

        List<String> described = HostIndexJarBuilder.provenanceChecks(properties).stream()
                .map(HostIndexJarBuilder.ProvenanceCheck::describe)
                .toList();

        assertEquals(3, described.size(), "格式 / 生成器指纹 / 来源版本，一条都不许少: " + described);
        assertTrue(described.get(0).startsWith("dimension=format state=match expected=" + HostIndexJarBuilder.INDEX_FORMAT),
                "每一行都要带期望值，只印实际值等于让人自己猜标准: " + described);
        assertTrue(HostIndexJarBuilder.provenanceChecks(properties).stream()
                        .allMatch(HostIndexJarBuilder.ProvenanceCheck::ok),
                "当前生成器产出的索引三条轴都该对得上: " + described);
    }

    /** 造一份**当前生成器**产出的索引 jar：混淆客户端 jar + 一份 ProGuard 文本 → 投影。 */
    private static Path indexJar(Path directory) throws IOException {
        Path clientJar = directory.resolve("client.jar");
        writeJar(clientJar, Map.of("a.class", classBytes("a")));
        Path proguard = directory.resolve("client.txt");
        Files.writeString(proguard, "net.minecraft.Alpha -> a:\n", StandardCharsets.UTF_8);
        HostNameMappings naming = HostNameMappings.fromProguardText("mojmap", proguard);

        return HostIndexJarBuilder.project(clientJar, directory.resolve("out/alpha-mojmap.jar"), naming)
                .jar();
    }

    /**
     * 把来源版本改成另一版（{@code null} 表示整行删掉）：模拟「同一版生成器、不同版本的索引」。
     */
    private static Path rewriteSourceVersion(Path source, Path target, String version) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(source))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                List<byte[]> chunks = new ArrayList<>();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = zip.read(buffer)) > 0) {
                    chunks.add(java.util.Arrays.copyOf(buffer, read));
                }
                int total = chunks.stream().mapToInt(chunk -> chunk.length).sum();
                byte[] content = new byte[total];
                int offset = 0;
                for (byte[] chunk : chunks) {
                    System.arraycopy(chunk, 0, content, offset, chunk.length);
                    offset += chunk.length;
                }
                entries.put(entry.getName(), content);
            }
        }
        String propertiesEntry = "META-INF/unimute-host-index.properties";
        String properties = new String(entries.get(propertiesEntry), StandardCharsets.UTF_8);
        String rewritten;
        if (version == null) {
            rewritten = properties.lines()
                    .filter(line -> !line.startsWith(HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "="))
                    .reduce("", (left, right) -> left + right + "\n");
            assertTrue(!rewritten.contains(HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "="),
                    "改写没生效，用例本身是坏的");
        } else {
            rewritten = properties.replaceAll(
                    HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=[^\\n]*",
                    HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=" + version);
            assertTrue(rewritten.contains(HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=" + version),
                    "改写没生效，用例本身是坏的: " + properties);
        }
        entries.put(propertiesEntry, rewritten.getBytes(StandardCharsets.UTF_8));

        Files.createDirectories(target.getParent() == null ? Path.of(".") : target.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return target;
    }

    private static void writeJar(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
    }

    private static byte[] classBytes(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
