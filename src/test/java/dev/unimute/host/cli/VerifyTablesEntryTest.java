package dev.unimute.host.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.host.HostIndexJarBuilder;
import dev.unimute.preflight.host.HostNameMappings;
import dev.unimute.versions.Versions;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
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
 * {@code --verify-tables}：**一次列出哪张表、哪一维不符、期望是什么**。
 *
 * <p>缺陷形态（本类存在的原因）：索引核生成器指纹、映射表核内容 sha、补丁面核四项键，三处各说一句，
 * 出事故时得分别去三个地方查。实测那一次（1.21.1 的索引喂 1.20.1 的判据，未解析构造器 4 → 24）
 * 信息全都在，只是没人并排看过——这个入口就是把它们并排摆出来。
 *
 * <p>走的是命令行那道门（{@link CliSurface#dispatch}），不是直接调扫描器：只在扫描器上验，
 * 接不上命令行这件事就没人测得出。
 */
class VerifyTablesEntryTest {

    @Test
    void goodTablePassesAndTheSummarySaysSo(@TempDir Path directory) throws IOException {
        Path tables = Files.createDirectories(directory.resolve("tables"));
        indexJar(tables.resolve("good.jar"), directory.resolve("scratch-good"));

        Run result = run(CliSurface.VERIFY_TABLES_FLAG, tables.toString());

        assertEquals(0, result.exit(), "全部对得上时退出码必须是 0: " + result.out());
        assertTrue(result.out().contains("table kind=index path="), "每张表一行: " + result.out());
        assertTrue(result.out().contains("verdict=ok"), "对得上的表要印 ok: " + result.out());
        assertTrue(result.out().contains("mismatch=0"), "汇总要印 mismatch=0: " + result.out());
        assertTrue(result.out().indexOf("REFUSED") < 0, "没问题时不许印 REFUSED: " + result.out());
    }

    @Test
    void wrongSourceVersionIsListedWithBothSidesAndRefused(@TempDir Path directory) throws IOException {
        Path tables = Files.createDirectories(directory.resolve("tables"));
        Path stale = rewriteSourceVersion(
                indexJar(tables.resolve("from-other-version.jar"), directory.resolve("scratch-stale")), "9.99.9");

        Run result = run(CliSurface.VERIFY_TABLES_FLAG, tables.toString());

        assertEquals(1, result.exit(), "有一张表不符时退出码必须是 1: " + result.out());
        assertEquals("REFUSED", result.out().lines().findFirst().orElse(""), "判决行在前: " + result.out());
        // 判据收紧（审⑤ T5-08，两笔独立收紧的并集）：三个方向一起钉，都只认字段本身、不认「stdout 任意位置出现」。
        //   ① 原来是 `contains("refusal code=…") || contains("…码名…")`——第二个分支只要码名在任意一行
        //      （detail=、dimension=、一句提示语）就成立，「码掉进证据段」这种真缺陷恒绿；
        //   ② 码必须落在 `refusal ` 那一行的**行头**（桶/码）——报表按行头与码聚合；
        //   ③ 同一行的 ` code=<码> ` 这一格也必须在（契约 §3.1 的字段面）。
        // 而 ` clause=` 不许缺席：缺段会被下游按解析失败处理。
        String expectedCode = CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code();
        List<String> refusalLines = result.out().lines().filter(line -> line.startsWith("refusal ")).toList();
        assertFalse(refusalLines.isEmpty(), "判决行其下必须有一条逐条拒绝明细: " + result.out());
        String refusalLine = refusalLines.get(0);
        String head = refusalLine.substring("refusal ".length()).split(" ", 2)[0];
        assertTrue(head.endsWith("/" + expectedCode),
                "拒绝行的行头必须是 <桶>/<码>，别处提一嘴不算: " + refusalLine);
        assertTrue(refusalLine.contains(" code=" + expectedCode + " "),
                "同一行的 code= 必须就是登记在册的那个码（只认这一格）: " + refusalLine);
        assertTrue(refusalLine.contains(" clause="),
                "字段段必须带 clause=（契约 §3.1）：缺段会被下游按解析失败处理: " + refusalLine);

        // 一次列全：哪张表、哪一维、期望什么、实际是什么。
        assertTrue(result.out().contains("fingerprint table=" + stale + " dimension="
                        + HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION),
                "表名与维度都要印出来，读的人才定位得到: " + result.out());
        assertTrue(result.out().contains("expected=" + Versions.minecraft()) && result.out().contains("actual=9.99.9"),
                "两边的版本都要印: " + result.out());
        assertTrue(result.out().contains("dimension=generator.class.sha256"),
                "对得上的那一维也要印：只印坏的那维，读的人无从排除「生成器变了」: " + result.out());
        assertTrue(result.out().contains("verdict=mismatch"), "这张表要印 mismatch: " + result.out());
    }

    @Test
    void missingDirectoryIsAUsageErrorNotAGreenRun(@TempDir Path directory) throws IOException {
        Run result = run(CliSurface.VERIFY_TABLES_FLAG, directory.resolve("absent").toString());

        assertEquals(2, result.exit(), "路径不存在是参数错（2），不是「核过了、没问题」: " + result.out());
        assertTrue(result.out().indexOf("verify-tables tables=") < 0,
                "参数错不许印汇总行——零张表的汇总和「全部通过」长得一模一样: " + result.out());
    }

    /** 走命令行那道门：参数解析、分流、输出都算在内。 */
    private static Run run(String... args) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int exit = CliSurface.dispatch(
                        args,
                        new PrintStream(out, true, StandardCharsets.UTF_8),
                        new PrintStream(err, true, StandardCharsets.UTF_8))
                .orElseThrow(() -> new AssertionError("--verify-tables 没有被分流到自检入口"));
        return new Run(exit, out.toString(StandardCharsets.UTF_8) + err.toString(StandardCharsets.UTF_8));
    }

    private record Run(int exit, String out) {}

    /** 在 {@code scratch} 里造产物再拷进 {@code path}：扫描目录里只许有**表**，不许混着构建中间物。 */
    private static Path indexJar(Path path, Path scratch) throws IOException {
        Path directory = Files.createDirectories(scratch);
        Path clientJar = directory.resolve("client.jar");
        writeJar(clientJar, Map.of("a.class", classBytes("a")));
        Path proguard = directory.resolve("client.txt");
        Files.writeString(proguard, "net.minecraft.Alpha -> a:\n", StandardCharsets.UTF_8);
        HostNameMappings naming = HostNameMappings.fromProguardText("mojmap", proguard);
        Path product = HostIndexJarBuilder.project(clientJar, directory.resolve("out/alpha-mojmap.jar"), naming)
                .jar();
        Files.createDirectories(path.getParent());
        Files.copy(product, path);
        return path;
    }

    /** 把来源版本改掉：模拟「同一版生成器、按另一版字节建的索引」。 */
    private static Path rewriteSourceVersion(Path jar, String version) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar))) {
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
        String rewritten = properties.replaceAll(
                HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=[^\\n]*",
                HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=" + version);
        assertTrue(rewritten.contains(HostIndexJarBuilder.SOURCE_MINECRAFT_VERSION + "=" + version),
                "改写没生效，用例本身是坏的");
        entries.put(propertiesEntry, rewritten.getBytes(StandardCharsets.UTF_8));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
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
