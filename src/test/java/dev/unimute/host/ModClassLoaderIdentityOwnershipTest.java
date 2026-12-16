package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * 模组自带「身份族」同名类时，**不许** child-first 自己 define 一份。
 *
 * <p>这是「一个名字一个定义者」的第二形态：第一种是宿主与应用加载器各 define 一份（`#816` 修的）；
 * 第二种是 {@link ModClassLoader#loadClass} 对**模组自己携带的类**一律 child-first——只要模组 jar 里带了
 * {@code net/fabricmc/api/ModInitializer}，模组加载器就会自己 define 一份，于是模组侧对宿主交出去的对象的强转
 * 又是「两个名字一模一样的 {@code ClassCastException}」。
 *
 * <p>判据只能有一份：{@link HostClassLoader#identityOwned(String)}。两条判据分处两地时，会出现
 * 「宿主认为模组不许覆盖、模组加载器却让它覆盖」——两边各自自洽、结果分叉。
 *
 * <p>反向也要钉住：{@code net/fabricmc/fabric/**} 属模组优先族，模组自带时必须仍由模组赢
 * （`#807` 的结论，不许被这次改动推翻）。
 */
class ModClassLoaderIdentityOwnershipTest {

    @Test
    void modCarriedIdentityInterfaceIsStillOurs(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("net.fabricmc.api.ModInitializer", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> ours = host.loadClass("net.fabricmc.api.ModInitializer");
            Class<?> modSide = mod.load("net.fabricmc.api.ModInitializer");

            assertSame(ours, modSide,
                    "模组自带同名入口接口时也必须用我们那份：两份定义会让模组侧的强转抛名字一模一样的 CCE");
            assertNotSame(mod, modSide.getClassLoader(),
                    "模组加载器不许自己 define 身份族：`identity-class-from-mod` 只该出现在我们没垫的类上");
            assertTrue(modSide.isInterface(), "拿到的是我们那份接口，不是模组 jar 里那个合成的类");
        }
    }

    @Test
    void modCarriedFabricApiClassStillComesFromTheMod(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("net.fabricmc.fabric.api.biome.v1.BiomeSelectors", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> loaded = mod.load("net.fabricmc.fabric.api.biome.v1.BiomeSelectors");

            assertSame(mod, loaded.getClassLoader(),
                    "模组优先族必须仍由模组赢（#807 的结论），这次改动不许推翻它");
            assertEquals(0, loaded.getDeclaredMethods().length,
                    "模组那份只有构造器；垫片那份有 12 个静态方法——方法表证明拿到的不是我们的桩");
        }
    }

    /**
     * 我们没垫的身份族类：模组自带的是唯一一份，必须让它用（否则整包 mixin 库这类合法形态会直接缺类）。
     *
     * <p>这一格是「先问宿主」的代价：没有它，`org/spongepowered/**` 下我们没实现的那批类会让模组
     * {@code NoClassDefFoundError}——那是我们造成的误伤，不是模组的缺陷。
     */
    @Test
    void identityClassWeDoNotProvideFallsBackToTheModsOwnCopy(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("net.minecraft.modbundled.Vanilla", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> loaded = mod.load("net.minecraft.modbundled.Vanilla");
            assertSame(mod, loaded.getClassLoader(),
                    "宿主没有这个类时，模组自带的那一份就是唯一的答案；这时 child-first 是对的");
        }
    }

    /** 一个合法的空宿主 jar：只有清单，没有类条目（本条用例只验「谁 define」，不验宿主字节从哪来）。 */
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
