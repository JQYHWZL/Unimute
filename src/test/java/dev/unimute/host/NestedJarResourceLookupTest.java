package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 嵌套 jar（随包携带的库）里的资源必须能取到。
 *
 * <p>真实形态：语料 315 个嵌套 jar / 55 件，其中 168 个带 {@code assets/}。此前 `ModClassLoader` 只把**外层**
 * jar 放进 `URLClassLoader` 的 URL 列表，嵌套 jar 只喂了类集合，于是 JiJ 库里的资源一条都取不到——
 * 模组按资源路径找自己的模型/贴图/配置时拿到 null，看起来像「这个模组缺文件」。
 *
 * <p>修后：{@code getResourceAsStream} 先问外层，再逐个嵌套视图找（〔经字节取——标准 {@code jar:} 不支持
 * 双层〕）。
 */
class NestedJarResourceLookupTest {

    private static final String RESOURCE = "assets/x/y.json";

    @Test
    void aResourceInsideANestedJarIsReachableThroughTheModLoader(@TempDir Path directory) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"nestedres\",\"version\":\"1.0.0\"}".getBytes(StandardCharsets.UTF_8));
        entries.put("META-INF/jars/lib.jar", innerJarWithResource());
        entries.put("assets/x/inside-outer.json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
        Path jar = ModJarBuilder.write(directory, "nested-res-mod.jar", entries);

        try (ModClassLoader mod = ModClassLoader.open("nestedres", jar,
                NestedJarResourceLookupTest.class.getClassLoader())) {
            try (java.io.InputStream stream = mod.getResourceAsStream(RESOURCE)) {
                assertNotNull(stream, "嵌套 jar 里的资源必须能从模组加载器取到：" + RESOURCE);
                assertEquals("{\"ok\":true}", new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            }
            assertEquals("{\"ok\":true}", new String(
                    java.util.Objects.requireNonNull(mod.getResourceAsStream("assets/x/inside-outer.json"),
                            "外层资源也要照旧能取到").readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static byte[] innerJarWithResource() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry(RESOURCE));
            zip.write("{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }
}
