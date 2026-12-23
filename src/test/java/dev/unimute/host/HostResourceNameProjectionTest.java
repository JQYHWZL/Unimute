package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 按**资源路径**问一个被重命名过的类，要能取到。
 *
 * <p>上游 Knot 覆写 {@code getResource}/{@code findResource} 后以重映射字节作答。宿主当初不覆写，于是
 * {@code getResource("net/minecraft/client/main/Main.class")} 恒 {@code null}（jar 里只有 {@code class_9999}）——
 * 模组拿它做类扫描就会得出「类不存在」。修法：`.class` 名字找不到时按官方→intermediary 投影一次再找；
 * 普通资源（非 `.class`）不做投影。
 */
class HostResourceNameProjectionTest {

    private static final String OFFICIAL = "net/minecraft/client/main/Main";
    private static final String INTERMEDIARY = "net/minecraft/class_9999";

    @Test
    void aRenamedClassIsReachableByItsOfficialResourcePath(@TempDir Path directory) throws Exception {
        Path jar = hostJar(directory.resolve("host"));
        Path table = tiny(directory);
        IntermediaryNames names = IntermediaryNames.load(table, jar);

        try (HostClassLoader host = HostClassLoader.openRemapped(jar, Map.of(), names, List.of())) {
            URL byIntermediary = host.getResource(INTERMEDIARY + ".class");
            assertNotNull(byIntermediary,
                    "模组按 intermediary 名做类扫描时必须能取到（原版 jar 里只有官方名那条）");
            URL byOfficial = host.getResource(OFFICIAL + ".class");
            assertNotNull(byOfficial, "官方名那条本来就能取到，别把它弄坏");
            assertNull(host.getResource("assets/no/such/resource.json"),
                    "普通资源不做投影：没有就是没有，不许把别的名字答成它");
        }
    }

    private static Path hostJar(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(OFFICIAL + ".class", mainClassBytes());
        entries.put("assets/probe/data.json", "{}".getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, "host.jar", entries);
    }

    private static byte[] mainClassBytes() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OFFICIAL, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path tiny(Path directory) throws IOException {
        Path table = directory.resolve("mappings.tiny");
        Files.writeString(
                table,
                "tiny\t2\t0\tofficial\tmojmap\tintermediary\n"
                        + "c\t" + OFFICIAL + "\t" + OFFICIAL + "\t" + INTERMEDIARY + "\n",
                StandardCharsets.UTF_8);
        assertTrue(Files.size(table) > 0, "表必须写出来了");
        return table;
    }
}
