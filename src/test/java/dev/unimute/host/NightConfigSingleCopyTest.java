package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertSame;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * night-config 只允许一份定义：create-fabric / createaddition 的 jar-in-jar 里带着
 * {@code com_electronwill_night-config_core}、{@code _toml} 嵌套模组（{@code core-3.6.3.jar} /
 * {@code toml-3.6.3.jar}），而宿主自己的入口 jar 里已经按上游 3.6.4 源码整族编入同一批 FQN。
 *
 * <p>模组装载器对 {@code com/electronwill/**} child-first 时，模组代码拿到的是嵌套件那份 {@code Class}，
 * 宿主垫片（{@code ForgeConfigSpec} / {@code ConfigFileTypeHandler}）拿到的却是入口 jar 那份：
 * {@code isInstance} 失败、静态状态（{@code TomlFormat} 的单例表）分裂。判据必须落在
 * {@link HostClassLoader#identityOwned(String)} 同一处，且宿主答得上时模组那份不上场。
 */
class NightConfigSingleCopyTest {

    private static final String CONFIG = "com.electronwill.nightconfig.core.Config";

    @Test
    void modBundledNightConfigIsNotASecondDefinition(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(CONFIG, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> expected = NightConfigSingleCopyTest.class.getClassLoader().loadClass(CONFIG);
            Class<?> hostSide = host.loadClass(CONFIG);
            Class<?> modSide = mod.load(CONFIG);

            assertSame(expected, hostSide, "宿主这一侧必须是入口 jar 编译进去的那份 night-config");
            assertSame(expected, modSide,
                    "模组嵌套件里的 night-config 不许成为第二份定义：isInstance 与静态状态必须落在同一个 Class 上");
        }
    }

    private static Path jar(Path jar, Map<String, byte[]> classes) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    private static Path emptyHostJar(Path jar) throws IOException {
        return jar(jar, Map.of());
    }
}
