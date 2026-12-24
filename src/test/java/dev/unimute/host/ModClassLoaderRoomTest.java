package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 共存房间的 {ModClassLoader} 层：同一 mod id 的多个加载器变体在<b>同一个</b>加载器里同时定义，
 * 共享一个 Class 空间（变体之间可经 API 互通）；同名类由规范化变体（第一个）提供，注入改写按
 * 「定义这个类的那个变体」的字节走。
 */
class ModClassLoaderRoomTest {

    @Test
    void roomLoadsEveryVariantClassThroughOneSharedLoader(@TempDir Path directory) throws Exception {
        Map<String, byte[]> alphaEntries = new LinkedHashMap<>();
        alphaEntries.put("com/example/Alpha.class", returning("com/example/Alpha", "alpha"));
        alphaEntries.put("com/example/Shared.class", returning("com/example/Shared", "alpha-shared"));
        Map<String, byte[]> betaEntries = new LinkedHashMap<>();
        betaEntries.put("com/example/Beta.class", returning("com/example/Beta", "beta"));
        betaEntries.put("com/example/Shared.class", returning("com/example/Shared", "beta-shared"));
        Path alpha = ModJarBuilder.write(directory, "alpha.jar", alphaEntries);
        Path beta = ModJarBuilder.write(directory, "beta.jar", betaEntries);

        ClassLoader parent = ModClassLoaderRoomTest.class.getClassLoader();
        try (ModClassLoader room = ModClassLoader.openRoom("roommod", parent, List.of(
                new ModClassLoader.RoomMember("fabric", alpha, LoadClassSet.ofJar(alpha), Map.of()),
                new ModClassLoader.RoomMember("forge", beta, LoadClassSet.ofJar(beta), Map.of())))) {

            Class<?> fromAlpha = room.load("com.example.Alpha");
            Class<?> fromBeta = room.load("com.example.Beta");
            Class<?> shared = room.load("com.example.Shared");

            assertSame(room, fromAlpha.getClassLoader(), "第一个变体的类也在房间加载器里定义");
            assertSame(room, fromBeta.getClassLoader(), "第二个变体的类同时装在同一间房，不是只装规范变体");
            assertSame(room, shared.getClassLoader(), "同名共享类在房间里只有一个定义");
            assertSame(fromAlpha, room.load("com.example.Alpha"), "重复请求命中同一 Class 对象");
            assertEquals("fabric", room.sourceLoader(), "规范变体（第一个）保留来源格式用于诊断");
            assertEquals(alpha, room.jar(), "规范变体（第一个）保留制品路径用于诊断");
            assertTrue(room.loadedClassNames().containsAll(Set.of(
                            "com/example/Alpha", "com/example/Beta", "com/example/Shared")),
                    "房间类集合是全部变体的并集: " + room.loadedClassNames());
        }
    }

    @Test
    void sameNamedClassComesFromTheCanonicalVariant(@TempDir Path directory) throws Exception {
        Map<String, byte[]> alphaEntries = new LinkedHashMap<>();
        alphaEntries.put("com/example/Shared.class", returning("com/example/Shared", "alpha"));
        Map<String, byte[]> betaEntries = new LinkedHashMap<>();
        betaEntries.put("com/example/Shared.class", returning("com/example/Shared", "beta"));
        Path alpha = ModJarBuilder.write(directory, "alpha.jar", alphaEntries);
        Path beta = ModJarBuilder.write(directory, "beta.jar", betaEntries);

        ClassLoader parent = ModClassLoaderRoomTest.class.getClassLoader();
        try (ModClassLoader room = ModClassLoader.openRoom("roommod", parent, List.of(
                new ModClassLoader.RoomMember("fabric", alpha, LoadClassSet.ofJar(alpha), Map.of()),
                new ModClassLoader.RoomMember("forge", beta, LoadClassSet.ofJar(beta), Map.of())))) {

            Class<?> shared = room.load("com.example.Shared");

            assertEquals("alpha", sourceOf(shared),
                    "同名类由规范化变体（排序第一个）提供，不是后一个变体覆盖");
        }
    }

    @Test
    void injectionProductFollowsTheVariantWhoseClassesDefineTheClass(@TempDir Path directory) throws Exception {
        Map<String, byte[]> alphaEntries = new LinkedHashMap<>();
        alphaEntries.put("com/example/AlphaOnly.class", returning("com/example/AlphaOnly", "alpha-original"));
        Map<String, byte[]> betaEntries = new LinkedHashMap<>();
        betaEntries.put("com/example/BetaOnly.class", returning("com/example/BetaOnly", "beta-original"));
        Path alpha = ModJarBuilder.write(directory, "alpha.jar", alphaEntries);
        Path beta = ModJarBuilder.write(directory, "beta.jar", betaEntries);

        Map<String, byte[]> alphaProducts = new LinkedHashMap<>();
        alphaProducts.put("com/example/BetaOnly", returning("com/example/BetaOnly", "alpha-wrong-product"));
        Map<String, byte[]> betaProducts = new LinkedHashMap<>();
        betaProducts.put("com/example/BetaOnly", returning("com/example/BetaOnly", "beta-injected"));

        ClassLoader parent = ModClassLoaderRoomTest.class.getClassLoader();
        try (ModClassLoader room = ModClassLoader.openRoom("roommod", parent, List.of(
                new ModClassLoader.RoomMember("fabric", alpha, LoadClassSet.ofJar(alpha), alphaProducts),
                new ModClassLoader.RoomMember("forge", beta, LoadClassSet.ofJar(beta), betaProducts)))) {

            Class<?> loaded = room.load("com.example.BetaOnly");

            assertEquals("beta-injected", sourceOf(loaded),
                    "定义 BetaOnly 的变体是第二个（forge）：注入产物按它自己的字节走，"
                            + "既不是 jar 原字节，也不是第一个变体同名键的产物");
        }
    }

    private static String sourceOf(Class<?> type) throws Exception {
        Method source = type.getMethod("source");
        return (String) source.invoke(null);
    }

    /** 最小真实字节码：{@code public static String source()} 返回给定字面量。 */
    private static byte[] returning(String internalName, String value) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        MethodVisitor source =
                writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "source", "()Ljava/lang/String;", null, null);
        source.visitCode();
        source.visitLdcInsn(value);
        source.visitInsn(Opcodes.ARETURN);
        source.visitMaxs(1, 0);
        source.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
