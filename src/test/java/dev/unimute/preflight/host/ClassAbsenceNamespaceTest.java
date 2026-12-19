package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.preflight.InjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 「索引里没有这个类」与「这个类不存在」是两件事。
 *
 * <p>索引按 official 名建、选择器写 intermediary 名时，类其实就在索引里，只差一次名字换算。
 * 这时如果拒绝理由说「映射表里也没有」，读的人会去查一个不存在的类，而真正要修的是建索引那一步。
 */
class ClassAbsenceNamespaceTest {

    @Test
    void intermediaryTargetAgainstAnOfficialKeyedIndexIsReportedAsWiringNotAbsence(@TempDir Path dir)
            throws IOException {
        HostClassIndex index = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(hostJar(dir))));
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index, projection(dir));

        InjectionTargetRegistry.Resolution resolution = registry.resolve("net.minecraft.class_340", "tick()V");

        LoadRefusal refusal = assertInstanceOf(InjectionTargetRegistry.Resolution.Unresolved.class, resolution)
                .refusal();
        // 这份索引没有库清单、也没有 provenance，覆盖度算不出来（`8f153a3d0` 起 `viewForIndexContents()`
        // 按 `coverageFor()` 取证据，不再硬编码 COMPLETE），于是这句否定过不了归因闸，换成对侧码：
        // 归因落在加载器这一栏——这正是本用例要的那句话（「要修的是建索引那一步」，不是模组写错）。
        assertEquals(
                "MIXIN_TARGET_COVERAGE_UNPROVEN",
                refusal.code(),
                "覆盖算不出来时只许记加载器未证；原码要在 detail 的 degraded-from 里留痕: " + refusal);
        assertInstanceOf(
                dev.unimute.failure.Attribution.LoaderInternal.class,
                refusal.attribution(),
                "「索引键与选择器命名空间错位」是建索引那一步的事，归因必须在加载器这一栏: " + refusal);
        String detail = refusal.detail();
        assertTrue(
                detail.contains("degraded-from=MIXIN_TARGET_CLASS_UNRESOLVED"),
                "「索引里没有这个类」这条事实不许被降级吃掉: " + detail);
        assertTrue(detail.contains("official = epq"), "理由必须给出映射表认得的那种写法: " + detail);
        assertTrue(detail.contains("接线问题"), "索引键与选择器命名空间错位要当成接线问题说出来: " + detail);
        assertFalse(
                detail.contains("映射表里也没有"), "映射表明明认得这个类，不许说映射表里没有: " + detail);
    }

    @Test
    void aNameNoMappingKnowsIsStillReportedAsOutsideTheHost(@TempDir Path dir) throws IOException {
        HostClassIndex index = HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(hostJar(dir))));
        JarInjectionTargetRegistry registry = new JarInjectionTargetRegistry(index, projection(dir));

        LoadRefusal refusal = assertInstanceOf(
                        InjectionTargetRegistry.Resolution.Unresolved.class,
                        registry.resolve("com.example.mod.Thing", "tick()V"))
                .refusal();

        assertTrue(
                refusal.detail().contains("宿主之外的类"),
                "模组自己的类确实不在映射表里，这一栏的理由要说清它是宿主之外的类: " + refusal.detail());
    }

    private static HostMemberProjection projection(Path dir) throws IOException {
        Path proguard = dir.resolve("client-mappings.txt");
        Files.writeString(proguard, "net.minecraft.world.entity.Entity -> epq:\n", StandardCharsets.UTF_8);
        Path tiny = dir.resolve("mappings.tiny");
        Files.writeString(
                tiny, "tiny\t2\t0\tofficial\tintermediary\nc\tepq\tnet/minecraft/class_340\n",
                StandardCharsets.UTF_8);
        return HostMemberProjection.join(
                HostNameMappings.fromProguardText("mojmap", proguard),
                HostNameMappings.fromTinyV2("intermediary", tiny));
    }

    private static Path hostJar(Path dir) throws IOException {
        Path jar = dir.resolve("host.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            zip.putNextEntry(new ZipEntry("epq.class"));
            zip.write(classBytes("epq"));
            zip.closeEntry();
        }
        return jar;
    }

    private static byte[] classBytes(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
