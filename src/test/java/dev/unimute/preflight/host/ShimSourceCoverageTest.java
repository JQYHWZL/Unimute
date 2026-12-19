package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.InjectionTargetRegistry.ClassCoverage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 垫片包里的类：**「垫片确实没有它」只有在垫片源收过之后才是可判结论**。
 *
 * <p>这一档此前只有一个结局：索引里没有垫片来源，于是模组点名的 {@code net/minecraftforge/**}
 * 目标查不到时，我们只能记「我们没看垫片」（我方未证）。两句话的归因正好相反——
 * 前者要模组作者去改目标，后者要我们补来源。压成一个结局，玩家就会拿着一件其实写错了的模组来骂我们，
 * 或者反过来。
 *
 * <p>三条用例的唯一变量是**垫片源有没有收**：
 *
 * <ol>
 *   <li>没收藏片源 → 垫片包里的类查不到时 {@code coverage=INCOMPLETE}，拒绝理由写明「我们没看垫片面」；</li>
 *   <li>按名单收藏片源 → 名单里的类变成在场（成员覆盖 PARTIAL），且覆盖度回到 COMPLETE；</li>
 *   <li>同一次收藏片源之后，**不在名单里**的垫片包类是可判的否定（COMPLETE + 理由点出「垫片确实没有」）。</li>
 * </ol>
 */
class ShimSourceCoverageTest {

    private static final String SHIM_EVENT = "net.minecraftforge.eventbus.api.Event";
    private static final String SHIM_ABSENT = "net.minecraftforge.eventbus.api.NoSuchEventInThisVersion";
    private static final String HOST_CLASS = "net/minecraft/World";

    @Test
    void aShimPackageTargetIsNotProvablyAbsentUntilTheShimSourceIsCollected(@TempDir Path directory)
            throws IOException {
        JarInjectionTargetRegistry registry = completeRegistry(directory);

        assertEquals(ClassCoverage.INCOMPLETE, registry.classCoverage(SHIM_ABSENT),
                "没收藏片源就说「这个垫片类不存在」，等于替我们的视野缺口给模组定罪: "
                        + registry.attributionEvidence(SHIM_ABSENT));

        JarInjectionTargetRegistry.Resolution.Unresolved unresolved = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Unresolved.class,
                registry.resolve(SHIM_EVENT, "getPhase()Ljava/lang/Object;"));
        String detail = unresolved.refusal().detail();
        assertTrue(detail.contains("本次没有按名单收垫片源"),
                () -> "拒绝理由必须写出「我们没看垫片面」，否则读的人会去查一个不存在的类: " + detail);
        assertTrue(detail.contains("不许写成模组写错"), detail);
    }

    @Test
    void collectingTheShimSourceByNameMakesItsClassesPresent(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = completeRegistry(directory).withShimClasses(Set.of(SHIM_EVENT),
                "用例：按名单收源");

        assertEquals(ClassCoverage.COMPLETE,
                registry.classCoverage(SHIM_EVENT),
                "垫片源收过、类在名单里：它在我们手上，不是一个缺失的类: "
                        + registry.attributionEvidence(SHIM_EVENT));
        assertTrue(registry.shimSource().orElseThrow().classes().contains(SHIM_EVENT),
                "名单要留着：摘要与拒绝理由都读它");
        assertTrue(registry.shimSourceLine().contains("state=present")
                        && registry.shimSourceLine().contains("classes=1"),
                () -> "垫片源自证行必须写清收没收到、收到几个类: " + registry.shimSourceLine());

        JarInjectionTargetRegistry.Resolution.Unresolved member = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Unresolved.class,
                registry.resolve(SHIM_EVENT, "getPhase()Ljava/lang/Object;"));
        assertTrue(member.refusal().detail().contains("member-coverage=PARTIAL")
                        || member.refusal().detail().contains("没读到它的成员表"),
                () -> "名单只说得清「类在」，说不清成员表：这一条必须是我方未证: " + member.refusal().detail());
    }

    @Test
    void aShimClassMissingFromACollectedFaceBecomesADecidableAbsence(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry registry = completeRegistry(directory)
                .withShimClasses(Set.of(SHIM_EVENT), "用例：按名单收源");

        assertEquals(ClassCoverage.COMPLETE, registry.classCoverage(SHIM_ABSENT),
                "垫片源收过之后，「不在名单里」是一条可判事实: "
                        + registry.attributionEvidence(SHIM_ABSENT));

        JarInjectionTargetRegistry.Resolution.Unresolved unresolved = assertInstanceOf(
                JarInjectionTargetRegistry.Resolution.Unresolved.class,
                registry.resolve(SHIM_ABSENT, "getPhase()Ljava/lang/Object;"));
        String detail = unresolved.refusal().detail();
        assertTrue(detail.contains("垫片确实没有这个类"),
                () -> "拒绝理由要点明这是可判结论，而不是又一次「我们没看」: " + detail);
        assertTrue(detail.contains("本次垫片源已收"), detail);
    }

    @Test
    void theShippedListIsTheOtherWayToCollectTheSameFace(@TempDir Path directory) throws IOException {
        Path dist = directory.resolve("unimute-loader.jar");
        jar(dist, Map.of(
                SHIM_EVENT.replace('.', '/'),
                classBytes(SHIM_EVENT.replace('.', '/'), "java/lang/Object")));
        Path list = directory.resolve("unimute-shim-classes.tsv");
        Files.writeString(list, SHIM_EVENT + "\n", StandardCharsets.UTF_8);
        // 发行件清单那张表由产出方写：这里直接把同一份内容打进它自己的条目里，模拟 loader-dist 的产物。
        jarWithEntry(dist, HostIndexJarBuilder.SHIM_ENTRY, Files.readAllBytes(list));

        JarInjectionTargetRegistry registry = completeRegistry(directory).withShimList(dist);

        assertTrue(registry.shimSource().orElseThrow().origin().startsWith("shim-list:"),
                "来处要说清是发行件清单，不是现场枚举: " + registry.shimSourceLine());
        assertEquals(ClassCoverage.COMPLETE, registry.classCoverage(SHIM_ABSENT),
                "产物自带清单也是收藏片源的一种：缺席结论同样成立");
    }

    @Test
    void aNonShimPackageClassIsUnaffectedByTheShimSource(@TempDir Path directory) throws IOException {
        JarInjectionTargetRegistry withFace =
                completeRegistry(directory).withShimClasses(Set.of(SHIM_EVENT), "用例：按名单收源");

        assertEquals(ClassCoverage.COMPLETE, withFace.classCoverage("net.minecraft.NoSuchClass"),
                "垫片源只改垫片包那一档：宿主命名空间里的否定一直是有证据的");
    }

    // ---- 夹具：一份 COMPLETE 的宿主索引 ----

    private static JarInjectionTargetRegistry completeRegistry(Path directory) throws IOException {
        Path client = jar(directory.resolve("client.jar"), Map.of(
                HOST_CLASS, classBytes(HOST_CLASS, "java/lang/Object")));
        List<HostClassIndex.IndexSource> sources = List.of(HostClassIndex.IndexSource.host(client));
        Path artifacts = jar(directory.resolve("mod.jar"), Map.of(
                "m/M", classBytes("m/M", "java/lang/Object")));
        return JarInjectionTargetRegistry.fromClientSources(
                        sources,
                        naming(directory),
                        null,
                        new JarInjectionTargetRegistry.LibraryInventory(0, 0))
                .withArtifactClasses(HostClassIndex.ofJar(artifacts));
    }

    private static HostNameMappings naming(Path directory) throws IOException {
        Path tiny = directory.resolve("mappings.tiny");
        Files.writeString(
                tiny, "tiny\t2\t0\tofficial\tintermediary\nc\tnet/minecraft/World\tnet/minecraft/World\n",
                StandardCharsets.UTF_8);
        return HostNameMappings.fromTinyV2("intermediary", tiny);
    }

    private static Path jar(Path target, Map<String, byte[]> classes) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return target;
    }

    /** 往已存在的 jar 里追加一个非 class 条目（发行件的垫片清单就是这么进去的）。 */
    private static void jarWithEntry(Path target, String entryName, byte[] bytes) throws IOException {
        java.util.Map<String, byte[]> existing = new java.util.LinkedHashMap<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(target.toFile())) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                try (java.io.InputStream in = zip.getInputStream(entry)) {
                    existing.put(entry.getName(), in.readAllBytes());
                }
            }
        }
        existing.put(entryName, bytes);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, byte[]> entry : existing.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }

    private static byte[] classBytes(String internalName, String superName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, superName, null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "own", "()V", null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
