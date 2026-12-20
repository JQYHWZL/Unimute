package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 对照用例：上游 preLaunch 在游戏主类之前跑（fabric-loader {@code Knot.java:156}，
 * {@code PreLaunchEntrypoint.java:20-28}），我们的 preLaunch 也必须在主类之前跑，且只跑一次。
 *
 * <p>两档对照，唯一变量是「有没有 preLaunch 入口」：
 * <ul>
 *   <li>正例：一件带 {@code preLaunch} + {@code main} 的制品——轮到主类时 preLaunch 探针已经跑过，
 *       而 {@code main} 那一条还没跑（上游同样如此：preLaunch 早于其它入口点）；</li>
 *   <li>反例：只带 {@code main} 的制品——一行 preLaunch 台账都不许出现，防止「空跑一行 ran=0」
 *       把「模组没写 preLaunch」印成「我们跑了但没跑成」。</li>
 * </ul>
 *
 * <p>「主类之前」用假主类读探针计数来判，不看日志的自述：日志可以两处相反，JVM 里的调用次数不会。
 */
class PreLaunchBeforeMainTest {

    private static final String MOD_ID = "prelaunchprobe";
    private static final String PRE_CLASS = "com.example.pre.PreProbe";
    private static final String MAIN_CLASS = "com.example.pre.MainProbe";
    private static final String PRE_ENTRY = "com/example/pre/PreProbe.class";
    private static final String MAIN_ENTRY = "com/example/pre/MainProbe.class";
    private static final String PRE_TOKEN = "U314-PRELAUNCH";
    private static final String MAIN_TOKEN = "U314-MAIN";

    private static final InjectionWiring.HookStatus HOOK_APPLIED = new InjectionWiring.HookStatus(true, "");

    @AfterEach
    void clearSession() {
        PendingEntrypoints.reset();
        Probe.reset();
    }

    @Test
    void preLaunchRunsBeforeTheGameMainAndOnlyOnce(@TempDir Path directory) throws Exception {
        List<String> ledger = new ArrayList<>();
        List<String> seenAtMain = new ArrayList<>();
        AtomicInteger preCallsAtMain = new AtomicInteger(-1);
        AtomicInteger mainCallsAtMain = new AtomicInteger(-1);
        java.util.concurrent.atomic.AtomicReference<String> tokenAtMain = new java.util.concurrent.atomic.AtomicReference<>();
        UmIr.Mod mod = probeMod(true);
        Map<String, ModClassLoader> modLoaders = openLoaders(mod, directory);

        HostLauncher.seamedRun(
                mod == null ? List.of() : List.of(mod),
                modLoaders,
                invoker(),
                HOOK_APPLIED,
                () -> {
                    throw new AssertionError("② 装上了就不许提前引导");
                },
                () -> {
                    // 轮到主类：此刻 preLaunch 必须已经执行过，main 入口点必须一个都还没执行。
                    seenAtMain.addAll(ledger);
                    preCallsAtMain.set(Probe.preCalls);
                    mainCallsAtMain.set(Probe.mainCalls);
                    tokenAtMain.set(Probe.lastToken);
                    // 游戏走到 Bootstrap.bootStrap() 的 RETURN：注入处理器执行的就是这一行。
                    PendingEntrypoints.triggerFromBootstrap();
                },
                ledger::add);

        assertEquals(1, preCallsAtMain.get(), "主类之前 preLaunch 必须已经跑过: " + ledger);
        assertEquals(0, mainCallsAtMain.get(), "主类之前 main 入口点一条都不许跑");
        assertEquals(PRE_TOKEN, tokenAtMain.get(), "主类那一刻最后跑过的必须是 preLaunch 那一支");
        assertEquals(1, Probe.mainCalls, "引导之后 main 入口点跑且只跑一次");
        assertEquals(1, Probe.preCalls, "preLaunch 只跑一次（引导那一次不许再执行它）");

        int phaseAt = seenAtMain.indexOf("phase=prelaunch");
        int preLaunchLineAt = indexOfPrefix(seenAtMain, "entrypoints prelaunch ran=");
        assertTrue(phaseAt >= 0, "主类之前必须有阶段标记 phase=prelaunch: " + seenAtMain);
        assertTrue(preLaunchLineAt >= 0, "主类之前必须有 preLaunch 台账行: " + seenAtMain);
        assertTrue(phaseAt < preLaunchLineAt, "阶段标记在台账行之前: " + seenAtMain);
        assertFalse(
                seenAtMain.stream().anyMatch(line -> line.startsWith("entrypoints ran=")),
                "引导点火才会打 ran 行，它在主类里发生: " + seenAtMain);
        assertTrue(
                ledger.stream().anyMatch(line -> line.startsWith("entrypoints prelaunch ran=1 remaining=1")),
                "台账要点明这一批跑了几条、还剩几条: " + ledger);
    }

