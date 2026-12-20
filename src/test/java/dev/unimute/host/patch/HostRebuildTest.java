package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 宿主重建的三条硬判据，各配一条正例或反例。
 *
 * <p><b>为什么反例比正例重要。</b>上游那一套 patcher 的缺陷不是「会失败」，而是<b>失败的方式</b>：
 * 输出流已经开在目标路径上，校验和对不上时抛异常走人，目标路径上留下半份补丁后的 jar。消费方读它不报错，
 * 症状到链接期才出现。所以这里的反例故意让「第二条补丁」失败——第一条的字节此时已经写进临时文件，
 * 正是那个时刻——然后看三件事：目标路径上没有文件、临时文件被删掉、失败行点名了哪条补丁哪个类哪一步。
 *
 * <p><b>sha 由用例自己算</b>（{@link #sha(byte[])} 用 {@code MessageDigest}），不调产品那套：
 * 台账说「补丁前后是这个 sha」，就要能被外部用另一种实现复算出来；用产出的同一个函数验自己，
 * 验的是「两处都写错了也一样」。
 */
class HostRebuildTest {

    private static final String PROBE = "sample/Probe";
    private static final String OTHER = "sample/Other";

    @Test
    void aRebuildThatLandsEveryPatchAttestsBothShasPerClassAndKeepsTheRestVerbatim(@TempDir Path directory)
            throws IOException {
        Path source = sourceJar(directory);
        byte[] probeBefore = entryBytes(source, PROBE + ".class");
        byte[] probeAfter = classBytes(PROBE, true);
        byte[] otherBefore = entryBytes(source, OTHER + ".class");
        byte[] otherAfter = classBytes(OTHER, true);
        Path target = directory.resolve("rebuilt.jar");

        List<HostRebuild.ClassPatch> patches = List.of(
                new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), probeAfter, sha(probeAfter)),
                new HostRebuild.ClassPatch("OtherDonor", OTHER, sha(otherBefore), otherAfter, sha(otherAfter)));
        HostRebuild.Attestation[] holder = new HostRebuild.Attestation[1];
        String printed = captureOut(() -> holder[0] = HostRebuild.rebuild(source, target, patches));
        HostRebuild.Attestation attestation = holder[0];

        assertTrue(Files.isRegularFile(target), "成功路径必须真的产出目标文件：" + target);
        try (ZipFile rebuilt = new ZipFile(target.toFile())) {
            assertArrayEquals(probeAfter, read(rebuilt, PROBE + ".class"), "补过的类必须是补丁后的字节");
            assertArrayEquals(otherAfter, read(rebuilt, OTHER + ".class"), "第二条补丁同样要落地");
            assertEquals("kept", new String(read(rebuilt, "data/keep.txt"), StandardCharsets.UTF_8),
                    "没被点名的条目必须原样搬过去");
            assertEquals("Manifest-Version: 1.0\r\n\r\n",
                    new String(read(rebuilt, "META-INF/MANIFEST.MF"), StandardCharsets.UTF_8),
                    "清单是消费方开 jar 时读的第一条，不许在重建里丢");
        }

        // 台账：逐类前后 sha 与用例自己算的逐字相等（可外部复算）。
        assertEquals(2, attestation.patched().size(), "补了两个类就要有两条自证，少一条就是有一个类没人作证");
        assertEquals(sha(probeBefore), attestation.patched().get(0).sourceSha256(), "补丁前 sha 必须来自源 jar 里那条条目");
        assertEquals(sha(probeAfter), attestation.patched().get(0).patchedSha256(), "补丁后 sha 必须是用例复算得出的那份");
        assertEquals(probeBefore.length, attestation.patched().get(0).sourceBytes(), "字节数同样要自证");
        assertEquals(probeAfter.length, attestation.patched().get(0).patchedBytes(), "字节数同样要自证");
        assertEquals(2, attestation.copiedEntries(), "清单与 keep.txt 两条原样搬过去——零作用的那一栏也要报数");
        assertTrue(attestation.atomicMove(), "同目录改名在本机 NTFS 上是原子的；不成立时台账必须写 atomic=false");
        assertEquals(sha(Files.readAllBytes(target)), attestation.targetSha256(),
                "汇总 sha 必须是产出文件本身的 sha，外部 sha256sum 对得上");
        assertEquals(Files.size(target), attestation.targetBytes(), "汇总字节数同样要能被外部核对");

        // 台账行：人读得懂、且一行一条，不许把 sha 挤进同一行里分不开。
        assertTrue(printed.contains("host-rebuild class=" + PROBE + " patch=ProbeDonor before=" + sha(probeBefore)
                        + " after=" + sha(probeAfter)),
                "每个类一行、前后 sha 都在，读者才能逐条复算：" + printed);
        assertTrue(printed.contains("patched=2 copied=2"), "汇总行要报出补了几个类、原样搬了几条：" + printed);
        assertEquals(List.of(), scratch(directory), "成功路径同样不许留下临时文件");
    }

    /**
     * 关键反例：第二条补丁的前置 sha 对不上，而第一条此时**已经写进临时文件**。
     *
     * <p>这正是上游留半份 jar 的那个时刻。这里要证明的是「目标路径上什么都没有」是**被检查过**的结论，
     * 不是「没抛别的错」推出来的：目录内容逐条列出来比。
     */
    @Test
    void aMismatchOnTheSecondPatchLeavesNeitherAHalfJarNorAScratchFile(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        byte[] probeBefore = entryBytes(source, PROBE + ".class");
        byte[] probeAfter = classBytes(PROBE, true);
        byte[] otherAfter = classBytes(OTHER, true);
        Path target = directory.resolve("rebuilt.jar");

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(
                        new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), probeAfter, sha(probeAfter)),
                        new HostRebuild.ClassPatch("OtherDonor", OTHER, sha("not-the-source-bytes"), otherAfter,
                                sha(otherAfter)))));

        assertTrue(refused.getMessage().contains(HostRebuild.HOST_REBUILD_FAILED),
                "失败必须带码，否则报表里这条重建消失在「其它」：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("patch=OtherDonor"),
                "码后面必须点名是哪一条补丁：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("class=" + OTHER), "还要点名哪个类：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("step=verify-before"), "还要点名哪一步：" + refused.getMessage());
        assertTrue(refused.getMessage().contains("已写入 1 条"),
                "这一行是「失败发生在写完第一条之后」的证据——没有它，本用例证明不了原子性：" + refused.getMessage());

        assertFalse(Files.exists(target), "目标路径上不许有半成品：失败发生在第一条补丁已经写进临时文件之后");
        assertEquals(List.of("source.jar"), names(directory),
                "临时文件必须被删掉，目录里只该剩输入与（不存在）产出：" + names(directory));
    }

    /** 目标已经有一份上一轮的产物时，失败必须让它逐字节不变——不许出现「新的一半 + 旧的一半」。 */
    @Test
    void anExistingTargetKeepsEveryByteWhenTheRebuildFails(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        Path target = directory.resolve("rebuilt.jar");
        byte[] previous = "previous-complete-rebuild".getBytes(StandardCharsets.UTF_8);
        Files.write(target, previous);
        byte[] probeAfter = classBytes(PROBE, true);

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha("stale-source-bytes"), probeAfter,
                        sha(probeAfter)))));

        assertTrue(refused.getMessage().contains("step=verify-before"), "这一步失败的码与步名：" + refused.getMessage());
        assertArrayEquals(previous, Files.readAllBytes(target),
                "上一份产物必须逐字节不变：混着新旧字节的 jar 读起来不报错，症状要到链接期才出现");
        assertEquals(List.of("rebuilt.jar", "source.jar"), names(directory), "临时文件不许留在目录里：" + names(directory));
    }

    /** 空计划与「改 0 字节」的补丁都是零作用，必须拒——成功返回等于让调用方以为重建过。 */
    @Test
    void anEmptyOrZeroEffectPlanIsRefusedInsteadOfReportingASuccessfulRebuild(@TempDir Path directory)
            throws IOException {
        Path source = sourceJar(directory);
        Path target = directory.resolve("rebuilt.jar");
        byte[] probeBefore = entryBytes(source, PROBE + ".class");
        byte[] probeAfter = classBytes(PROBE, true);

        IllegalStateException empty = assertThrows(IllegalStateException.class,
                () -> HostRebuild.rebuild(source, target, List.of()));
        assertTrue(empty.getMessage().contains("step=plan") && empty.getMessage().contains("patches=0"),
                "空计划要说出「0 条补丁」这件事本身：" + empty.getMessage());

        IllegalStateException noOp = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), probeAfter,
                        sha(probeBefore)))));
        assertTrue(noOp.getMessage().contains("step=plan") && noOp.getMessage().contains("改 0 字节"),
                "声明前后同一个 sha 的补丁什么都没做，不许当成功：" + noOp.getMessage());

        IllegalStateException duplicate = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(
                        new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), probeAfter, sha(probeAfter)),
                        new HostRebuild.ClassPatch("ProbeDonor2", PROBE, sha(probeBefore), probeAfter,
                                sha(probeAfter)))));
        assertTrue(duplicate.getMessage().contains("ProbeDonor 与 ProbeDonor2"),
                "同一个类被两条补丁声明必须点名两个来源：" + duplicate.getMessage());
        assertFalse(Files.exists(target), "三种零作用都被拒，目标路径不该出现任何东西");
    }

    /** 载荷与自己声明的 sha 不符：这是「补出来的字节不是我以为的那份」，必须比写入更早发现。 */
    @Test
    void aPayloadThatDoesNotMatchItsDeclaredShaIsRefusedBeforeAnythingIsWritten(@TempDir Path directory)
            throws IOException {
        Path source = sourceJar(directory);
        Path target = directory.resolve("rebuilt.jar");
        byte[] probeBefore = entryBytes(source, PROBE + ".class");

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), classBytes(PROBE, true),
                        sha(classBytes(OTHER, true))))));

        assertTrue(refused.getMessage().contains("step=verify-after"),
                "载荷与声明的补丁后 sha 不符，是 verify-after 那一档：" + refused.getMessage());
        assertFalse(Files.exists(target), "计划阶段就拒，目标路径不会被创建");
        assertEquals(List.of("source.jar"), names(directory), "计划阶段就拒，临时文件也不该出现：" + names(directory));
    }

    /** 载荷是另一个类的字节：补进去等于把两个类的内容对调，必须在计划阶段就拒。 */
    @Test
    void aPayloadBelongingToAnotherClassIsRefusedByItsShape(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        byte[] probeBefore = entryBytes(source, PROBE + ".class");
        byte[] wrongClass = classBytes(OTHER, true);

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> HostRebuild.rebuild(source, directory.resolve("rebuilt.jar"),
                        List.of(new HostRebuild.ClassPatch("ProbeDonor", PROBE, sha(probeBefore), wrongClass,
                                sha(wrongClass)))));

        assertTrue(refused.getMessage().contains("step=verify-shape") && refused.getMessage().contains(OTHER),
                "形态不符要说出「这段字节其实是哪个类」：" + refused.getMessage());
    }

    /** 声明了要补、源 jar 里没有这个类：不许当成「这条规则本来不用补」静默少做。 */
    @Test
    void aPatchForAClassTheHostJarDoesNotHaveIsRefusedAsAnUnmetDeclaration(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        Path target = directory.resolve("rebuilt.jar");
        byte[] absentAfter = classBytes("sample/Absent", true);

        IllegalStateException refused = assertThrows(IllegalStateException.class, () -> HostRebuild.rebuild(source, target,
                List.of(new HostRebuild.ClassPatch("AbsentDonor", "sample/Absent", sha(classBytes("sample/Absent", false)),
                        absentAfter, sha(absentAfter)))));

        assertTrue(refused.getMessage().contains("step=read-source") && refused.getMessage().contains("sample/Absent"),
                "少了哪个类、缺几条，都要点名：" + refused.getMessage());
        assertFalse(Files.exists(target), "命中不了任何目标时目标路径也不许出现半成品");
        assertEquals(List.of("source.jar"), names(directory), "临时文件必须被清掉：" + names(directory));
    }

    // ---------------------------------------------------------------- 夹具

    /** 一份宿主 jar 的小样：清单、两个类、一条资源。条目顺序固定（{@code Probe} 在 {@code Other} 之前）。 */
    private static Path sourceJar(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        entries.put(PROBE + ".class", classBytes(PROBE, false));
        entries.put("data/keep.txt", "kept".getBytes(StandardCharsets.UTF_8));
        entries.put(OTHER + ".class", classBytes(OTHER, false));
        Path jar = directory.resolve("source.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    /** {@code patched=true} 时多一个 {@code unimutePatchMarker()I}——补丁面长出来的成员就是这么一条。 */
    private static byte[] classBytes(String internalName, boolean patched) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 1);
        constructor.visitEnd();
        if (patched) {
            MethodVisitor marker = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                    "unimutePatchMarker", "()I", null, null);
            marker.visitCode();
            marker.visitIntInsn(Opcodes.BIPUSH, 7);
            marker.visitInsn(Opcodes.IRETURN);
            marker.visitMaxs(1, 0);
            marker.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] entryBytes(Path jar, String name) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return read(zip, name);
        }
    }

    private static byte[] read(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            throw new IllegalStateException("夹具 jar 里没有 " + name + "：" + names(zip));
        }
        try (InputStream input = zip.getInputStream(entry)) {
            return input.readAllBytes();
        }
    }

    private static List<String> names(ZipFile zip) {
        List<String> names = new ArrayList<>();
        zip.stream().map(ZipEntry::getName).sorted().forEach(names::add);
        return names;
    }

    /** 目录里的文件名（不含路径），排序后比：多一个临时文件就是一条失败。 */
    private static List<String> names(Path directory) throws IOException {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    /** 目录里残留的临时文件：成功路径同样要查，不然「有清理」这件事没被证明过。 */
    private static List<String> scratch(Path directory) throws IOException {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".tmp")).toList();
        }
    }

    /** 用例自己的 sha256：台账要能被另一种实现复算，用产出的同一个函数验自己等于没验。 */
    private static String sha(String text) {
        return sha(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("测试环境没有 SHA-256", absent);
        }
    }

    private static String captureOut(Runnable action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
