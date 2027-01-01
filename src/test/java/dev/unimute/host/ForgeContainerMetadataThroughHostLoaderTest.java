package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 线模组经宿主加载器读到的那一份 {@code ModList} / {@code ModContainer}，必须答得出
 * 「打开加载器时按 UMIR 元数据声明过的」真实版本（不是留空，也不是编造）。
 *
 * <h2>这条用例要防的事故（r45p embeddium）</h2>
 *
 * <p>{@code embeddium-0.3.31+mc1.20.1} 的构造器入口点 {@code SodiumClientMod.<init>} 第一句是
 * {@code ModList.get().getModContainerById("embeddium").get().getModInfo().getVersion()}，实测抛
 * {@code IllegalStateException: 模组 embeddium 的元数据还没有声明（declareMetadata 未调用）}。
 * 根因不是 {@code HostRunner#openModLoaders} 没声明——它已经按 UMIR 的 name/version/dependencies 走
 * {@code HostShimAccess#declareContainerMetadata} 落到宿主加载器那一份 {@code ForgeModContainers} 上了；
 * 而是该类的定义者 {@code MixinPluginHost$ArtifactPluginLoader}（早期插件加载器）当时把
 * {@code net.minecraftforge.fml.*} 从父层（app 加载器）解析成了另一份同名垫片，两份 {@code ForgeModContainers}
 * 静态表分裂：声明落在宿主那一份，模组读到的是 app 那一份的空表。
 *
 * <p>所以这条用例用「真的宿主加载器」当父层装一遍 Forge 制品，再从宿主加载器取 {@code ModList} 问
 * {@code getModInfo().getVersion()}：声明必须落在模组真正读到的那张表上，版本串必须等于 {@code mods.toml} 里的值。
 */
class ForgeContainerMetadataThroughHostLoaderTest {

    private static final String MOD_ID = "a1meta";
    private static final String VERSION = "1.4.2";

    @Test
    void theHostLoadersModListAnswersTheVersionDeclaredFromModMetadata(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = forgeMod(directory);
        List<UmIr.Mod> mods = loadMods(modJar, repoRoot().resolve("libs/minecraft-1.20.1-intermediary.jar"));
        Map<String, Path> jars = Map.of(modJar.getFileName().toString(), modJar);

        try (HostClassLoader host = HostClassLoader.openWithParent(
                hostJar, Map.of(), Map.of(), getClass().getClassLoader())) {
            Map<String, ModClassLoader> loaders = HostRunner.openModLoaders(mods, jars, host);
            try {
                FabricModIndex.install(mods, jars, directory);
                Class<?> modListType = host.loadClass("net.minecraftforge.fml.ModList");
                assertEquals(host, modListType.getClassLoader(),
                        "模组在宿主加载器下解析到的 ModList 必须由宿主定义的那一份（它读宿主那一份 ForgeModContainers）");

                Object modList = modListType.getMethod("get").invoke(null);
                Object optional = modListType.getMethod("getModContainerById", String.class).invoke(modList, MOD_ID);
                Optional<?> found = assertInstanceOf(Optional.class, optional);
                assertTrue(found.isPresent(), "本次装载的 Forge 线模组必须能按 id 取到容器");

                Class<?> modContainerType = host.loadClass("net.minecraftforge.fml.ModContainer");
                Class<?> modInfoType = host.loadClass("net.minecraftforge.forgespi.language.IModInfo");
                Object container = found.get();
                Object info = invokeUnwrapped(modContainerType, container, "getModInfo");
                Object version = invokeUnwrapped(modInfoType, info, "getVersion");
                assertEquals(VERSION, version.toString(),
                        "getModInfo().getVersion() 必须答 UMIR 元数据里的真实版本（不是编造值，也不是未声明的异常）");

                Object modId = invokeUnwrapped(modInfoType, info, "getModId");
                assertEquals(MOD_ID, modId.toString(), "modId 与制品 mods.toml 一致");
            } finally {
                FabricModIndex.install(List.of(), Map.of(), null);
                for (ModClassLoader loader : loaders.values()) {
                    loader.close();
                }
            }
        }
    }

    /**
     * 在<b>宿主定义的那一份公开类型</b>上取方法再调：实现类可能是非公开的（{@code ModInfoView} 一类），
     * 直接对实现类反射 invoke 会吃 {@code IllegalAccessException}，读到的就不是垫片真正答的答案。
     * {@code InvocationTargetException} 的原因原样抛回：断言要看到垫片真正抛的那一句。
     */
    private static Object invokeUnwrapped(Class<?> publicType, Object target, String method) throws Exception {
        Method chosen = publicType.getMethod(method);
        try {
            return chosen.invoke(target);
        } catch (InvocationTargetException wrapped) {
            Throwable cause = wrapped.getCause() == null ? wrapped : wrapped.getCause();
            if (cause instanceof Exception exception) {
                throw exception;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw wrapped;
        }
    }

    private static List<UmIr.Mod> loadMods(Path jar, Path host) throws IOException {
        LoaderPipeline pipeline = new LoaderPipeline();
        try {
            LoaderPipeline.Verdict verdict =
                    pipeline.load(List.of(jar), JarInjectionTargetRegistry.fromHostJar(host));
            LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                    LoaderPipeline.Verdict.Planned.class, verdict, () -> "制品必须走到计划: " + verdict);
            return planned.mods();
        } finally {
            // 流水线会把本次装载的模组表装进全局 FabricModIndex；本用例后面自己按需要的装配再装一次，
            // 这里先还原，免得探针模组留在全局表里影响同 JVM 的其它用例。
            FabricModIndex.install(List.of(), Map.of(), null);
        }
    }

    /** 一件 Forge 制品：{@code mods.toml}（modId=a1meta, version=1.4.2）+ 一个 {@code @Mod("a1meta")} 入口类。 */
    private static Path forgeMod(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("META-INF/mods.toml", ("""
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"

                [[mods]]
                modId="a1meta"
                version="1.4.2"
                displayName="A1 metadata probe"

                [[dependencies.a1meta]]
                modId="forge"
                mandatory=true
                versionRange="[47,)"
                ordering="NONE"
                side="BOTH"
                """).getBytes(StandardCharsets.UTF_8));
        entries.put("com/probe/MetaProbe.class", plainClass("com/probe/MetaProbe"));
        Files.createDirectories(directory);
        Path jar = directory.resolve("a1meta-1.4.2.jar");
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    /** 入口类：标 {@code @Mod("a1meta")}，否则装载流水线按 {@code FORGE_ENTRYPOINT_ABSENT} 拒收（入口点就是 @Mod 类）。 */
    private static byte[] plainClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        org.objectweb.asm.AnnotationVisitor mod =
                writer.visitAnnotation("Lnet/minecraftforge/fml/common/Mod;", true);
        mod.visit("value", MOD_ID);
        mod.visitEnd();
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

    private static Path emptyHostJar(Path jar) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    private static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }
}
