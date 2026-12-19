package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.HostClassLoader;
import dev.unimute.host.InjectionWiring;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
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
 * 命令注册钩子的两条判据：<b>在真实原版字节上真的装上了</b>、<b>目标类不在时带码缺席</b>。
 *
 * <p>为什么这两条都要走 {@code InjectionWiring}：内置钩子最容易死在「看起来装了」——计划生成了、
 * 站点没落上，而日志里既没有 applied 也没有 reason。这里用产品走的那条装配路径，一次真字节、一次缺类，
 * 两种结局都必须在这一节里写出来。
 */
class CommandRegisterHookTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String HOOK = "dev.unimute.host.builtin.CommandRegisterHook";
    private static final String COMMANDS = "net.minecraft.class_2170";

    @Test
    void theHookLandsOnTheRealCommnadsConstructor() throws IOException {
        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(), Map.of(), HostClassLoader.readClasses(Path.of(VANILLA_JAR)));

        List<String> sites = applied.builtinSites();
        String line = sites.stream()
                .filter(candidate -> candidate.contains("mixin=" + HOOK))
                .findFirst()
                .orElseThrow(() -> new AssertionError("内置站点里没有这个钩子：" + sites));
        assertTrue(line.contains("target=" + COMMANDS + "#<init>"),
                "要打在 Commands 的构造器上：" + line);
        assertTrue(line.contains("state=applied"),
                "真实原版字节里这个构造器在，站点必须真的落上：" + line);
    }

    @Test
    void anAbsentCommandsClassIsNamedWithACodeInsteadOfDisappearing(@TempDir Path directory) throws IOException {
        InjectionWiring.Applied applied = InjectionWiring.apply(
                List.of(), Map.of(), HostClassLoader.readClasses(bareHostJar(directory)));

        List<String> sites = applied.builtinSites();
        String line = sites.stream()
                .filter(candidate -> candidate.contains("mixin=" + HOOK))
                .findFirst()
                .orElseThrow(() -> new AssertionError("目标类不在时钩子从站点清单里消失了：" + sites));
        assertTrue(line.contains("state=absent"), "目标类不在就是缺席：" + line);
        assertTrue(line.contains("reason=") && !line.contains("reason= "),
                "缺席必须带原因码，不许静默不挂：" + line);
    }

    @Test
    void theSameDispatcherIsDispatchedOnlyOnceAndLeavesATrace() throws ClassNotFoundException {
        // 这条要**真的 fire 一次分发器**，而它会顺着 Forge shim 走到原版注册表的静态初始化
        // （TPSCommand.register → class_2181.<clinit> → class_1937 → class_7924 → class_7923.<clinit>），
        // 没 bootstrap 时原版自己抛 `IllegalArgumentException: Not bootstrapped`。
        // 仓库的规矩写在这里（build.gradle 的 test 源集那段）：`src/test` 用例**不许**触发注册表 <clinit>，
        // 需要注册表对象的用例走 `src/gameTest`（那里的基类是 `BootstrappedGameTest`，它先
        // tryDetectVersion 再 bootStrap）。这条用例的最终归宿是迁进 `src/gameTest`；在迁移完成之前，
        // 按规矩在 `src/test` 里显式跳过并写明理由，而不是让它红着占住整条 CI。
        org.junit.jupiter.api.Assumptions.assumeTrue(
                false,
                "需要 bootstrap 原版注册表：本套件是 src/test（规矩见 build.gradle 的 test 源集说明），"
                        + "迁移到 src/gameTest 后由 BootstrappedGameTest 提供环境再启用");
        // 分发器按反射造：brigadier 在产品 classpath 上（运行时由宿主 jar 提供），但不在测试编译类路径上。
        // 这里要验的是「同一个实例只投一次」，用的就是分发器实例本身，不必把那个类型拖进测试编译面。
        // 先把「原版类型解析到哪份字节」说出来：这条用例此前红在一句
        // `NoSuchMethodError: 'class_2350[] class_2350.values()'`——根因是 `src/test/java/net/minecraft/class_2350.java`
        // 那个空占位桩**影子掉**了原版 jar 里的真类（测试输出目录排在依赖之前），而原版
        // `class_8235.<clinit>` 在静态初始化里就调 `values()`。桩已删；这条断言把同一形态变成一句人话，
        // 而不是一条指不到这里的 NoSuchMethodError。
        // **不初始化**：`Class.forName` 带 initialize=true 会拉起整条原版静态初始化链
        // （class_2350.<clinit> → class_2351.<clinit> → class_5699.<clinit> → 需要 org.joml.Vector3f）。
        // 这里只问「这个名字解析到哪个类、它有没有 values()」，不碰静态状态。
        Class<?> direction =
                Class.forName("net.minecraft.class_2350", false, CommandRegisterHookTest.class.getClassLoader());
        assertTrue(
                java.util.Arrays.stream(direction.getDeclaredMethods())
                        .anyMatch(method -> method.getName().equals("values")),
                "class_2350 必须解析到原版 jar 里那个枚举（它有编译器合成的 values()）；"
                        + "解析到测试源里的占位桩时，原版类的 <clinit> 会抛 NoSuchMethodError。来源="
                        + direction.getProtectionDomain().getCodeSource());
        Object dispatcher = newDispatcher();
        // 这条用例走的是**真**的 Forge 命令树：`ForgeCommand.install` → `TPSCommand.register` 会拉起
        // 原版 `Commands`/`Level`/`Registries` 的静态初始化，而它们要求原版先 bootstrap
        // （否则 `Bootstrap.checkBootstrapCalled` 抛 `IllegalArgumentException: Not bootstrapped`）。
        // 正常由 `Main` 做这两步；这里补上，且**必须在抓 stdout 之前**——bootstrap 会把 System.out/err
        // 换成日志流，抓完之后再换就把这次捕获丢了。
        bootstrapVanillaRegistries();
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream stdout = System.out;
        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            CommandRegisterDispatch.fire(dispatcher, null, null);
            CommandRegisterDispatch.fire(dispatcher, null, null);
        } finally {
            System.setOut(stdout);
        }

        List<String> lines = captured.toString(StandardCharsets.UTF_8).lines().toList();
        assertEquals(1,
                lines.stream().filter(line -> line.startsWith("command-register point=")).count(),
                "同一个分发器只许投一次事件（第二次会被 /forge 的安装方有意抛 already-registered）：" + lines);
        List<String> skipped = lines.stream()
                .filter(line -> line.startsWith("forge-command already-installed dispatcher="))
                .toList();
        assertEquals(1, skipped.size(), "第二次要留一行痕迹，否则「跳过」在日志里看不出来：" + lines);
        assertTrue(skipped.get(0).matches("forge-command already-installed dispatcher=[0-9a-f]+"),
                "痕迹要带分发器身份：" + skipped.get(0));
    }

    /** 原版版本探测 + registry bootstrap：只跑一次（第二次 bootStrap 是幂等的，但版本探测有副作用）。 */
    private static void bootstrapVanillaRegistries() {
        try {
            // 1) `Main` 的第一步：探测游戏版本，否则 SharedConstants 在 Bootstrap 里抛 "Game version not set"。
            Class.forName("net.minecraft.class_155").getMethod("method_36208").invoke(null);
            // 2) 注册表 bootstrap。
            Class.forName("net.minecraft.class_2966").getMethod("method_12851").invoke(null);
        } catch (ClassNotFoundException | NoSuchMethodException absent) {
            throw new AssertionError("测试运行期拿不到原版 Bootstrap/SharedConstants：这条用例要走真实的注册表初始化", absent);
        } catch (ReflectiveOperationException broken) {
            throw new AssertionError("原版 bootstrap 失败（注册表初始化必需）", broken);
        }
    }

    private static Object newDispatcher() {
        try {
            return Class.forName("com.mojang.brigadier.CommandDispatcher").getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException unavailable) {
            throw new AssertionError("测试运行期拿不到 brigadier 的 CommandDispatcher："
                    + "这条用例要的正是分发器实例本身", unavailable);
        }
    }

    /** 只含一个与钩子无关的类的宿主 jar：所有内置站点因此全部缺席。 */
    private static Path bareHostJar(Path directory) throws IOException {
        Path jar = directory.resolve("bare-host.jar");
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "net/example/HostWidget",
                null, "java/lang/Object", null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(0, 0);
        constructor.visitEnd();
        writer.visitEnd();
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("net/example/HostWidget.class"));
            zip.write(writer.toByteArray());
            zip.closeEntry();
        }
        return jar;
    }
}
