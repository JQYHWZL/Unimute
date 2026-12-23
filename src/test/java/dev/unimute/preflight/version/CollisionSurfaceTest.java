package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「会被别人撞的声明」必须能从转换输出里取回来——冲突检测层与合并层的输入面。
 *
 * <h2>这条用例守的是什么</h2>
 *
 * <p>用户 2026-12-23 点名：检测冲突层、合并层、转换层都要记到上游去。对转换层来说，这条要求的可检形态只有一种：
 * <b>两件制品重名同一个注册键时，转换输出里能取到这两条键</b>。取不到，后两层就只能凭类名猜；
 * 猜错的方向是把两条不同的声明并成一条，而症状是「冲突没报、游戏里一个顶掉另一个」。
 *
 * <h2>为什么连「不该收的字符串」也一起断言</h2>
 *
 * <p>把日志、翻译键当注册键灌进去，会让冲突层对每一件制品都报「撞车」——那种报表比没有报表更坏。
 * 所以这条用例同时钉住：没有斜杠的空形态、带大写字母的写法，都**不许**进来。
 */
class CollisionSurfaceTest {

    @TempDir
    Path temp;

    @Test
    void twoArtifactsSharingARegistryKeyBothExposeTheirKeys() throws IOException {
        Path left = jar("left.jar", "com/example/Left",
                List.of("example:alpha/item", "example:beta/item"));
        Path right = jar("right.jar", "com/example/Right",
                List.of("example:beta/item", "example:gamma/item"));

        List<CollisionSurface.Declaration> leftSurface = CollisionSurface.of(left);
        List<CollisionSurface.Declaration> rightSurface = CollisionSurface.of(right);

        assertEquals(List.of("example:alpha/item", "example:beta/item"), keysOf(leftSurface),
                "转换输出里必须能取到这件制品自己的两条键");
        assertEquals(List.of("example:beta/item", "example:gamma/item"), keysOf(rightSurface));
        assertEquals(List.of("example:beta/item"), keysOf(CollisionSurface.shared(leftSurface, rightSurface)),
                "两件重名的那个键必须能被同时取到——这正冲突层的输入");
    }

    @Test
    void mixinConfigAndAtRulesAreKept() throws IOException {
        Path jar = jar("both.jar", "com/example/WithConfig",
                List.of("example:alpha/item"),
                Map.of("META-INF/example.mixins.json", "{\"package\":\"com.example\"}",
                        "META-INF/accesstransformer.cfg", "# 注释行\npublic net.minecraft.class_310 field_1724\n"));

        List<CollisionSurface.Declaration> surface = CollisionSurface.of(jar);
        assertTrue(surface.stream().anyMatch(declaration ->
                        CollisionSurface.KIND_MIXIN_CONFIG.equals(declaration.kind())
                                && declaration.key().equals("META-INF/example.mixins.json")),
                "mixin 配置键是撞车单元，必须原样留下：" + surface);
        assertTrue(surface.stream().anyMatch(declaration ->
                        CollisionSurface.KIND_AT_RULE.equals(declaration.kind())
                                && declaration.key().equals("public net.minecraft.class_310 field_1724")),
                "AT 规则一行一条，必须原样留下（注释行不算）：" + surface);
    }

    @Test
    void stringsThatAreNotResourceKeysAreNotCollected() throws IOException {
        Path jar = jar("noise.jar", "com/example/Noisy",
                List.of("hello", "example:noSlash", "example:hasUpper", "example:alpha/item"));

        assertEquals(List.of("example:alpha/item"), keysOf(CollisionSurface.of(jar)),
                "日志文本、没有斜杠的空形态、带大写字母的写法都不许灌进冲突层的输入面");
    }

    @Test
    void surfaceIsDeterministic() throws IOException {
        Path jar = jar("stable.jar", "com/example/Stable",
                List.of("example:z/item", "example:a/item"));
        assertEquals(CollisionSurface.of(jar), CollisionSurface.of(jar), "同输入同输出");
        assertFalse(CollisionSurface.of(jar).isEmpty());
    }

    // ---------------------------------------------------------------- 夹具

    private static List<String> keysOf(List<CollisionSurface.Declaration> declarations) {
        TreeSet<String> keys = new TreeSet<>();
        for (CollisionSurface.Declaration declaration : declarations) {
            if (CollisionSurface.KIND_RESOURCE_KEY.equals(declaration.kind())) {
                keys.add(declaration.key());
            }
        }
        return List.copyOf(keys);
    }

    private Path jar(String fileName, String className, List<String> keys) throws IOException {
        return jar(fileName, className, keys, Map.of());
    }

    private Path jar(String fileName, String className, List<String> keys, Map<String, String> extra)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(className + ".class", classWith(className, keys));
        extra.forEach((name, text) -> entries.put(name, text.getBytes(StandardCharsets.UTF_8)));
        Path file = temp.resolve(fileName);
        Files.createDirectories(file.getParent());
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new JarEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return file;
    }

    /** 一个带 {@code run()V} 的类，方法体就是一串字符串常量：正好覆盖「注册键在字节码里长什么样」。 */
    private static byte[] classWith(String internalName, List<String> keys) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        List<String> copied = new ArrayList<>(keys);
        for (String key : copied) {
            method.visitLdcInsn(key);
            method.visitInsn(Opcodes.POP);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
