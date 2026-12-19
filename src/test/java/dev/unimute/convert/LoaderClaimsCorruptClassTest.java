package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 制品里一条 {@code .class} 字节坏了：**带码拒绝，不许让我们自己崩**。
 *
 * <p>实测事故（{@code scripts/robustness} 的 {@code file-corrupt-class}）：真实制品里一条类被截断，判格式时
 * {@link LoaderClaims} 里那个 {@code new ClassReader(...)} 抛 {@code ArrayIndexOutOfBoundsException}，
 * 整份制品以「加载器自身崩溃」（{@code [INTERNAL_DEFECT]}，exit 3）收场——明明是模组的包坏了，
 * 玩家看到的却是加载器坏了。同一种坏类字节在诊断面（{@code HostClassIndex#indexClass}）早就有守卫，
 * 装载面没有。
 *
 * <p>三条方向都钉住：①截断到只剩类文件头 → 拒绝并指出「连头都没写完」；②头完整、常量池被截断 → 同样拒绝；
 * ③完整制品照旧判出格式（拒绝面不许扩到正常制品）。
 */
class LoaderClaimsCorruptClassTest {

    private static final String MOD_CLASS = "com.example.corruptmod.ExampleMod";
    private static final String BROKEN_CLASS = "com.example.corruptmod.Broken.class";
    private static final String NEOFORGE_MOD_ANNOTATION = "Lnet/neoforged/fml/common/Mod;";

    /** JVMS §4.1 的最小类文件头：魔数 4 + 次/主版本 4 + 常量池计数 2。 */
    private static final int CLASS_HEADER_BYTES = 10;

    @Test
    void aClassTruncatedToItsHeaderIsRefusedWithACode(@TempDir Path directory) throws IOException {
        LoaderClaims.Selection selection = select(directory, truncated(CLASS_HEADER_BYTES - 2));

        LoaderClaims.CorruptClassBytes corrupt = assertInstanceOf(
                LoaderClaims.CorruptClassBytes.class, selection, "坏类字节必须带码拒绝，不许抛出来：" + selection);
        assertEquals(BROKEN_CLASS, corrupt.entry(), "拒绝理由要点名是哪一条类字节坏了");
        assertTrue(corrupt.refusal().detail().contains(BROKEN_CLASS),
                "理由里要有条目名：" + corrupt.refusal().detail());
        assertTrue(corrupt.refusal().detail().contains("类文件头"),
                "短到连头都没写完时，理由要说清是头不完整（截断形态），而不是让我们去猜 ASM 的越界下标：" + corrupt.refusal().detail());
    }

    /**
     * 头完整、常量池截断：下载中断最常见的形态，ASM 在读常量池时越界。
     *
     * <p>这一档的意义在于那条守卫不能只在「最短的输入」上成立——坏字节的位置在不同长度上落在不同区段。
     */
    @Test
    void aClassTruncatedInsideTheConstantPoolIsRefusedToo(@TempDir Path directory) throws IOException {
        LoaderClaims.Selection selection = select(directory, truncated(40));

        LoaderClaims.CorruptClassBytes corrupt = assertInstanceOf(
                LoaderClaims.CorruptClassBytes.class, selection, "常量池截断同样必须带码拒绝：" + selection);
        assertTrue(corrupt.refusal().detail().contains("40 字节"),
                "理由里要有这条类字节的实际长度，排障者据此判断是不是下载不完整：" + corrupt.refusal().detail());
    }

    /** 正例：没有任何坏类字节的制品照旧判出格式。 */
    @Test
    void aWellFormedArtifactIsStillClassified(@TempDir Path directory) throws IOException {
        LoaderClaims.Selection selection = select(directory, null);

        assertInstanceOf(LoaderClaims.Chosen.class, selection, "正常制品不许被这条守卫波及：" + selection);
    }

    /** 码与诊断面同一族：模组缺陷，不新造一个只有这一处产出的码。 */
    @Test
    void theRefusalCarriesTheRegisteredArchiveCode(@TempDir Path directory) throws IOException {
        LoaderClaims.CorruptClassBytes corrupt = assertInstanceOf(
                LoaderClaims.CorruptClassBytes.class, select(directory, truncated(8)));

        LoadRefusal refusal = corrupt.refusal();
        assertEquals(Refusals.MOD_ARCHIVE_UNREADABLE, refusal.code(),
                "坏类字节归「制品读不动」（模组缺陷），与 host 索引那一路同码");
        assertEquals("corruptmod-1.0.0.jar", refusal.subject(), "subject 是制品名：谁的问题就写谁");
    }

    /** 观测行要能定位到条目，否则启动摘要里只剩一句「有东西坏了」。 */
    @Test
    void theObservationLineNamesTheEntry(@TempDir Path directory) throws IOException {
        LoaderClaims.CorruptClassBytes corrupt = assertInstanceOf(
                LoaderClaims.CorruptClassBytes.class, select(directory, truncated(8)));

        assertTrue(corrupt.notes().stream().anyMatch(line -> line.contains(BROKEN_CLASS)),
                "观测行要带条目名：" + corrupt.notes());
    }

    /** {@code refusalFor} 是拒绝记录的唯一出口：新结局必须从那里出来，否则调用方拿不到码。 */
    @Test
    void refusalForAnswersForTheNewOutcome(@TempDir Path directory) throws IOException {
        Path jar = write(directory, truncated(8));
        LoaderClaims.Selection selection = LoaderClaims.select(SourceJar.open(jar));

        assertTrue(LoaderClaims.refusalFor(SourceJar.open(jar), selection).isPresent(),
                "refusalFor 必须认识这个结局，否则调用方只能自己另写一份理由");
    }

    private static LoaderClaims.Selection select(Path directory, byte[] brokenClass) throws IOException {
        return LoaderClaims.select(SourceJar.open(write(directory, brokenClass)));
    }

    private static Path write(Path directory, byte[] brokenClass) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/neoforge.mods.toml",
                ModJarBuilder.NEOFORGE_METADATA.getBytes(StandardCharsets.UTF_8));
        entries.put(MOD_CLASS.replace('.', '/') + ".class", annotatedModClass());
        if (brokenClass != null) {
            entries.put(BROKEN_CLASS, brokenClass);
        }
        return ModJarBuilder.write(directory, "corruptmod-1.0.0.jar", entries);
    }

    /** 坏法是「被截断」，不是「我们造的假 class」：取真实编译产物的前 N 字节。 */
    private static byte[] truncated(int length) {
        byte[] full = annotatedModClass();
        assertTrue(full.length > length, "样本类本身要够长，截断才有意义：" + full.length);
        return Arrays.copyOf(full, length);
    }

    /** 带 {@code @Mod} 的最小类：判定需要「描述符被代码实质化」，所以不能只放一份 toml。 */
    private static byte[] annotatedModClass() {
        ClassWriter writer = new ClassWriter(0);
        String internalName = MOD_CLASS.replace('.', '/');
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor annotation = writer.visitAnnotation(NEOFORGE_MOD_ANNOTATION, true);
        annotation.visit("value", "corruptmod");
        annotation.visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
