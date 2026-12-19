package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.host.HostClassIndex;
import dev.unimute.preflight.host.HostClassView;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 投影后的字节引用了索引确认不了的宿主类 ⇒ 产出 {@code HOST_INDEX_TARGET_ABSENT}，并进启动摘要的缺口台账。
 *
 * <p>这条码此前只在码表与标签表里存在（「登记在案、从不产出」）。判据按两向断，因为只有一条用例的判据
 * 通常是从没触发过的那一侧：
 *
 * <ul>
 *   <li>索引里**有**的那个类不许被记（记了就是假缺口，假缺口比真缺口更贵）；</li>
 *   <li>索引里**没有**的那个要带码、带目标类、带引用者、带判定形态出现在台账里。</li>
 * </ul>
 *
 * <p>第三条钉住「不许把两个结局写成一个」：{@code Absent}（索引在、名字不在）与 {@code Uncovered}
 * （我们答不了）共用这个码，但行里必须写明 {@code verdict=}，读的人才不需要从措辞里猜。
 */
class ProjectedTargetCoverageTest {

    private static final String PRESENT = "net/minecraft/class_100";
    private static final String ABSENT = "net/minecraft/class_999";

    @AfterEach
    void reset() {
        ProjectedTargetCoverage.clearForTest();
        ModByteProjection.drainHostGaps();
    }

    @Test
    void aHostClassTheIndexConfirmsIsNotRecorded(@TempDir Path directory) throws IOException {
        ProjectedTargetCoverage.install(viewOf(directory, PRESENT));

        ProjectedTargetCoverage.check(classReferencing(List.of(PRESENT)), "com.example.Probe", "probe");

        assertEquals(List.of(), ModByteProjection.drainHostGaps(),
                "索引里有的类不许进台账——那是假缺口，而假缺口会把读者训练成忽略这一栏");
    }

    @Test
    void aHostClassTheIndexDoesNotConfirmIsRecordedWithItsCode(@TempDir Path directory) throws IOException {
        ProjectedTargetCoverage.install(viewOf(directory, PRESENT));

        ProjectedTargetCoverage.check(classReferencing(List.of(PRESENT, ABSENT)), "com.example.Probe", "probe");
        List<String> gaps = ModByteProjection.drainHostGaps();

        assertEquals(1, gaps.size(), "只有查不到的那一个进台账：" + gaps);
        String gap = gaps.get(0);
        assertTrue(gap.contains("code=" + CapabilityGapCodes.Code.HOST_INDEX_TARGET_ABSENT.code()),
                "码必须是登记的那个常量值：" + gap);
        assertTrue(gap.contains("target=" + ABSENT), "要点名是哪个类：" + gap);
        assertTrue(gap.contains("referrer=com/example/Probe"), "要点名谁引用的它：" + gap);
        assertTrue(gap.contains("mod=probe"), "要点名哪个制品——归因按制品聚合：" + gap);
        assertTrue(gap.contains("verdict=absent"),
                "判定形态要写出来：索引在、这个名字不在（不是「我们答不了」）：" + gap);
        assertTrue(gap.contains("queried=[net/minecraft/]"), "要写清查过哪一族：" + gap);
    }

    @Test
    void theSameMissingClassIsRecordedOnceAcrossReferrers(@TempDir Path directory) throws IOException {
        ProjectedTargetCoverage.install(viewOf(directory, PRESENT));

        ProjectedTargetCoverage.check(classReferencing(List.of(ABSENT)), "com.example.First", "probe");
        ProjectedTargetCoverage.check(classReferencing(List.of(ABSENT)), "com.example.Second", "probe");

        assertEquals(1, ModByteProjection.drainHostGaps().size(),
                "同一个制品里的同一个类只记一行：台账不该被同一件事刷满");
    }