    @Test
    void amodWithoutPreLaunchEntrypointLeavesNoPreLaunchLine(@TempDir Path directory) throws Exception {
        List<String> ledger = new ArrayList<>();
        UmIr.Mod mod = probeMod(false);
        Map<String, ModClassLoader> modLoaders = openLoaders(mod, directory);

        HostLauncher.seamedRun(
                List.of(mod),
                modLoaders,
                invoker(),
                HOOK_APPLIED,
                () -> {
                    throw new AssertionError("② 装上了就不许提前引导");
                },
                PendingEntrypoints::triggerFromBootstrap,
                ledger::add);

        assertFalse(
                ledger.stream().anyMatch(line -> line.startsWith("phase=prelaunch")),
                "没有 preLaunch 声明时不许打阶段标记: " + ledger);
        assertFalse(
                ledger.stream().anyMatch(line -> line.startsWith("entrypoints prelaunch")),
                "没有 preLaunch 声明时不许打 preLaunch 台账行: " + ledger);
        assertEquals(1, Probe.mainCalls, "main 入口点照旧执行");
        assertEquals(0, Probe.preCalls, "preLaunch 探针一次都不许被调");
    }

    // ---------------------------------------------------------------- fixtures

    private static int indexOfPrefix(List<String> lines, String prefix) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }

    private static EntrypointInvoker invoker() {
        return new EntrypointInvoker(NeoForgeEntrypointArguments.declared());
    }

    private static Map<String, ModClassLoader> openLoaders(UmIr.Mod mod, Path directory) throws IOException {
        Path jar = probeJar(directory);
        Map<String, Path> jarsByFileName = new LinkedHashMap<>();
        jarsByFileName.put(jar.getFileName().toString(), jar);
        return HostRunner.openModLoaders(List.of(mod), jarsByFileName, PreLaunchBeforeMainTest.class.getClassLoader());
    }

    private static UmIr.Mod probeMod(boolean withPreLaunch) {
        List<UmIr.Entrypoint> entrypoints = new ArrayList<>();
        if (withPreLaunch) {
            entrypoints.add(new UmIr.Entrypoint(
                    UmIr.Slot.PRE_LAUNCH,
                    PRE_CLASS,
                    "onPreLaunch",
                    "()V",
                    "net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint",
                    PRE_ENTRY,
                    new UmIr.Origin("FABRIC", "fabric.mod.json", "/entrypoints/preLaunch/0")));
        }
        entrypoints.add(new UmIr.Entrypoint(
                UmIr.Slot.INIT,
                MAIN_CLASS,
                "onInitialize",
                "()V",
                "net.fabricmc.api.ModInitializer",
                MAIN_ENTRY,
                new UmIr.Origin("FABRIC", "fabric.mod.json", "/entrypoints/main/0")));
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(MOD_ID + ".jar", "0".repeat(63) + "2", 512L),
                new UmIr.Identity(MOD_ID, "1.0.0", "PreLaunch Probe"),
                entrypoints,
                List.of(),
                List.of(),
                List.of());
    }

    private static Path probeJar(Path directory) throws IOException {
        Path jar = directory.resolve(MOD_ID + ".jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write(("{\"schemaVersion\":1,\"id\":\"" + MOD_ID + "\",\"version\":\"1.0.0\"}")
                    .getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(PRE_ENTRY));
            out.write(probeClass(PRE_CLASS, "onPreLaunch", PRE_TOKEN));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(MAIN_ENTRY));
            out.write(probeClass(MAIN_CLASS, "onInitialize", MAIN_TOKEN));
            out.closeEntry();
        }
        return jar;
    }

    /** 探针类：入口点方法调测试侧的 {@code Probe.bump(String)}，「执行过」因此是 JVM 里的真事实。 */
    private static byte[] probeClass(String className, String methodName, String token) {
        String internal = className.replace('.', '/');
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object", null);

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, methodName, "()V", null, null);
        body.visitCode();
        body.visitLdcInsn(token);
        body.visitMethodInsn(
                Opcodes.INVOKESTATIC, Type.getInternalName(Probe.class), "bump", "(Ljava/lang/String;)V", false);
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 探针落点：两支各记各的次数，外加最后一次的 token。public 是因为它要被另一份 class 文件引用。 */
    public static final class Probe {

        static int preCalls;
        static int mainCalls;
        static String lastToken;

        private Probe() {}

        public static void bump(String token) {
            if (PRE_TOKEN.equals(token)) {
                preCalls++;
            } else if (MAIN_TOKEN.equals(token)) {
                mainCalls++;
            }
            lastToken = token;
        }

        static void reset() {
            preCalls = 0;
            mainCalls = 0;
            lastToken = null;
        }
    }
}
