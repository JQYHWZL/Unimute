package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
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
 * 同一份「随包携带的库」（嵌套 jar）被两件模组各带一份、且**字节不同**时，不许把整次加载判成冲突。
 *
 * <p>真实形态：MixinExtras 被 9 个模组各带一份、共 11 种字节（Create 6.0.8 带 0.4.1、Steam_Rails 1.7.3
 * 带 0.5.3）。旧判据对「同族 + 字节不同」直接抛 {@code IllegalStateException}，于是注入把处理器体合进宿主类
 * 之后，那段引用由宿主加载器解析就炸。判据按**来源**不按名字：重复全部出自**嵌套 jar** ⇒ 同一份库的两种
 * 打包，按第一定义者复用并留一行可见日志；任一件把它当**顶层自有类** ⇒ 仍是硬拒（那才是真冲突）。
 *
 * <p>三条用例：①复用成功且日志含两侧 sha；②有一件顶层自有 ⇒ 仍硬拒并点名双方；③同一输入两次 ⇒
 * 同结论、同选中 sha（复用的选择必须确定性，否则同一个整合包在两台机器上会拿到不同实现）。
 */
class NestedLibraryDuplicateClassTest {

    private static final String LIB = "com.example.lib.Shared";
    private static final String INTERNAL = "com/example/lib/Shared";

    @Test
    void nestedCopiesOfTheSameLibraryAreMergedAndBothShasAreLogged(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path first = nestedMod(directory, "create.jar", "create", "A", "0-4-1");
        Path second = nestedMod(directory, "rails.jar", "steam_rails", "B", "0-5-3");

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader one = ModClassLoader.open("create", first, host);
                ModClassLoader two = ModClassLoader.open("steam_rails", second, host)) {
            host.exposeModClasses(Map.of("create", one, "steam_rails", two));

            String printed = capture(() -> host.loadClass(LIB));
            assertTrue(printed.contains("modclass-merge-lib name=" + LIB), "复用要留一行可复核的日志：" + printed);
            assertTrue(printed.contains("mods=[create, steam_rails]"), "日志要点名双方：" + printed);
            assertTrue(printed.contains("决定=取 "), "日志要写清取的是谁的：" + printed);
            assertTrue(printed.contains("create:") && printed.contains("steam_rails:"),
                    "两侧 sha 都要在日志里（谁被谁取代）：" + printed);
        }
    }

    @Test
    void aClassOneModOwnsAtTheTopLevelStillConflictsNamingBothSides(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path owned = topLevelMod(directory, "owned.jar", "ownednotlib", "A");
        Path nested = nestedMod(directory, "nested.jar", "libcarrier", "B", "0-5-3");

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader one = ModClassLoader.open("ownednotlib", owned, host);
                ModClassLoader two = ModClassLoader.open("libcarrier", nested, host)) {
            host.exposeModClasses(Map.of("ownednotlib", one, "libcarrier", two));

            Throwable thrown = assertThrows(Throwable.class, () -> host.loadClass(LIB),
                    "有一件把它当顶层自有类就不是「同一份库的两种打包」，仍是冲突");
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

    @Test
    void theSameInputChoosesTheSameCopyTwice(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path first = nestedMod(directory, "a.jar", "alpha", "A", "0-4-1");
        Path second = nestedMod(directory, "b.jar", "beta", "B", "0-5-3");

        String runOne = chosenLine(hostJar, first, second);
        String runTwo = chosenLine(hostJar, first, second);

        assertEquals(runOne, runTwo, "同一输入的复用结论必须逐字相同（确定性：按 sha256 字典序取最小）");
        assertTrue(runOne.contains("决定=取 "), "日志要写清取的是谁的：" + runOne);
    }

    private static String chosenLine(Path hostJar, Path first, Path second) throws Exception {
        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader one = ModClassLoader.open("alpha", first, host);
                ModClassLoader two = ModClassLoader.open("beta", second, host)) {
            host.exposeModClasses(Map.of("alpha", one, "beta", two));
            String printed = capture(() -> host.loadClass(LIB));
            for (String line : printed.split("\n")) {
                if (line.contains("modclass-merge-lib name=" + LIB)) {
                    return line;
                }
            }
            return "";
        }
    }

    /** 各自带一个嵌套 jar（{@code META-INF/jars/}），里面是同一个类名的**不同字节**。 */
    private static Path nestedMod(Path directory, String fileName, String modId, String marker, String libVersion)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\"}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/jars/mixinextras-" + libVersion + ".jar", innerJarWith(LIB, marker));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    /** 把这个类当自己的顶层类（不是嵌套库）。 */
    private static Path topLevelMod(Path directory, String fileName, String modId, String marker) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\"}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.put(INTERNAL + ".class", classWithMarker(marker));
        return ModJarBuilder.write(directory, fileName, entries);
    }

    private static byte[] innerJarWith(String binaryName, String marker) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry(binaryName.replace('.', '/') + ".class"));
            zip.write(classWithMarker(marker));
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }

    /** 一个带标记常量字段的合法类：标记不同 ⇒ 字节不同（sha 才会不同）。 */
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

    private interface Body {
        void run() throws Exception;
    }

    private static String capture(Body body) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            body.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
