package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.IdentityAnchors;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 平台可见性：上游 Forge / NeoForge 运行时没有 {@code net.fabricmc.loader.api.FabricLoader}。
 *
 * <p>BadOptimizations 的 {@code PlatformMethods.find()} 就是按「FabricLoader 类在不在」判平台的：
 * 我们一个进程里同时装着两边垫片，若不按制品来源格式收口，Forge 制品会走 Fabric 分支。
 * 这里钉住三条：Forge 线制品看不见宿主垫片；Fabric 制品照常看得见；制品自带同名类不受影响。
 */
class ClassLoadPlatformVisibilityTest {

    private static final String FABRIC_LOADER = "net.fabricmc.loader.api.FabricLoader";
    private static final String FABRIC_LOADER_INTERNAL = "net/fabricmc/loader/api/FabricLoader";

    @Test
    void forgeLineArtifactDoesNotSeeFabricLoaderHostShim(@TempDir Path directory) throws Exception {
        Path shimJar = shimJar(directory.resolve("shim.jar"));
        Path modJar = modJar(directory.resolve("mod.jar"), Map.of());
        try (URLClassLoader parent = new URLClassLoader(new URL[] {shimJar.toUri().toURL()},
                getClass().getClassLoader());
                ModClassLoader forge = ModClassLoader.open(
                        "forgemod", "forge", modJar, parent, LoadClassSet.ofJar(modJar))) {
            ModClassLoader.HostFailureException refused = assertThrows(ModClassLoader.HostFailureException.class,
                    () -> forge.load(FABRIC_LOADER),
                    "Forge 线制品探测 FabricLoader 必须得到「没有」，否则会走 Fabric 分支");
            assertTrue(refused.failure().detail().contains("Fabric Loader API"),
                    "拒绝理由要点名平台可见性依据：" + refused.failure().detail());
        }
    }

    @Test
    void fabricArtifactStillSeesFabricLoaderHostShim(@TempDir Path directory) throws Exception {
        Path shimJar = shimJar(directory.resolve("shim.jar"));
        Path modJar = modJar(directory.resolve("mod.jar"), Map.of());
        // 父层不给 App 类路径：测试运行时自身的类路径上也带着一份宿主垫片，若让它当父层，
        // URLClassLoader 的父优先会直接返回 App 定义的那一份，测不到这里要钉的「父加载器那一份」。
        try (URLClassLoader parent = new URLClassLoader(new URL[] {shimJar.toUri().toURL()}, null);
                ModClassLoader fabric = ModClassLoader.open(
                        "fabricmod", "fabric", modJar, parent, LoadClassSet.ofJar(modJar))) {
            Class<?> loaded = fabric.load(FABRIC_LOADER);
            assertNotNull(loaded);
            assertSame(parent, loaded.getClassLoader(), "Fabric 制品的身份查询面仍是宿主父加载器那一份（单一身份）");
        }
    }

    @Test
    void artifactOwnClassWithTheSameNameIsNotHidden(@TempDir Path directory) throws Exception {
        Path modJar = modJar(directory.resolve("mod.jar"),
                Map.of(FABRIC_LOADER_INTERNAL + ".class", classWithMarker("forge-bundled")));
        // 父层答不上这个类（只有 JDK）：身份族在宿主缺席时采用制品自带的那一份，而不是被平台可见性挡掉。
        try (URLClassLoader parent = new URLClassLoader(new URL[0], null);
                ModClassLoader forge = ModClassLoader.open(
                        "forgemod", "forge", modJar, parent, LoadClassSet.ofJar(modJar))) {
            Class<?> loaded = forge.load(FABRIC_LOADER);
            assertEquals("forge-bundled", loaded.getField("MARKER").get(null),
                    "制品自带同名类时按制品那份定义，不收口");
            assertEquals(forge, loaded.getClassLoader());
        }
    }

    @Test
    void anchorsOnlyCloseTheGateWhenEverySourceIsForgeLine() {
        assertTrue(IdentityAnchors.platformAbsent(FABRIC_LOADER, List.of("forge")));
        assertTrue(IdentityAnchors.platformAbsent(FABRIC_LOADER, List.of("NEOFORGE")));
        assertFalse(IdentityAnchors.platformAbsent(FABRIC_LOADER, List.of("fabric")));
        assertFalse(IdentityAnchors.platformAbsent(FABRIC_LOADER, List.of("forge", "fabric")),
                "多格式共存时任何一件仍需要这个类，不能整体收口");
        assertFalse(IdentityAnchors.platformAbsent(FABRIC_LOADER, List.of()),
                "格式未知不收口（行为与改动前相同）");
        assertFalse(IdentityAnchors.platformAbsent("net.minecraftforge.fml.ModList", List.of("forge")));
    }

    private static Path shimJar(Path jar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(FABRIC_LOADER_INTERNAL + ".class", classWithMarker("host-shim"));
        return ModJarBuilder.write(jar.getParent(), jar.getFileName().toString(), entries);
    }

    private static Path modJar(Path jar, Map<String, byte[]> extraClasses) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>(extraClasses);
        entries.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"probe\",\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(jar.getParent(), jar.getFileName().toString(), entries);
    }

    private static byte[] classWithMarker(String marker) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, FABRIC_LOADER_INTERNAL, null,
                "java/lang/Object", null);
        var field = writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
                "MARKER", "Ljava/lang/String;", null, marker);
        field.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
