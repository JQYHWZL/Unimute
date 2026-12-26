package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.io.OutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * R5：垫片前缀的「未列版本回退策略」由 {@code shim-lines.properties} 的 {@code fallback} 键给出，
 * 不在 {@link HostClassLoader} 里硬编码回退分支；且未列版本仍不因此获得 {@code net/neoforged/}。
 */
class ShimLineFallbackConfigTest {

    private static final String NEOFORGED_SHIM_CLASS = "net.neoforged.neoforge.common.IOUtilities";

    private static Properties loadConfig() throws Exception {
        Properties props = new Properties();
        try (InputStream in = HostClassLoader.class.getResourceAsStream(
                "/dev/unimute/host/shim-lines.properties")) {
            assertNotNull(in, "shim-lines.properties 必须在运行时 classpath 上");
            props.load(in);
        }
        return props;
    }

    @Test
    void unlistedVersionUsesTheConfiguredFallbackNotAHardcodedBranch(@TempDir Path directory) throws Exception {
        Properties props = loadConfig();
        String fallback = props.getProperty("fallback");
        assertNotNull(fallback, "shim-lines.properties 必须显式声明 fallback 键");

        List<String> expected;
        if ("@base".equals(fallback.trim())) {
            List<String> base = new ArrayList<>();
            for (String token : props.getProperty("base").split(",")) {
                if (!token.isBlank()) {
                    base.add(token.trim());
                }
            }
            expected = List.copyOf(base);
        } else {
            List<String> direct = new ArrayList<>();
            for (String token : fallback.split(",")) {
                if (!token.isBlank()) {
                    direct.add(token.trim());
                }
            }
            expected = List.copyOf(direct);
        }

        // 1.20.6 与 1.21.4 均未单列 line.*：结果必须等于配置里的 fallback，而不是 Java 写死的表。
        assertEquals(expected, HostClassLoader.shimPrefixesFor("1.20.6"));
        assertEquals(expected, HostClassLoader.shimPrefixesFor("1.21.4"));
        // 在 fallback=@base 时也不含 net/neoforged/（配置被改成含 neoforged 时上面等式仍会先红）。
        assertFalse(HostClassLoader.shimPrefixesFor("1.21.4").contains("net/neoforged/"),
                "fallback=@base 下未列版本线不得获得 1.21.1 专属垫片前缀");

        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), ClassLoader.getPlatformClassLoader(), "1.21.4")) {
            assertThrows(ClassNotFoundException.class,
                    () -> host.loadClass(NEOFORGED_SHIM_CLASS),
                    "未列版本线回退到 fallback 后仍不许解析到 net/neoforged 垫片类");
        }
        assertTrue(HostClassLoader.shimPrefixesFor("1.21.1").contains("net/neoforged/"),
                "单列的 1.21.1 线仍须含 net/neoforged/，不受 fallback 影响");
    }

    private static Path emptyHostJar(Path jar) throws Exception {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
