package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code SourceJar#has} 必须能看见**嵌套 jar 里的条目**。
 *
 * <h2>为什么要这条用例</h2>
 *
 * <p>嵌套内容在条目表里带 {@code <nested>!/} 前缀，而 {@code has} 此前只做 {@code entries.containsKey(base + entry)}
 * ——对嵌套内容**从上线起永远答 false**。后果不是「少一条结论」，而是「把正常模组判成缺东西」：
 * {@code fabric-api} 一个制品就有 53 个嵌套模块，按这条判据会被整批误判。这类错最贵的地方在于它看起来
 * 像制品的问题，而制品是对的。
 *
 * <h2>两条方向都要钉</h2>
 *
 * <p>①嵌套层里的条目必须答 true（否则误判）；②真不存在的条目必须答 false（否则这条判据恒真，
 * 等于把「有没有」换成了「一律有」——那是另一种假绿）。
 */
class SourceJarNestedHasTest {

    @Test
    void anEntryInsideANestedJarIsFound(@TempDir Path directory) throws IOException {
        byte[] inner = nestedJarWith("com/example/Inner.class");
        Path outer = directory.resolve("outer.jar");
        try (OutputStream out = Files.newOutputStream(outer); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write("{}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("META-INF/jars/inner.jar"));
            zip.write(inner);
            zip.closeEntry();
        }

        SourceJar view = SourceJar.open(outer);

        assertTrue(view.has("com/example/Inner.class"),
                "嵌套 jar 里的条目必须被 has 看见（fabric-api 53 个嵌套模块就是这种形态）");
        assertTrue(view.has("META-INF/jars/inner.jar"), "嵌套容器本身也要能找到");
        assertTrue(view.entryNames().contains("META-INF/jars/inner.jar"),
                "entryNames 仍要计入嵌套容器（与中央目录非目录条目一一对应），只是不再常驻它的原始字节");
        assertArrayEquals(inner, view.requireEntry("META-INF/jars/inner.jar"),
                "容器名命中 requireEntry 时原始字节必须仍拿得到（不再常驻 entries，按需从制品重读）");
        assertFalse(view.has("com/example/NotThere.class"),
                "真不存在的条目必须答 false——否则这条判据恒真，等于把「有没有」换成「一律有」");
        assertFalse(view.has(""), "空条目名不是条目");
    }

    private static byte[] nestedJarWith(String entryName) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream inner = new ZipOutputStream(buffer)) {
            inner.putNextEntry(new ZipEntry(entryName));
            inner.write(new byte[] {1, 2, 3});
            inner.closeEntry();
        }
        return buffer.toByteArray();
    }
}
