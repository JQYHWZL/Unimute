package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 别名命中的**通道留痕**：yarn 别名救回来的命中写 {@code via=yarn-alias}，真名与生成式名字表不写。
 *
 * <p>为什么只做观测：`class_761` 的 yarn 名 `WorldRenderer` 与 mojmap 名 `LevelRenderer` 都能查到同一条目，
 * 一旦出现「yarn 名被当 mojmap 用」，读日志的人必须能当场分出「投影表错」还是「别名通道救回来的」。
 * 这条 trace **不参与任何判定**，也不改解析率——它只在拒绝理由里多一段文字。
 */
class AliasHitTraceTest {

    private static final String REAL = "net/minecraft/class_761";
    private static final String MOJMAP = "net/minecraft/client/renderer/LevelRenderer";
    private static final String YARN = "net/minecraft/client/render/WorldRenderer";

    @Test
    void aYarnAliasHitSaysSo(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir);

        assertTrue(
                registry.via(YARN).contains("via=yarn-alias"),
                "yarn 别名命中的写法必须自带通道标记：" + registry.via(YARN));
    }

    @Test
    void aRealNameHitCarriesNoChannelMark(@TempDir Path dir) throws IOException {
        JarInjectionTargetRegistry registry = registry(dir);

        assertEquals("", registry.via(REAL), "真名命中不带通道标记");
        assertEquals("", registry.via(MOJMAP), "生成式名字表（name-index）命中也不带——它不是「借别名救回来」的那一类");
    }

    private static JarInjectionTargetRegistry registry(Path dir) throws IOException {
        Path classes = dir.resolve("classes");
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, REAL, null, "java/lang/Object", null);
        writer.visitEnd();
        Path classFile = classes.resolve(REAL + ".class");
        Files.createDirectories(classFile.getParent());
        Files.write(classFile, writer.toByteArray());

        Path jar = dir.resolve("index.jar");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, HostIndexJarBuilder.TYPE_ALIAS_ENTRY, MOJMAP + "\t" + REAL + "\n");
            put(zip, HostIndexJarBuilder.YARN_ALIAS_ENTRY, YARN + "\t" + REAL + "\n");
            put(zip, HostIndexJarBuilder.NAME_INDEX_ENTRY, MOJMAP + "\t" + REAL + "\n");
        }
        HostClassIndex index = HostClassIndex.ofClassesDirectory(classes).answering(HostTypeAliases.ofJar(jar));
        return new JarInjectionTargetRegistry(index);
    }

    private static void put(ZipOutputStream zip, String entry, String body) throws IOException {
        zip.putNextEntry(new ZipEntry(entry));
        zip.write(body.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
