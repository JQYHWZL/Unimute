package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「同一个接口两个定义者」：垫片族里那几个**会被模组侧强转**的类型，只允许有一个 {@code Class}。
 *
 * <p>守的是 172 真机（head {@code 57c46bb2}）的失败：{@code fabric-api} 单件与三件组合全部 REFUSED，
 * {@code Caused by: ClassCastException: dev.unimute.host.FabricModIndex$Container cannot be cast to
 * net.fabricmc.loader.api.ModContainer}。根因不是实现写错（{@code Container} 确实 implements 那个接口），
 * 而是**同名接口被两只加载器各 define 了一份**：{@code net/fabricmc/**} 走宿主 child-first，
 * 而我们自己的实现类（{@code FabricModIndex}）由应用加载器定义。
 *
 * <p><b>为什么既有的 {@code FabricLoaderShimTest} 一直绿</b>：它在测试 classpath 上直接调
 * {@code Version.parse}/{@code isModLoaded}（应用加载器内自洽），产品路径上那次「模组侧用宿主那份接口去强转
 * 应用侧对象」一次都没走过。所以本文件的两条真实路径用例都**经模组装载器**：探针类由
 * {@link ModClassLoader#define} 定义，它的符号引用按 {@code mod → host}` 解析，与真实模组同一条链。
 */
class ShimDefinedByOneLoaderTest {

    /** 会被模组侧强转的那几个类型：名字一样、Class 必须是同一个。 */
    private static final List<String> BOUNDARY_TYPES = List.of(
            "net.fabricmc.loader.api.ModContainer",
            "net.fabricmc.loader.api.ObjectShare",
            "net.fabricmc.loader.api.metadata.ModMetadata",
            "net.fabricmc.loader.api.metadata.ModOrigin",
            "net.fabricmc.loader.api.SemanticVersion",
            "net.fabricmc.loader.api.Version",
            "net.fabricmc.api.EnvType",
            "net.fabricmc.api.ModInitializer");

    /** 探针类：由模组装载器定义，符号引用按 `mod → host → app` 解析，与真实模组同一条链。 */
    private static final String PROBE = "probe.ContainerProbe";

    private static final String PROBE_MOD_ID = "probemod";

    @Test
    void oneNameHasOneDefinerInBothLoaders(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = probeModJar(directory);
        ClassLoader app = HostClassLoader.class.getClassLoader();

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open(PROBE_MOD_ID, modJar, host)) {
            for (String type : BOUNDARY_TYPES) {
                Class<?> modSide = Class.forName(type, false, mod);
                Class<?> ourSide = Class.forName(type, false, app);
                assertSame(ourSide, modSide,
                        type + " 只能有一个定义者：两条链各答一份时，模组侧对它的强转必然抛"
                                + "名字一模一样的 ClassCastException");
                assertSame(app, modSide.getClassLoader(),
                        type + " 必须由应用加载器定义（与我们自己的实现类同一只加载器），实际是 "
                                + modSide.getClassLoader());
            }
        }
    }

    /**
     * 172 的那个 CCE，按产品路径复现：模组侧拿到容器对象后按**它自己那份** {@code ModContainer} 强转。
     *
     * <p>探针里那条 {@code CHECKCAST} 不是我们臆造的形态：真实模组写
     * {@code FabricLoader.getInstance().getModContainer("x").get()} 时，{@code Optional#get} 的擦除返回是
     * {@code Object}，javac 正是在这里补一条 {@code CHECKCAST ModContainer}——CCE 就出在这条指令上。
     */
    @Test
    void containerHandedToAModSurvivesTheModSideCast(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = probeModJar(directory);
        installOneMod(modJar);
        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open(PROBE_MOD_ID, modJar, host)) {
            host.exposeModClasses(Map.of(PROBE_MOD_ID, mod));
            Class<?> probe = mod.define(PROBE, containerProbeBytes());
            Object id = probe.getMethod("containerId").invoke(null);
            assertEquals(PROBE_MOD_ID, id, "模组侧强转通过后要能真的读到容器里的 id");
        } finally {
            FabricModIndex.reset();
        }
    }

    /**
     * 同一条裂缝的第二个入口：{@code Version.parse} 返回的是应用侧对象，模组侧却按宿主那份 {@code Version} 用它。
     *
     * <p>这条以前不红，是因为既有用例在测试 classpath 上直接调 {@code Version.parse}（两边都是应用加载器）。
     * 这里经模组装载器调，才是产品路径。
     */
    @Test
    void versionParsedOnTheProductPathIsAcceptedByTheModSide(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = probeModJar(directory);
        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open(PROBE_MOD_ID, modJar, host)) {
            Class<?> probe = mod.define(PROBE, versionProbeBytes());
            Object parsed = probe.getMethod("parseVersion").invoke(null);
            Class<?> modSideVersion = Class.forName("net.fabricmc.loader.api.Version", false, mod);
            assertTrue(modSideVersion.isInstance(parsed),
                    "Version.parse 返回的对象必须能被模组侧那份 Version 接受，否则模组第一次用它就抛 CCE；实际类型 "
                            + parsed.getClass().getName());
        }
    }

    /**
     * 枚举跨加载器的 {@code ==} 必须仍成立。
     *
     * <p>为什么单独钉这一条：{@code net.fabricmc.loader} 那一族有 7 处引用 {@code net.fabricmc.api.EnvType}，
     * 所以这两族必须同时交给应用加载器。只搬一族时，模组写 {@code FabricLoader.getInstance().getEnvironmentType()
     * == EnvType.CLIENT} 会拿到「类型对、常量对象不同」的结果——**静默变假**，比 CCE 难查得多
     * （没有异常，只是分支走错）。这条用例的失败形态就是它。
     */
    @Test
    void envTypeEnumConstantsAreTheSameObjectsAcrossLoaders(@TempDir Path directory) throws Exception {
        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = probeModJar(directory);
        ClassLoader app = HostClassLoader.class.getClassLoader();

        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open(PROBE_MOD_ID, modJar, host)) {
            Class<?> modSide = Class.forName("net.fabricmc.api.EnvType", false, mod);
            Class<?> ourSide = Class.forName("net.fabricmc.api.EnvType", false, app);
            assertSame(ourSide, modSide, "EnvType 只能有一个定义者");
            assertTrue(modSide.isEnum(), "EnvType 必须是枚举（上游就是枚举，模组按它 switch/比对）");
            Object[] ours = ourSide.getEnumConstants();
            Object[] theirSide = modSide.getEnumConstants();
            assertEquals(ours.length, theirSide.length, "枚举常量个数必须一致");
            assertTrue(ours.length > 0, "枚举里没有常量，这条判据形同未检查");
            for (int index = 0; index < ours.length; index++) {
                assertSame(ours[index], theirSide[index],
                        "EnvType 的每个常量都必须是同一个对象：两侧不同的话，模组的 `== EnvType.CLIENT` 静默变假");
            }
        }
    }

    /** 共享表同理：模组拿到的是应用侧对象，模组侧那份 {@code ObjectShare} 必须认它。 */
    @Test
    void objectShareCrossesTheBoundary(@TempDir Path directory) throws Exception {        Path hostJar = emptyHostJar(directory.resolve("host.jar"));
        Path modJar = probeModJar(directory);
        try (HostClassLoader host = HostClassLoader.open(hostJar, Map.of());
                ModClassLoader mod = ModClassLoader.open(PROBE_MOD_ID, modJar, host)) {
            Object share = net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            Class<?> modSideShare = Class.forName("net.fabricmc.loader.api.ObjectShare", false, mod);
            assertTrue(modSideShare.isInstance(share),
                    "模组侧那份 ObjectShare 必须认我们交出去的共享表，实际类型 " + share.getClass().getName());
        }
    }

    /**
     * 把「不许再出现第二定义者」变成机械判据：这几族引用到的每一个类型，应用加载器都要解析得动，
     * 且**不许引用宿主侧专属包**（{@code dev.unimute.host.builtin}、{@code dev.unimute.host.shims}）——
     * 那两栏由宿主加载器定义，被应用侧引用就会长出第二份静态状态。
     */
    @Test
    void delegatedFamiliesReferenceOnlyApplicationVisibleTypes() throws Exception {
        ClassLoader app = HostClassLoader.class.getClassLoader();
        Set<String> seen = new LinkedHashSet<>();
        List<String> queue = new ArrayList<>(BOUNDARY_TYPES);
        queue.add("net.fabricmc.loader.api.FabricLoader");
        queue.add("net.fabricmc.api.ModInitializer");
        queue.add("net.fabricmc.api.EnvType");
        queue.add("net.fabricmc.loader.launch.common.FabricLauncher");

        List<String> missing = new ArrayList<>();
        List<String> forbidden = new ArrayList<>();
        while (!queue.isEmpty()) {
            String type = queue.remove(queue.size() - 1);
            if (!seen.add(type)) {
                continue;
            }
            byte[] bytes = readClass(app, type);
            for (String reference : referencedTypes(bytes)) {
                if (isForbidden(reference)) {
                    forbidden.add(type + " → " + reference);
                    continue;
                }
                if (isDelegatedFamily(reference) && !seen.contains(reference)) {
                    queue.add(reference);
                }
                if (isDelegatedFamily(reference)) {
                    try {
                        Class.forName(reference.replace('/', '.'), false, app);
                    } catch (ClassNotFoundException unreadable) {
                        missing.add(type + " → " + reference);
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(),
                "这几族内部引用的类，应用加载器必须都答得动（否则模组第一次用到就 NoClassDefFoundError）：" + missing);
        assertTrue(forbidden.isEmpty(),
                "这几族不许引用 MC 类型（应用加载器看不见 net/minecraft/**），也不许引用宿主侧专属包"
                        + "（dev.unimute.host.builtin/shims 由宿主 define，引用它们会长出第二份静态状态）：" + forbidden);
        assertFalse(seen.isEmpty(), "探针没走到任何类，这条判据形同未检查");
    }

    /** 表语义不许退化：垫片前缀仍在独占表里（{@code HostShimSourceTest} 那两条判据的前提）。 */
    @Test
    void shimFamiliesStayInTheExclusiveTable() {
        assertTrue(HostClassLoader.EXCLUSIVE_PREFIXES.contains("net/fabricmc/"),
                "net/fabricmc/ 必须仍在独占表里，否则同一 package 会出现两种来源");
        assertTrue(HostClassLoader.EXCLUSIVE_PREFIXES.contains("net/minecraftforge/"),
                "net/minecraftforge/ 必须仍在独占表里");
        for (String prefix : HostClassLoader.APP_DEFINED_SHIM_PREFIXES) {
            assertTrue(HostClassLoader.EXCLUSIVE_PREFIXES.stream().anyMatch(prefix::startsWith),
                    "应用定义族只是「谁 define」变了，仍必须被独占表覆盖（否则它会被父层或模组抢走）: " + prefix);
        }
    }

    // ------------------------------------------------------------------ 夹具

    private static boolean isDelegatedFamily(String internal) {
        return HostClassLoader.APP_DEFINED_SHIM_PREFIXES.stream().anyMatch(internal::startsWith);
    }

    /** 应用加载器答不动的两种引用：MC 命名空间，以及由宿主加载器 define 的那两个包。 */
    private static boolean isForbidden(String internal) {
        return internal.startsWith("net/minecraft/") || internal.startsWith("com/mojang/")
                || internal.startsWith("dev/unimute/host/builtin/")
                || internal.startsWith("dev/unimute/host/shims/");
    }

    private static byte[] readClass(ClassLoader loader, String binaryName) throws IOException {
        String resource = binaryName.replace('.', '/') + ".class";
        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new AssertionError("取不到 " + resource + "：判据会退化成「什么都没查」");
            }
            return stream.readAllBytes();
        }
    }

    /** 一个类引用到的全部类型（内部名）：常量池里的描述符、签名、指令操作数都过一遍。 */
    private static Set<String> referencedTypes(byte[] classBytes) {
        Set<String> types = new LinkedHashSet<>();
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                add(types, superName);
                if (interfaces != null) {
                    for (String implemented : interfaces) {
                        add(types, implemented);
                    }
                }
                addAll(types, signature);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                addAll(types, descriptor);
                addAll(types, signature);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                addAll(types, descriptor);
                addAll(types, signature);
                if (exceptions != null) {
                    for (String thrown : exceptions) {
                        add(types, thrown);
                    }
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        add(types, type);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        add(types, owner);
                        addAll(types, descriptor);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                            boolean isInterface) {
                        add(types, owner);
                        addAll(types, descriptor);
                    }
                };
            }
        }, 0);
        return types;
    }

    private static void addAll(Set<String> types, String signature) {
        if (signature == null) {
            return;
        }
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile("L([A-Za-z0-9_$/]+);").matcher(signature);
        while (matcher.find()) {
            add(types, matcher.group(1));
        }
    }

    private static void add(Set<String> types, String internal) {
        if (internal == null || internal.startsWith("java/") || internal.startsWith("javax/")
                || internal.startsWith("jdk/") || internal.startsWith("sun/") || internal.startsWith("com/sun/")) {
            return;
        }
        types.add(internal);
    }

    /** 装一个模组表条目：{@code Container} 就是从这里被交出去的。 */
    private static void installOneMod(Path modJar) {
        FabricModIndex.install(
                List.of(new UmIr.Mod(
                        UmIr.VERSION,
                        "FABRIC",
                        UmIr.Side.BOTH,
                        new UmIr.Artifact(modJar.getFileName().toString(), "0".repeat(63) + "1", 512L),
                        new UmIr.Identity(PROBE_MOD_ID, "1.0.0", PROBE_MOD_ID),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of())),
                Map.of(modJar.getFileName().toString(), modJar),
                null);
    }

    /**
     * 探针：{@code (ModContainer) FabricLoader.getInstance().getModContainer("probemod").orElseThrow()}
     * 然后读 {@code getMetadata().getId()}。强转与此处同形（见 {@link #containerHandedToAModSurvivesTheModSideCast}）。
     */
    private static byte[] containerProbeBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE.replace('.', '/'), null,
                "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "containerId",
                "()Ljava/lang/Object;", null, null);
        body.visitCode();
        body.visitMethodInsn(Opcodes.INVOKESTATIC, "net/fabricmc/loader/api/FabricLoader", "getInstance",
                "()Lnet/fabricmc/loader/api/FabricLoader;", true);
        body.visitLdcInsn(PROBE_MOD_ID);
        body.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/fabricmc/loader/api/FabricLoader", "getModContainer",
                "(Ljava/lang/String;)Ljava/util/Optional;", true);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Optional", "orElseThrow",
                "()Ljava/lang/Object;", false);
        body.visitTypeInsn(Opcodes.CHECKCAST, "net/fabricmc/loader/api/ModContainer");
        body.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/fabricmc/loader/api/ModContainer", "getMetadata",
                "()Lnet/fabricmc/loader/api/metadata/ModMetadata;", true);
        body.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/fabricmc/loader/api/metadata/ModMetadata", "getId",
                "()Ljava/lang/String;", true);
        body.visitInsn(Opcodes.ARETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 探针：{@code Version.parse("1.20.1")}，返回 {@code Object}，让那条返回值的类型落到调用方（模组侧）。 */
    private static byte[] versionProbeBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE.replace('.', '/'), null,
                "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "parseVersion",
                "()Ljava/lang/Object;", null, null);
        body.visitCode();
        body.visitLdcInsn("1.20.1");
        body.visitMethodInsn(Opcodes.INVOKESTATIC, "net/fabricmc/loader/api/Version", "parse",
                "(Ljava/lang/String;)Lnet/fabricmc/loader/api/Version;", true);
        body.visitInsn(Opcodes.ARETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path probeModJar(Path directory) throws IOException {
        Path jar = directory.resolve("probemod.jar");
        Files.createDirectories(jar.getParent());
        try (OutputStream out = Files.newOutputStream(jar);
                ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"schemaVersion\":1,\"id\":\"" + PROBE_MOD_ID + "\",\"version\":\"1.0.0\"}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }

    /** 一个合法的空宿主 jar：只有清单，没有类条目（本条用例不验宿主字节从哪来）。 */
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
}
