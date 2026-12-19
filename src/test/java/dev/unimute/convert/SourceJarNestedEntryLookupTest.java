package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code has()} 与 {@code requireEntry()} 必须是**同一份查找**。
 *
 * <p><b>为什么这条用例存在</b>：{@code has} 认可嵌套条目（{@code <nested>!/entry}），而
 * {@code requireEntry} 只查本层。于是「先 {@code has} 再 {@code requireEntry}」这道闸门
 * （{@code FabricConverter} 里多处：access widener、mixin 配置、类字节）在「条目只在嵌套 jar 里」时
 * 通过前半段、炸在后半段——抛的是**未捕获**的 {@link NoSuchElementException}，既没有拒绝码也没有一行人话。
 * 两个方法各写一份查找，就等于让「有没有」与「拿不拿得到」来自两张不同的表。
 *
 * <p>两条用例各钉一半：嵌套条目现在拿得到（这是缺陷面）；真正不存在的条目仍然抛（这是反方向，
 * 防「反正查不到就返回空字节」把缺失记成空内容）。
 */
class SourceJarNestedEntryLookupTest {

    private static final String NESTED = "META-INF/jars/inner-1.0.0.jar";
    private static final String HIDDEN = "assets/inner/lang/en_us.json";

    @Test
    void anEntryOnlyInsideANestedJarIsBothPresentAndReadable(@TempDir Path directory) throws IOException {
        byte[] payload = "{\"item.inner\":\"Inner\"}".getBytes(StandardCharsets.UTF_8);
        Map<String, byte[]> inner = new LinkedHashMap<>();
        inner.put("fabric.mod.json", "{}".getBytes(StandardCharsets.UTF_8));
        inner.put(HIDDEN, payload);

        SourceJar opened = SourceJar.open(outerJar(directory, ManifestMixinConfigsTest.jarBytes(inner)));

        assertTrue(opened.has(HIDDEN), "嵌套里的条目算「有」——这条判据本来就是这么写的");
        assertArrayEquals(payload, opened.requireEntry(HIDDEN),
                "has 说有的条目，requireEntry 必须拿得到（此前在这里抛未捕获的 NoSuchElementException）");
    }

    @Test
    void anEntryThatExistsNowhereStillThrows(@TempDir Path directory) throws IOException {
        Map<String, byte[]> inner = new LinkedHashMap<>();
        inner.put("fabric.mod.json", "{}".getBytes(StandardCharsets.UTF_8));

        SourceJar opened = SourceJar.open(outerJar(directory, ManifestMixinConfigsTest.jarBytes(inner)));

        assertTrue(!opened.has("assets/inner/lang/absent.json"), "真的没有就是没有");
        assertThrows(NoSuchElementException.class,
                () -> opened.requireEntry("assets/inner/lang/absent.json"),
                "缺失仍按抛出处理：调用方必须把它转成拒绝记录，不许当成空内容");
    }

    private static Path outerJar(Path directory, byte[] nestedBytes) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json", "{\"schemaVersion\":1,\"id\":\"outer\"}".getBytes(StandardCharsets.UTF_8));
        entries.put(NESTED, nestedBytes);
        Files.createDirectories(directory);
        return ModJarBuilder.write(directory, "outer-1.0.0.jar", entries);
    }
}
