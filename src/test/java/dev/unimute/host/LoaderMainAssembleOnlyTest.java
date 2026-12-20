package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code LoaderMain --assemble-only}：**只装配、不启动**，让注入面在不起游戏的情况下被量到。
 *
 * <p>为什么需要这一档：注入面的读数此前只有「真起一次游戏」一个出口，于是 45 件真实制品的注入面
 * 只能记 {@code not_reached}——面没量到，不等于能力没有，但对外只引用得到单元级证据。这个入口把
 * 产品装配路径（{@code HostLauncher#assemble} 的前半段）原样跑到注入面为止并停住。
 *
 * <p>三条用例各钉一档退出码，且都**不用「没崩」当成功**：
 *
 * <ol>
 *   <li>正常装配：退出码 0，且 stdout 上真的有注入自证行与那行「停在哪一步」；</li>
 *   <li>注入面拒绝：退出码 1，且带码 + 见证（落点两侧与差在哪）；</li>
 *   <li>装配期崩溃：退出码 3，且带首帧（不是「模组被拒绝」）。</li>
 * </ol>
 *
 * <p>判据只读 stdout 的原文，不读内部对象：这一档的全部价值就是「读得出来」。
 */
class LoaderMainAssembleOnlyTest {

    /** 宿主 jar 里的类（**官方名**，也就是「原版 jar 的混淆名」那一侧）。 */
    private static final String HOST = "bench/Host";
    private static final String SINK = "bench/Sink";

    /**
     * 上面两个类的 **intermediary 名**：映射表必须真的改名，否则装配会以 {@code MOD_MAPPINGS_ABSENT}
     * 拒绝（「改名 0 次」等于这张表没有描述这份 jar）。模组写的是这一列，所以注入目标用这两个。
     */
    private static final String HOST_TARGET = "bench/HostV";
    private static final String SINK_TARGET = "bench/SinkV";

    private static final String SINK_CALL = "L" + SINK_TARGET + ";mix()V";

    /** ① 正常装配：`@Inject` 打在 `run()V` 的 HEAD 上，注入面必须真的量到一条 APPLIED。 */
    @Test
    void assembleOnlyReachesTheInjectionFaceAndExitsZero(@TempDir Path directory) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mod = mod(directory.resolve("mods"), "probemod", "com.example.mixin.ProbeMixin",
                new LinkedHashMap<>(Map.of(
                        "com/example/mixin/ProbeMixin.class",
                        injectMixin("com/example/mixin/ProbeMixin", "probe"))));

        Captured captured = assembleOnly(host, mappings(directory), directory.resolve("game"), mod);

        assertEquals(LoaderMain.EXIT_PLANNED, captured.out().contains("REFUSED") ? -1 : captured.exit(),
                "正常装配必须按 0 退出（不是 1/3）: " + captured.out() + "\n--- stderr ---\n" + captured.err());
        assertEquals("", captured.err(), "装配成功时 stderr 不许有东西: " + captured.err());
        // 注入自证行：与启动路径同一个打印函数（HostLauncher#reportInjection）打出来的那几行。
        assertTrue(captured.out().contains("injection-class-table "), "缺注入类表自证行: " + captured.out());
        assertTrue(captured.out().contains("injection applied=1 "),
                "注入面必须真的量到那一条 APPLIED（量不到就不是「注入面读数为 0」，而是这一档没跑注入）: "
                        + captured.out());
        // 「停在哪一步」必须写在成功行上：只说 0 的话，「装配完成」与「什么都没做就退出」在日志上同形。
        assertTrue(
                captured.out().contains("assemble-only reached=injection stopped-before=net/minecraft/client/main/Main"),
                "成功行要写明停在调游戏主类之前: " + captured.out());
        assertTrue(captured.out().contains("mods=1 "), "成功行要带本次装配的制品数: " + captured.out());
    }

    /**
     * ② 注入阶段被拒：两件制品对同一个落点各写一条 `@Redirect`、代码不同，`--strict` 下不替玩家挑边。
     *
     * <p>退出码必须是 1（带码拒绝），而不是 0（「没崩」不算成功），也不是 3（那是加载器崩了）。
     */
    @Test
    void assembleOnlyRefusesWithCodeAndWitnessWhenTheInjectionFaceRefuses(@TempDir Path directory)
            throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mods = directory.resolve("mods");
        Path first = mod(mods, "firstmod", "com.example.mixin.FirstMixin",
                new LinkedHashMap<>(Map.of(
                        "com/example/mixin/FirstMixin.class", redirectMixin("com.example.mixin.FirstMixin", "aGate", 7))));
        Path second = mod(mods, "secondmod", "com.example.mixin.SecondMixin",
                new LinkedHashMap<>(Map.of(
                        "com/example/mixin/SecondMixin.class",
                        redirectMixin("com.example.mixin.SecondMixin", "zGate", 8))));

        Captured captured = assembleOnly(
                host, mappings(directory), directory.resolve("game"), true, first, second);

        assertEquals(LoaderMain.EXIT_REFUSED, captured.exit(),
                "注入面拒绝必须按 1 退出（3 是加载器崩了、0 是把拒绝读成成功）: " + captured.out()
                        + "\n--- stderr ---\n" + captured.err());
        // 判决行**不是首行**：这一档先打装配自证行（类表、索引、台账…），判决落在它们之后。
        // 验脚本要按行匹配 `REFUSED`，不许取首行——取首行会把这一档的拒绝读成「没跑起来」。
        assertTrue(
                captured.out().lines().anyMatch(line -> line.equals("REFUSED")),
                "必须有一行判决 `REFUSED`: " + captured.out());
        assertTrue(captured.out().contains(dev.unimute.failure.LedgerCodes.INJECT_LANDING_CONFLICT),
                "拒绝行必须带那个码（引用常量，不认字面量拼接）: " + captured.out());
        // 见证：两侧的计划键与「差在哪」都要在理由里，否则「冲突」只是一句话。
        assertTrue(captured.out().contains("first=") && captured.out().contains("second="),
                "拒绝理由要点名冲突的两侧: " + captured.out());
        assertTrue(captured.out().contains("差在"),
                "拒绝理由要写出两侧差在哪一条指令: " + captured.out());
        assertFalse(captured.out().contains("assemble-only reached="),
                "被拒的那一次不许再打成功行: " + captured.out());
    }

    /**
     * ③ 装配期崩溃：宿主 jar 里的类字节不是合法 class（读它时 ASM 直接抛）。
     *
     * <p>判据是 **3 + 首帧**：退出码 1 是「带码拒绝」，把它读成拒绝会让「我们自己崩了」看起来像「模组被拒」。
     * 首帧（{@code [INTERNAL_DEFECT]} 与异常的来源方法）必须在 stderr 上，否则排障只能从退出码猜。
     */
    @Test
    void assembleOnlyExitsThreeWithAFirstFrameWhenAssemblyCrashes(@TempDir Path directory) throws IOException {
        Path host = jar(directory.resolve("host/host.jar"), Map.of(
                HOST + ".class", new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 65},
                SINK + ".class", sinkClass()));
        Path mod = mod(directory.resolve("mods"), "probemod", "com.example.mixin.ProbeMixin",
                new LinkedHashMap<>(Map.of(
                        "com/example/mixin/ProbeMixin.class",
                        injectMixin("com/example/mixin/ProbeMixin", "probe"))));

        Captured captured = assembleOnly(host, mappings(directory), directory.resolve("game"), mod);

        assertEquals(LoaderMain.EXIT_ERROR, captured.exit(),
                "装配期崩溃必须按 3 退出（1 是带码拒绝，两者混了会被读成「模组被拒」）: " + captured.out()
                        + "\n--- stderr ---\n" + captured.err());
        assertTrue(captured.err().contains(dev.unimute.failure.CrashDiagnostic.CODE),
                "崩溃行要带 INTERNAL_DEFECT 那个码，而且要说是哪件制品: " + captured.err());
        assertTrue(captured.err().contains("<-"),
                "首帧必须打出来（栈帧用 ` <- ` 连成一行）: " + captured.err());
        assertFalse(captured.out().contains("REFUSED"), "崩溃不是拒绝，stdout 上不许出现判决行: " + captured.out());
    }

    /** 参数面：`--assemble-only` 与 `--run` 互斥、缺 `--game-dir` 是参数错（2），都不许猜。 */
    @Test
    void assembleOnlyRefusesTheCommandLinesThatAskForTwoThings(@TempDir Path directory) throws IOException {
        Path host = hostJar(directory.resolve("host"));

        Captured both = capture("--assemble-only", "--run", "--game-dir", directory.resolve("game").toString(),
                host.toString());
        assertEquals(LoaderMain.EXIT_USAGE, both.exit(), both.err());
        assertTrue(both.err().contains(LoaderMain.ASSEMBLE_ONLY_FLAG), both.err());

        Captured noGameDir = capture("--assemble-only", host.toString());
        assertEquals(LoaderMain.EXIT_USAGE, noGameDir.exit(), noGameDir.err());
        assertTrue(noGameDir.err().contains(LoaderMain.GAME_DIR_FLAG), noGameDir.err());
        assertEquals("", noGameDir.out(), "参数错误不产生判决输出");
    }

    // ---------------------------------------------------------------- fixtures

    private static Captured assembleOnly(Path host, Path mappings, Path gameDir, Path... mods) throws IOException {
        return assembleOnly(host, mappings, gameDir, false, mods);
    }

    private static Captured assembleOnly(
            Path host, Path mappings, Path gameDir, boolean strict, Path... mods) throws IOException {
        java.util.List<String> args = new java.util.ArrayList<>();
        args.add(LoaderMain.ASSEMBLE_ONLY_FLAG);
        args.add(LoaderMain.GAME_DIR_FLAG);
        args.add(gameDir.toString());
        args.add(LoaderMain.MAPPINGS_FLAG);
        args.add(mappings.toString());
        if (strict) {
            args.add(LoaderMain.STRICT_FLAG);
        }
        args.add(host.toString());
        for (Path mod : mods) {
            args.add(mod.toString());
        }
        return capture(args.toArray(new String[0]));
    }

    private static Captured capture(String... args) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            // 走 execute 而不是 run：退出码是进程级判决（0/1/2/3），崩溃在这里被折成 3 并带首帧。
            int exit = LoaderMain.execute(args, outStream, errStream);
            return new Captured(exit, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    private record Captured(int exit, String out, String err) {}

    /**
     * 宿主 jar：一个带 `run()V` 的类（`run` 里调一次 `bench/Sink.mix()V`）+ 被调方。
     *
     * <p>它长得不像 Minecraft 客户端是有意的：这一档**不建宿主加载器、不解析游戏主类**，
     * 拿真实客户端 jar 来跑只会让夹具更大而判据不变。
     */
    private static Path hostJar(Path directory) throws IOException {
        return jar(directory.resolve("host.jar"), Map.of(
                HOST + ".class", hostClass(),
                SINK + ".class", sinkClass()));
    }

    /**
     * 一份**真的会改名**的 Tiny v2：只改类名、不改成员名（{@code @Inject(method="run()V")} 写的是成员名）。
     *
     * <p>恒等映射（{@code bench/Host → bench/Host}）会被装配按 {@code MOD_MAPPINGS_ABSENT} 拒绝——
     * 「改名 0 次」等于这张表没有描述这份 jar，那道闸门是对的，所以夹具必须写成一列真的不一样的名字。
     */
    private static Path mappings(Path directory) throws IOException {
        return Files.writeString(
                directory.resolve("mappings.tiny"),
                String.join("\n",
                        "tiny\t2\t0\tofficial\tintermediary",
                        "c\t" + HOST + "\t" + HOST_TARGET,
                        "c\t" + SINK + "\t" + SINK_TARGET,
                        ""),
                StandardCharsets.UTF_8);
    }

    /** 一件 Fabric 制品：元数据 + mixin 配置 + 给定的 mixin 类。 */
    private static Path mod(Path directory, String modId, String mixinClass, Map<String, byte[]> extra)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + modId + "\",\"version\":\"1.0.0\","
                        + "\"mixins\":[\"" + modId + ".mixins.json\"]}")
                        .getBytes(StandardCharsets.UTF_8));
        int dot = mixinClass.lastIndexOf('.');
        entries.put(
                modId + ".mixins.json",
                ("{\"package\":\"" + mixinClass.substring(0, dot) + "\",\"mixins\":[\""
                        + mixinClass.substring(dot + 1) + "\"]}")
                        .getBytes(StandardCharsets.UTF_8));
        entries.putAll(extra);
        return jar(directory.resolve(modId + "-1.0.0.jar"), entries);
    }

    private static Path jar(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    /** `bench/Host`：一个实例方法 `run()V`，方法体里调一次 `bench/Sink.mix()V`（`@Redirect` 的落点）。 */
    private static byte[] hostClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor run = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        run.visitCode();
        run.visitMethodInsn(Opcodes.INVOKESTATIC, SINK, "mix", "()V", false);
        run.visitInsn(Opcodes.RETURN);
        run.visitMaxs(0, 0);
        run.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] sinkClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, SINK, null, "java/lang/Object", null);
        MethodVisitor mix = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "mix", "()V", null, null);
        mix.visitCode();
        mix.visitInsn(Opcodes.RETURN);
        mix.visitMaxs(0, 0);
        mix.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** `@Mixin(bench.Host)` + 一条 `@Inject(method="run()V", at=@At("HEAD"))` 的处理器。 */
    private static byte[] injectMixin(String className, String handlerName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        String internalName = className.replace('.', '/');
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(HOST_TARGET));
        targets.visitEnd();
        mixin.visitEnd();
        MethodVisitor handler = writer.visitMethod(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, handlerName, "()V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        AnnotationVisitor inject = handler.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        AnnotationVisitor selectors = inject.visitArray("method");
        selectors.visit(null, "run()V");
        selectors.visitEnd();
        AnnotationVisitor at = inject.visitAnnotation("at", "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "HEAD");
        at.visitEnd();
        inject.visitEnd();
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** `@Mixin(bench.Host)` + 一条 `@Redirect`，处理器方法体里只放一个常量：两侧差这一个操作数。 */
    private static byte[] redirectMixin(String className, String handlerName, int constant) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        String internalName = className.replace('.', '/');
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor targets = mixin.visitArray("value");
        targets.visit(null, Type.getObjectType(HOST_TARGET));
        targets.visitEnd();
        mixin.visitEnd();
        MethodVisitor handler = writer.visitMethod(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, handlerName, "()V", null, null);
        handler.visitCode();
        handler.visitLdcInsn(constant);
        handler.visitInsn(Opcodes.POP);
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        AnnotationVisitor redirect =
                handler.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Redirect;", true);
        AnnotationVisitor selectors = redirect.visitArray("method");
        selectors.visit(null, "run()V");
        selectors.visitEnd();
        AnnotationVisitor at = redirect.visitAnnotation("at", "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "INVOKE");
        at.visit("target", SINK_CALL);
        at.visitEnd();
        redirect.visitEnd();
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
