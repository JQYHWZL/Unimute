package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 模组自带「身份族」同名类时，**不许** child-first 自己 define 一份。
 *
 * <p>这是「一个名字一个定义者」的第二形态：第一种是宿主与应用加载器各 define 一份（`#816` 修的）；
 * 第二种是 {@link ModClassLoader#loadClass} 对**模组自己携带的类**一律 child-first——只要模组 jar 里带了
 * {@code net/fabricmc/api/ModInitializer}，模组加载器就会自己 define 一份，于是模组侧对宿主交出去的对象的强转
 * 又是「两个名字一模一样的 {@code ClassCastException}」。
 *
 * <p>判据只能有一份：{@link HostClassLoader#identityOwned(String)}。两条判据分处两地时，会出现
 * 「宿主认为模组不许覆盖、模组加载器却让它覆盖」——两边各自自洽、结果分叉。
 *
 * <p>反向也要钉住：{@code net/fabricmc/fabric/**} 属模组优先族，模组自带时必须仍由模组赢
 * （`#807` 的结论，不许被这次改动推翻）。
 */
class ModClassLoaderIdentityOwnershipTest {

    /** 一个我们没垫的身份族类名（`net/minecraft/**` 归我们独占，但树里没有这个类）。 */
    private static final String UNSHIMMED = "net.minecraft.modbundled.Vanilla";

    @Test
    void modCarriedIdentityInterfaceIsStillOurs(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("net.fabricmc.api.ModInitializer", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> ours = host.loadClass("net.fabricmc.api.ModInitializer");
            Class<?> modSide = mod.load("net.fabricmc.api.ModInitializer");

            assertSame(ours, modSide,
                    "模组自带同名入口接口时也必须用我们那份：两份定义会让模组侧的强转抛名字一模一样的 CCE");
            assertNotSame(mod, modSide.getClassLoader(),
                    "模组加载器不许自己 define 身份族：`identity-class-from-mod` 只该出现在我们没垫的类上");
            assertTrue(modSide.isInterface(), "拿到的是我们那份接口，不是模组 jar 里那个合成的类");
        }
    }

    @Test
    void modCarriedFabricApiClassStillComesFromTheMod(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass("net.fabricmc.fabric.api.biome.v1.BiomeSelectors", "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> loaded = mod.load("net.fabricmc.fabric.api.biome.v1.BiomeSelectors");

            assertSame(mod, loaded.getClassLoader(),
                    "模组优先族必须仍由模组赢（#807 的结论），这次改动不许推翻它");
            assertEquals(0, loaded.getDeclaredMethods().length,
                    "模组那份只有构造器；垫片那份有 12 个静态方法——方法表证明拿到的不是我们的桩");
        }
    }

    /**
     * 我们没垫的身份族类：模组自带的是唯一一份，必须让它用（否则整包 mixin 库这类合法形态会直接缺类），
     * **并且这件事要进启动摘要**——它是「这一格上又出现了第二个候选定义者」的唯一痕迹。
     */
    @Test
    void identityClassWeDoNotProvideFallsBackAndThatLandsInTheAbandonedSummary(@TempDir Path directory)
            throws Exception {
        int before = HostBridge.gaps().size();
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(UNSHIMMED, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            Class<?> loaded = mod.load(UNSHIMMED);
            assertSame(mod, loaded.getClassLoader(),
                    "宿主没有这个类时，模组自带的那一份就是唯一的答案；这时 child-first 是对的");

            List<HostBridge.FacadeGap> recorded = HostBridge.gaps().subList(before, HostBridge.gaps().size());
            assertTrue(recorded.stream().anyMatch(gap ->
                            gap.subject().equals("identity-class:" + UNSHIMMED.replace('.', '/'))
                                    && gap.code().equals(CapabilityGapCodes.Code.MOD_SHIM_MEMBER_ABSENT.code())
                                    && gap.attribution().equals(HostBridge.ATTRIBUTION_OURS)),
                    "回落必须进 `abandoned-host` 那一节（码 + 归因都点得出）：它意味着这一格上多了一个候选定义者，"
                            + "静默就等于把 CCE 的成因藏起来；实际记录 " + recorded);
        }
    }

    /** 反例：宿主答得上时，模组自带的那份**不许**上场，也**不许**记缺口（证明它不是「凡身份族都回落」）。 */
    @Test
    void identityClassTheHostProvidesIsNeverTakenFromTheMod(@TempDir Path directory) throws Exception {
        Path hostJar = jar(directory.resolve("host.jar"),
                Map.of(UNSHIMMED.replace('.', '/'), generatedClass(UNSHIMMED.replace('.', '/'), "from-host")));
        Path modJar = ModJarBuilder.neoForge("probemod.jar", ModJarBuilder.NEOFORGE_METADATA)
                .modClass(UNSHIMMED, "probe", true)
                .write(directory);

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open("probemod", modJar, host)) {
            int before = HostBridge.gaps().size();
            Class<?> ours = host.loadClass(UNSHIMMED);
            Class<?> modSide = mod.load(UNSHIMMED);

            assertSame(ours, modSide, "宿主有这个类时，模组自带的那份不许上场——那就是第二个定义者");
            assertEquals(before, HostBridge.gaps().size(),
                    "宿主答得上时不许记缺口：记了就是把「正常」写成「我们缺了东西」");
        }
    }

    // ------------------------------------------------------------------ 夹具

    private static byte[] generatedClass(String internalName, String marker) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor tag = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "origin", "()Ljava/lang/String;",
                null, null);
        tag.visitCode();
        tag.visitLdcInsn(marker);
        tag.visitInsn(Opcodes.ARETURN);
        tag.visitMaxs(0, 0);
        tag.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path jar(Path jar, Map<String, byte[]> classes) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    /** 一个合法的空宿主 jar：只有清单，没有类条目（本条用例只验「谁 define」，不验宿主字节从哪来）。 */
    private static Path emptyHostJar(Path jar) throws IOException {
        return jar(jar, Map.of());
    }
}
