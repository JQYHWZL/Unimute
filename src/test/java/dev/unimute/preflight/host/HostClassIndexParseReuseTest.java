package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 索引段「同内容不重复解 ASM」的判据用例：键是「内容 sha + 口径戳」，不是路径。
 *
 * <p>这些断言钉两件事，缺一条这次优化就该被退回：
 * <ol>
 *   <li><b>命中不改结论</b>：同一份内容在两条路径上建出来的索引，父类与来源逐条相等——
 *       缓存只能省时间，不许改判决；</li>
 *   <li><b>内容变了一定不命中</b>：同一路径换一份字节，建出来的索引必须跟着变。</li>
 * </ol>
 *
 * <p>另加一条「开关」用例：{@code -Dunimute.perf.shareParse=0} 必须真的回到逐次解析。
 * 一条关不掉的优化不是优化，是事故的放大器。
 */
class HostClassIndexParseReuseTest {

    @TempDir
    Path temp;

    @BeforeEach
    @AfterEach
    void clearCache() {
        HostClassIndex.resetParsedCache();
        System.clearProperty(HostClassIndex.SHARE_PARSE_PROPERTY);
    }

    @Test
    void identicalContentAtAnotherPathYieldsTheSameIndex() throws IOException {
        Path one = temp.resolve("one.jar");
        Path two = temp.resolve("two.jar");
        jarWith(one, "a/A.class", classBytes("a/A", "a/B"));
        Files.copy(one, two);

        HostClassIndex first = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(one)));
        HostClassIndex second = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(two)));

        // 缓存只能省时间：两条路径建出来的父类必须完全一致（`facts` 里的父类用点分写法）。
        assertEquals(superOf(first, "a/A"), superOf(second, "a/A"),
                "同内容的另一条路径必须建出同一个父类");
        // 来源标签是「这一份来自哪个文件」，两条路径本来就不同——它**不该**被缓存抹平。
        assertEquals("one.jar", first.originOf("a/A").orElseThrow());
        assertEquals("two.jar", second.originOf("a/A").orElseThrow(),
                "来源必须按各自的文件名登记，缓存不许把来源也一起复用");
        assertTrue(second.declaresClass("a/A"), "类必须仍然在表里");
    }

    @Test
    void samePathWithNewContentYieldsANewIndex() throws IOException {
        Path jar = temp.resolve("one.jar");
        jarWith(jar, "a/A.class", classBytes("a/A", "a/B"));
        HostClassIndex before = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(jar)));

        Files.delete(jar);
        jarWith(jar, "a/A.class", classBytes("a/A", "a/C"));
        HostClassIndex after = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(jar)));

        assertEquals("a.B", superOf(before, "a/A"));
        assertEquals("a.C", superOf(after, "a/A"), "内容变了必须重新解析，不能拿旧事实冒充");
    }

    @Test
    void shareParseSwitchCanBeTurnedOff() {
        assertTrue(HostClassIndex.shareParse(), "默认开着");
        System.setProperty(HostClassIndex.SHARE_PARSE_PROPERTY, "0");
        assertFalse(HostClassIndex.shareParse(), "=0 必须报告关闭，回到逐次解析");
        System.clearProperty(HostClassIndex.SHARE_PARSE_PROPERTY);
        assertTrue(HostClassIndex.shareParse(), "清掉开关后回到默认");
    }

    private static String superOf(HostClassIndex index, String className) {
        return index.facts(className)
                .orElseThrow(() -> new AssertionError("索引里没有 " + className))
                .superClassName()
                .orElseThrow(() -> new AssertionError(className + " 没有父类"));
    }

    /** 造一个只含一个类的最小 class 文件：内部名 + 指定的直接父类。 */
    private static byte[] classBytes(String internalName, String superInternalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, superInternalName, null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void jarWith(Path jar, String name, byte[] content) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry(name));
            out.write(content);
            out.closeEntry();
        }
    }
}
