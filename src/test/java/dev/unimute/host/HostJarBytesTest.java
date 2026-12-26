package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 宿主 jar 字节共用（{@link HostJarBytes}）的**判据**用例：命中的条件、失效的条件、上限的时机、
 * 条目集合与退路，逐条钉在一个临时 jar 上。
 *
 * <p>为什么这些断言值钱：共用的前提是「同内容才命中」与「命中不改结果」。任一条不成立，省下来的时间
 * 都要拿一次错版启动去换。所以这里断的不是「跑得快」，而是：
 * <ol>
 *   <li>同一份内容第二次取用命中，且交还**同一个** {@code byte[]}（不是内容相等，是同一份）；</li>
 *   <li>同一路径换了内容就不再命中，sha 跟着变；</li>
 *   <li>内容相同但路径不同，照样命中——判据里没有路径；</li>
 *   <li>上限在**解压途中**生效，不是读完再判；</li>
 *   <li>条目集合与旧 {@code readClasses} / 索引段同一句：{@code META-INF/} 下的内嵌 jar 收，
 *       签名与 multi-release 类不收；</li>
 *   <li>{@code reset()} 之后重新读盘，用例之间互不影响；</li>
 *   <li>开关 {@code =0} 时 {@link HostJarBytes#enabled()} 为假（调用方据此走旧实现）。</li>
 * </ol>
 */
class HostJarBytesTest {

    @TempDir
    Path temp;

    @BeforeEach
    @AfterEach
    void clearCache() {
        HostJarBytes.reset();
        System.clearProperty(HostJarBytes.PROPERTY);
    }

    @Test
    void sameContentHitsAndReturnsTheSameArray() throws IOException {
        Path jar = jarWith(temp.resolve("host.jar"), "a/A.class", bytes("A"));

        HostJarBytes.Contents first = HostJarBytes.of(jar);
        HostJarBytes.Contents second = HostJarBytes.of(jar);

        assertTrue(first.readFromDisk(), "第一次必须真的读一遍");
        assertFalse(second.readFromDisk(), "同一份内容第二次必须命中");
        assertEquals(first.sha256(), second.sha256(), "sha 是内容指纹，两次必须相同");
        assertEquals(List.of("a/A"), List.copyOf(second.classes().keySet()), "类表键是内部名");
        // 「省掉的是解压与分配」这句话的证据：交还的是同一份数组，不是重新 inflate 出来的等值副本。
        assertSame(first.classes().get("a/A"), second.classes().get("a/A"), "命中时必须是同一份 byte[]");
    }

    @Test
    void samePathWithNewContentMisses() throws IOException {
        Path jar = jarWith(temp.resolve("host.jar"), "a/A.class", bytes("A"));
        HostJarBytes.Contents before = HostJarBytes.of(jar);

        Files.delete(jar);
        jarWith(jar, "a/A.class", bytes("A-different"));
        HostJarBytes.Contents after = HostJarBytes.of(jar);

        assertTrue(after.readFromDisk(), "内容变了必须重读，不能拿旧字节冒充");
        assertNotEquals(before.sha256(), after.sha256(), "内容变了 sha 必须跟着变");
        assertArrayEquals(bytes("A-different"), after.classes().get("a/A"), "读到的必须是新内容");
    }

    @Test
    void identicalContentAtAnotherPathIsShared() throws IOException {
        Path one = temp.resolve("one.jar");
        Path two = temp.resolve("two.jar");
        jarWith(one, "a/A.class", bytes("A"));
        Files.copy(one, two);

        HostJarBytes.Contents first = HostJarBytes.of(one);
        HostJarBytes.Contents second = HostJarBytes.of(two);

        assertEquals(first.sha256(), second.sha256(), "判据只看内容，不看路径");
        assertFalse(second.readFromDisk(), "同内容的另一条路径也必须命中");
    }

    @Test
    void limitTakesEffectWhileDecompressing() throws IOException {
        Path jar = jarWith(temp.resolve("host.jar"), "a/A.class", bytes("0123456789"));

        // 上限小于这一个条目的字节数：必须在解压这一条时就抛，而不是读完再判。
        assertThrows(IOException.class, () -> HostJarBytes.of(jar, 5L), "超上限必须抛 IOException");
        // 上限恰好等于条目字节数：不许误伤（判据是 `>` 而不是 `>=`）。
        HostJarBytes.Contents exactly = HostJarBytes.of(jar, 10L);
        assertEquals(10L, exactly.classBytes(), "恰好等于上限时应当通过");
    }

    @Test
    void entrySelectionMatchesTheOldReaders() throws IOException {
        Path jar = temp.resolve("mixed.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            write(out, "a/A.class", bytes("A"));
            write(out, "META-INF/MANIFEST.MF", bytes("Manifest-Version: 1.0\n"));
            write(out, "META-INF/A.SF", bytes("signature"));
            write(out, "META-INF/versions/9/a/A.class", bytes("multi-release"));
            write(out, "META-INF/jars/nested.jar", bytes("nested"));
            write(out, "a/data.txt", bytes("resource"));
        }

        HostJarBytes.Contents contents = HostJarBytes.of(jar);

        assertEquals(List.of("a/A"), List.copyOf(contents.classes().keySet()),
                "类表只收非 META-INF 下的 .class");
        List<String> itemNames = contents.items().stream().map(HostJarBytes.Entry::entryName).toList();
        assertTrue(itemNames.contains("META-INF/jars/nested.jar"), "META-INF/ 下的内嵌 jar 必须收（JiJ）");
        assertFalse(itemNames.contains("META-INF/A.SF"), "签名条目不是类字节，不收");
        assertFalse(itemNames.contains("META-INF/versions/9/a/A.class"), "multi-release 变体不收");
        assertFalse(itemNames.contains("a/data.txt"), "资源不收");
    }

    @Test
    void resetForcesAReadAgain() throws IOException {
        Path jar = jarWith(temp.resolve("host.jar"), "a/A.class", bytes("A"));
        assertTrue(HostJarBytes.of(jar).readFromDisk());
        assertFalse(HostJarBytes.of(jar).readFromDisk(), "第二次必须命中");

        HostJarBytes.reset();

        assertTrue(HostJarBytes.of(jar).readFromDisk(), "reset 之后必须重新读，用例之间互不影响");
    }

    @Test
    void switchZeroReportsDisabled() {
        assertTrue(HostJarBytes.enabled(), "默认开着");
        System.setProperty(HostJarBytes.PROPERTY, "0");
        assertFalse(HostJarBytes.enabled(), "=0 必须报告关闭，调用方据此走旧实现");
    }

    @Test
    void brokenJarSurfacesAsIOException() throws IOException {
        Path notAJar = temp.resolve("broken.jar");
        Files.write(notAJar, bytes("this is not a zip"));

        // 调用方（readClasses / readExclusiveLibraryClasses）把它折成 UnusableJarException；
        // 本类只保证「坏」这个事实以 IOException 的形态穿出去，不吞、不折成别的结局。
        assertThrows(IOException.class, () -> HostJarBytes.of(notAJar));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void write(ZipOutputStream out, String name, byte[] content) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(content);
        out.closeEntry();
    }

    private static Path jarWith(Path jar, String name, byte[] content) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            write(out, name, content);
        }
        return jar;
    }
}
