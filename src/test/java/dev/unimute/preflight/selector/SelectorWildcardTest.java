package dev.unimute.preflight.selector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostClassIndex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 通配选择器（{@code name*} / {@code name+} / 裸 {@code *}）的解析。
 *
 * <p>真实制品里 {@code method_18099*}、{@code <init>*}、modernfix 的裸 {@code *} 都是这个形态。
 * 上游语义是「该前缀下的全部方法、全部应用」，所以多命中必须展开成全部成员，不能记成歧义缺口——
 * 把它压成一档会删掉玩家本来该有的几处注入，而日志里只剩一行「我们不知道选哪个」。
 */
class SelectorWildcardTest {

    private static final String TARGET = "a.b.Target";

    @Test
    void wildcardPrefixExpandsAllMatches(@TempDir Path directory) throws IOException {
        HostClassIndex index = hostIndex(directory);

        SelectorResolver.Parsed.Wildcard wildcard = assertInstanceOf(
                SelectorResolver.Parsed.Wildcard.class,
                SelectorResolver.parse("render*"),
                "通配是合法形态，不是畸形");
        assertEquals("render", wildcard.prefix());

        SelectorResolver.Resolution.Multiple multiple = assertInstanceOf(
                SelectorResolver.Resolution.Multiple.class,
                SelectorResolver.resolve(index, TARGET, "render*"),
                "同名命中两处重载必须展开成两条落点，不是歧义也不是缺口");
        assertEquals(List.of("render()V", "render(I)V"), multiple.members(),
                "同名全部重载；名字不同的 renderAll 不在命中里");
    }

    @Test
    void singleWildcardHitIsAnOrdinaryUniqueResolution(@TempDir Path directory) throws IOException {
        HostClassIndex index = hostIndex(directory);

        SelectorResolver.Resolution.Unique unique = assertInstanceOf(
                SelectorResolver.Resolution.Unique.class,
                SelectorResolver.resolve(index, TARGET, "tick*"));
        assertEquals("tick()V", unique.member());
    }

    @Test
    void bareQuantifierMeansAllMethodsNotNoMethods(@TempDir Path directory) throws IOException {
        HostClassIndex index = hostIndex(directory);

        SelectorResolver.Resolution.Multiple all = assertInstanceOf(
                SelectorResolver.Resolution.Multiple.class,
                SelectorResolver.resolve(index, TARGET, "*"),
                "裸 * 是「全部方法」，名字为空不是缺名字");
        assertEquals(List.of("render()V", "render(I)V", "renderAll()V", "tick()V"), all.members(),
                "裸 * 取全部方法（含 render 的两个重载）");
    }

    @Test
    void wildcardZeroMatchStaysDistinctFromRegexAndFromMissingMembers(@TempDir Path directory) throws IOException {
        HostClassIndex index = hostIndex(directory);

        SelectorResolver.Code zero = ((SelectorResolver.Resolution.Unresolved)
                SelectorResolver.resolve(index, TARGET, "jump*")).code();
        assertEquals(SelectorResolver.Code.SELECTOR_UNRESOLVED, zero,
                "零命中是「宿主里没有这个前缀」，不是缺口");
        assertEquals(
                SelectorResolver.Code.SELECTOR_UNRESOLVED,
                ((SelectorResolver.Resolution.Unresolved) SelectorResolver.resolve(index, TARGET, "/<init>/")).code(),
                "正则选择器仍走它自己的码，不能和通配混成一种");
        assertEquals(
                SelectorResolver.Code.SELECTOR_UNRESOLVED,
                ((SelectorResolver.Resolution.Unresolved) SelectorResolver.resolve(index, TARGET, "jump")).code(),
                "宿主里没有的名字仍是「查不到」");
        SelectorResolver.Resolution zeroMatch = SelectorResolver.resolve(index, TARGET, "jump*");
        assertInstanceOf(SelectorResolver.Resolution.Unresolved.class, zeroMatch,
                "零命中必须落在 Unresolved：它既不是缺口也不是多命中");
        assertTrue(((SelectorResolver.Resolution.Unresolved) zeroMatch).detail().contains("没有"),
                "零命中的理由要说清探过哪儿");
    }

    private static HostClassIndex hostIndex(Path directory) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "a/b/Target", null, "java/lang/Object", null);
        emit(writer, "tick", "()V");
        emit(writer, "render", "()V");
        emit(writer, "render", "(I)V");
        emit(writer, "renderAll", "()V");
        writer.visitEnd();

        Path jar = directory.resolve("host.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("a/b/Target.class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return HostClassIndex.ofJars(java.util.List.of(jar));
    }

    private static void emit(ClassWriter writer, String name, String descriptor) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
    }
}
