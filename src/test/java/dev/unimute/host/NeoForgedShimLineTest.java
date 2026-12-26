package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code net/neoforged/**} 垫片按**目标版本线**开关：1.21.1 线启用，1.20.1 线不启用。
 *
 * <p>为什么必须是版本相关的：1.20.1 的 NeoForge 制品仍然是 {@code net.minecraftforge} 包名
 * （见 {@code tools/classgate/shims/neoforged/README.md}），把 {@code net/neoforged/} 塞进 1.20.1 的
 * 垫片前缀表等于给 1.20.1 目标发一份「可解析」的假象——装不上会被写成装上。
 * 反过来 1.21.1 线要用 {@code net/neoforged/**} 作答，那条线不启用就是逐类
 * {@code HOST_CLASS_ABSENT}。
 */
class NeoForgedShimLineTest {

    private static final String NEOFORGED_SHIM_CLASS = "net.neoforged.neoforge.common.IOUtilities";

    @Test
    void a1201TargetCannotResolveANeoForgedShimClass(@TempDir Path directory) throws IOException {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));

        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), ClassLoader.getPlatformClassLoader(), "1.20.1")) {
            assertTrue(!HostClassLoader.shimPrefixesFor("1.20.1").contains("net/neoforged/"),
                    "1.20.1 的垫片前缀表里不许出现 net/neoforged/");
            ClassNotFoundException absent = assertThrows(ClassNotFoundException.class,
                    () -> host.loadClass(NEOFORGED_SHIM_CLASS),
                    "1.20.1 目标解析不到 net/neoforged 垫片类：这条线根本没有 NeoForge 命名空间");
            assertTrue(absent.getMessage().contains("net.neoforged.neoforge.common.IOUtilities"),
                    "缺类行必须点名被请求的类: " + absent.getMessage());
        }
    }

    @Test
    void a1211TargetResolvesANeoForgedShimClassFromOurOwnBytes(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));

        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), ClassLoader.getPlatformClassLoader(), "1.21.1")) {
            assertTrue(List.of("net/neoforged/").equals(
                            HostClassLoader.shimPrefixesFor("1.21.1")
                                    .subList(HostClassLoader.shimPrefixesFor("1.21.1").size() - 1,
                                            HostClassLoader.shimPrefixesFor("1.21.1").size())),
                    "1.21.1 的垫片前缀表必须在基准表之后多出 net/neoforged/");
            Class<?> resolved = host.loadClass(NEOFORGED_SHIM_CLASS);
            assertNotNull(resolved, "1.21.1 目标必须能从我们自己的字节里定义 net/neoforged 垫片类");
            assertSame(host, resolved.getClassLoader(),
                    "垫片类必须由宿主类加载器定义：另一个定义者会让 instanceof 当场失效");
        }
    }

    private static Path emptyHostJar(Path jar) throws IOException {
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
