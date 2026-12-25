package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 两个模组各带一份同名类，从**模组自己的加载器**去取时也必须是同一个 {@code Class}。
 *
 * <p>此前只有宿主按名解析那一条路会合并（{@code HostClassLoader#modClass}），而模组加载器自己
 * {@code defineClass} 时各装一份——结果是两个 {@code Class} 对象：跨模组的 {@code instanceof} 与强转
 * 静默失败。上游单一定义者只有一个 Class，所以「两颗」这件事必须在定义入口就拦住。
 */
class DualDefinerSameClassTest {

    private static final String LIB = "com.example.lib.Shared";
    private static final String INTERNAL = "com/example/lib/Shared";

    @Test
    void twoModLoadersDefiningTheSameNestedLibraryClassGetOneClass(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path first = nestedMod(directory, "create.jar", "create", "A", "0-4-1");
        Path second = nestedMod(directory, "rails.jar", "steam_rails", "B", "0-5-3");

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader one = ModClassLoader.open("create", first, host);
                ModClassLoader two = ModClassLoader.open("steam_rails", second, host)) {
            host.exposeModClasses(Map.of("create", one, "steam_rails", two));

            Class<?> fromOne = one.loadOwn(LIB);
            Class<?> fromTwo = two.loadOwn(LIB);

            assertSame(fromOne, fromTwo,
                    "两只模组加载器各自 define 出两颗 Class 时，跨模组 instanceof 与强转会静默失败");
        }
    }

    @Test
    void aTopLevelOwnerStillConflictsWhenLoadedThroughItsModLoader(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path owned = topLevelMod(directory, "owned.jar", "ownednotlib", "A");
        Path nested = nestedMod(directory, "nested.jar", "libcarrier", "B", "0-5-3");

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader one = ModClassLoader.open("ownednotlib", owned, host);
                ModClassLoader two = ModClassLoader.open("libcarrier", nested, host)) {
            host.exposeModClasses(Map.of("ownednotlib", one, "libcarrier", two));

            Throwable thrown = assertThrows(Throwable.class, () -> one.loadOwn(LIB),
                    "有一件把它当顶层自有类就不是「同一份库的两种打包」，从模组加载器进也仍是冲突");
            Throwable root = thrown;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            assertTrue(root.getMessage() != null && root.getMessage().contains("类名冲突"),
                    "拒绝理由要点名是类名冲突：" + root);
            assertTrue(root.getMessage().contains("ownednotlib") && root.getMessage().contains("libcarrier"),
                    "必须点名双方：" + root.getMessage());
        }
    }

    private static Path nestedMod(Path directory, String fileName, String modId, String marker, String libVersion)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\"}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/jars/mixinextras-" + libVersion + ".jar", innerJarWith(marker));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    private static Path topLevelMod(Path directory, String fileName, String modId, String marker) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\"}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.put(INTERNAL + ".class", classWithMarker(marker));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    private static byte[] innerJarWith(String marker) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry(INTERNAL + ".class"));
            zip.write(classWithMarker(marker));
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }

    private static byte[] classWithMarker(String marker) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, INTERNAL, null, "java/lang/Object", null);
        FieldVisitor field = writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
                "MARKER", "Ljava/lang/String;", null, marker);
        field.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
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