    @Test
    void aClassOutsideTheHostNamespaceIsNotOurQuestion(@TempDir Path directory) throws IOException {
        // 垫片面（我们的字节）与第三方库都不归这条判据：把 net/minecraftforge 之类算进来就是成片的假缺口。
        ProjectedTargetCoverage.install(viewOf(directory, PRESENT));

        ProjectedTargetCoverage.check(
                classReferencing(List.of("net/minecraftforge/event/TickEvent", "com/example/Other")),
                "com.example.Probe",
                "probe");

        assertEquals(List.of(), ModByteProjection.drainHostGaps(), "不是 net/minecraft/** 的一律不问");
    }

    @Test
    void theEvidenceLineSaysWhetherTheIndexWasInstalled(@TempDir Path directory) throws IOException {
        assertEquals("projected-target-index=absent", ProjectedTargetCoverage.evidence(),
                "没装视图时必须说出来——沉默会被读成「一条都没缺」");

        ProjectedTargetCoverage.install(viewOf(directory, PRESENT));

        assertEquals("projected-target-index=present", ProjectedTargetCoverage.evidence(),
                "装了之后自证行要跟着变");
    }

    @Test
    void anUnconfirmableAnswerIsNotWrittenAsAbsent(@TempDir Path directory) throws IOException {
        // 空视图 = 我们答不了（HostClassView.empty 的语义就是 Uncovered）：这一档**不记**这条码。
        // 它的正文说的是「索引里没有它」，而 Uncovered 恰恰无法断言这一点；把两者折成一个结论，
        // 就是拿「我们没能力判」当「模组/原版没有」——本项目最贵的那类误判。
        ProjectedTargetCoverage.install(HostClassView.empty("索引这一版没覆盖到"));

        ProjectedTargetCoverage.check(classReferencing(List.of(ABSENT)), "com.example.Probe", "probe");

        assertEquals(List.of(), ModByteProjection.drainHostGaps(),
                "答不了的时候不许产出「索引里没有它」这条结论——那是把查不到写成不存在");
    }

    @Test
    void aNewProjectionContextForgetsThePreviousIndexView(@TempDir Path directory) throws IOException {
        // 上一轮（例如某个跑过启动路径的用例）留下的视图必须随投影上下文一起作废：
        // 否则「投影后的字节对这个索引查不到」会记在别人的投影上，而缺口会被算到模组与垫片头上。
        ProjectedTargetCoverage.install(HostClassView.empty("上一轮留下来的"));
        ModByteProjection.installTablesForTest(List.of(), null);

        assertEquals("projected-target-index=absent", ProjectedTargetCoverage.evidence(),
                "换了投影上下文，旧视图必须作废");

        ProjectedTargetCoverage.check(classReferencing(List.of(ABSENT)), "com.example.Probe", "probe");
        assertEquals(List.of(), ModByteProjection.drainHostGaps(), "旧视图不能继续判新投影");
    }

    // ---------------------------------------------------------------- 夹具

    /** 索引里只有 {@code present} 这一个类的视图。 */
    private static HostClassView viewOf(Path directory, String present) throws IOException {
        Path classes = Files.createDirectories(directory.resolve("index-classes"));
        writeClass(classes, present);
        Path jar = directory.resolve("host-index.jar");
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(present + ".class"));
            zip.write(Files.readAllBytes(classes.resolve(present + ".class")));
            zip.closeEntry();
        }
        return new JarInjectionTargetRegistry(HostClassIndex.ofJar(jar)).hostView();
    }

    private static void writeClass(Path root, String internalName) throws IOException {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        Path target = root.resolve(internalName + ".class");
        Files.createDirectories(target.getParent());
        Files.write(target, writer.toByteArray());
    }

    /** 一个只在方法体里引用若干类型的类：引用形态就是真机上「投影后字节引用了宿主类」那一种。 */
    private static byte[] classReferencing(List<String> targets) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "com/example/Probe", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        for (String target : targets) {
            method.visitFieldInsn(Opcodes.GETSTATIC, target, "INSTANCE", "L" + target + ";");
            method.visitInsn(Opcodes.POP);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
