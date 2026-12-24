package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 共存房间的 {ModClassLoader} 层：同一 mod id 的多个加载器变体在<b>同一个</b>加载器里同时定义，
 * 共享一个 Class 空间（变体之间可经 API 互通），而不是只装规范变体。
 */
class ModClassLoaderRoomTest {

    @Test
    void roomLoadsEveryVariantClassThroughOneSharedLoader(@TempDir Path directory) throws Exception {
        Map<String, byte[]> alphaEntries = new LinkedHashMap<>();
        alphaEntries.put("com/example/Alpha.class", ModJarBuilder.classBytes("com.example.Alpha"));
        alphaEntries.put("com/example/Shared.class", ModJarBuilder.classBytes("com.example.Shared"));
        Map<String, byte[]> betaEntries = new LinkedHashMap<>();
        betaEntries.put("com/example/Beta.class", ModJarBuilder.classBytes("com.example.Beta"));
        betaEntries.put("com/example/Shared.class", ModJarBuilder.classBytes("com.example.Shared"));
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
}
