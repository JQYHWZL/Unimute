package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code FabricLoader#getConfigDir()} 必须按上游形态惰性创建配置目录。
 *
 * <h2>它钉的那个缺陷</h2>
 *
 * <p>这里曾只 {@code getGameDir().resolve("config")} 不建目录。moonlight 的 {@code FabricConfigSpec}
 * 首次加载走 {@code new FileOutputStream(<游戏目录>/config/moonlight-common.json)}——父目录不存在时
 * {@code FileNotFoundException} 被 moonlight 自己 {@code catch}，但它的 {@code ConfigValue.value}
 * 只有 {@code saveToJson}（就在这次失败的写文件里）才会用默认值补上，于是 {@code onRefresh()} 里
 * {@code Supplier<String>.get()} 答 {@code null}：moonlight 在 {@code globalPacksDir.isEmpty()}、
 * supplementaries 在 {@code xp.isEmpty()} 双双 NPE，入口点执行失败。
 * 事故现场（CI run 53168433446）日志里对应两行
 * {@code Failed to save config literal{Common Configs}: FileNotFoundException .../config/moonlight-common.json}。
 *
 * <p>判据是上游 fabric-loader（{@code FabricLoaderImpl#getConfigDir}）的两条语义：
 * <ul>
 *   <li>目录不存在（连游戏目录都不存在）→ 创建整条路径并返回；探针随后能在里面真的落一个文件；</li>
 *   <li>该路径已被一个**普通文件**占用 → 原样返回（上游 {@code Files.exists} 对文件同样成立），
 *       后续写文件自然失败——我们不比上游更聪明地提前抛。</li>
 * </ul>
 */
class FabricLoaderConfigDirTest {

    private static final String PROBE = "com/example/probe/ConfigDirProbe";
    private static final String PROBE_ENTRY = PROBE.replace('.', '/') + ".class";

    /** 游戏目录不存在时：getConfigDir 建出整条路径，探针在里面落文件成功。 */
    @Test
    void missingConfigDirectoryIsCreatedLikeUpstream(@TempDir Path directory) throws IOException {
        Path gameDir = directory.resolve("runs").resolve("probe-run");
        assertTrue(Files.notExists(gameDir), "夹具前提：游戏目录本身也不存在");

        String printed = run(directory.resolve("jars"), gameDir);

        assertTrue(printed.contains("CONFIG_DIR_OK"),
                "getConfigDir 不许抛：上游语义是先建再还: " + printed);
        assertTrue(Files.isDirectory(gameDir.resolve("config")),
                "返回之前目录必须真的在盘上（moonlight 直接 new FileOutputStream 到它下面）");
        assertTrue(Files.isRegularFile(gameDir.resolve("config").resolve("probe.txt")),
                "探针必须能在配置目录里真的落一个文件——这是 moonlight saveConfig 的实际动作: " + printed);
    }

    /** 该路径被普通文件占用时：原样返回（上游 Files.exists 对文件成立），不提前抛。 */
    @Test
    void regularFileAtConfigPathIsReturnedAsIsLikeUpstream(@TempDir Path directory) throws IOException {
        Path gameDir = directory.resolve("runs").resolve("probe-run");
        Files.createDirectories(gameDir);
        Files.write(gameDir.resolve("config"), "占用".getBytes(StandardCharsets.UTF_8));

        String printed = run(directory.resolve("jars"), gameDir);

        assertTrue(printed.contains("CONFIG_DIR_OK"),
                "上游 Files.exists 对普通文件同样成立：原样返回，不提前抛: " + printed);
        assertTrue(Files.isRegularFile(gameDir.resolve("config")),
                "被普通文件占用的路径必须原样保留：不替换、不删除、不重建: " + printed);
        assertTrue(printed.contains("CONFIG_FILE_WRITE_THREW=")
                        && !printed.contains("CONFIG_FILE_WRITTEN=true"),
                "往一个文件路径里落文件必须按文件系统的原样失败（探针落盘动作不可能成功）: " + printed);
    }

    // ---------------------------------------------------------------- 执行

    private static String run(Path jarDir, Path gameDir) throws IOException {
        Path jar = jar(jarDir);
        List<String> ledger = new ArrayList<>();
        Consumer<String> out = ledger::add;
        ByteArrayOutputStream probeOut = new ByteArrayOutputStream();
        HostRunner.Outcome outcome;
        PrintStream original = System.out;
        try (PrintStream capture = new PrintStream(probeOut, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            outcome = HostRunner.run(
                    List.of(mod()),
                    Map.of("probemod.jar", jar),
                    FabricLoaderConfigDirTest.class.getClassLoader(),
                    NeoForgeEntrypointArguments.declared(),
                    Map.of("probemod", new HostRunner.ModDeclarations(
                            List.of(), List.of(), List.of(),
                            RegistrySiteScanner.scan(HostClassLoader.readClasses(jar)))),
                    0,
                    null,
                    Map.of(),
                    out,
                    gameDir);
        } finally {
            System.setOut(original);
        }
        String printed = probeOut.toString(StandardCharsets.UTF_8);
        assertTrue(outcome instanceof HostRunner.Outcome.Ran,
                "这次加载必须跑完而不是被拒: " + ledger + " outcome=" + outcome);
        return printed + "\n" + String.join("\n", ledger);
    }

    // ---------------------------------------------------------------- 夹具

    private static UmIr.Mod mod() {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact("probemod.jar", "0".repeat(63) + "1", 512L),
                new UmIr.Identity("probemod", "1.0.0", "probemod"),
                List.of(new UmIr.Entrypoint(
                        UmIr.Slot.INIT,
                        PROBE.replace('/', '.'),
                        "onInitialize",
                        "()V",
                        "net.fabricmc.api.ModInitializer",
                        PROBE_ENTRY,
                        new UmIr.Origin("FABRIC", "fabric.mod.json", "/entrypoints/main/0"))),
                List.of(),
                List.of(),
                List.of());
    }

    private static Path jar(Path directory) throws IOException {
        Files.createDirectories(directory);
        Path jar = directory.resolve("probemod.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("fabric.mod.json"));
            out.write("{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\"}"
                    .getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry(PROBE_ENTRY));
            out.write(probeClass());
            out.closeEntry();
        }
        return jar;
    }

    /**
     * 探针方法体：{@code getConfigDir} 包一层 RuntimeException 捕获，随后往返回的目录里写一个文件，
     * 写失败把异常类名原样打出来。
     */
    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                return "java/lang/Object";
            }
        };
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE.replace('.', '/'),
                null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "onInitialize", "()V", null, null);
        body.visitCode();

        // configDir = FabricLoader.getInstance().getConfigDir() —— RuntimeException 单独一条出口
        Label ok = new Label();
        Label okEnd = new Label();
        Label loaderThrew = new Label();
        Label afterLoader = new Label();
        body.visitTryCatchBlock(ok, okEnd, loaderThrew, "java/lang/RuntimeException");
        body.visitLabel(ok);
        body.visitMethodInsn(Opcodes.INVOKESTATIC, "net/fabricmc/loader/api/FabricLoader", "getInstance",
                "()Lnet/fabricmc/loader/api/FabricLoader;", true);
        body.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/fabricmc/loader/api/FabricLoader", "getConfigDir",
                "()Ljava/nio/file/Path;", true);
        body.visitVarInsn(Opcodes.ASTORE, 1);
        println(body, "CONFIG_DIR_OK");
        // 诊断行：探针实际拿到的配置目录路径（夹具用它对账「创建的就是夹具给的目录」）。
        body.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        body.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        body.visitInsn(Opcodes.DUP);
        body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        body.visitLdcInsn("CONFIG_DIR_PATH=");
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitVarInsn(Opcodes.ALOAD, 1);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "toString",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println",
                "(Ljava/lang/String;)V", false);
        body.visitLabel(okEnd);

        // Files.write(configDir, "probe".getBytes(UTF_8)) —— IOException 原样报类名
        Label writeStart = new Label();
        Label writeEnd = new Label();
        Label writeHandler = new Label();
        body.visitTryCatchBlock(writeStart, writeEnd, writeHandler, "java/io/IOException");
        body.visitLabel(writeStart);
        body.visitVarInsn(Opcodes.ALOAD, 1);
        body.visitLdcInsn("probe.txt");
        body.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/nio/file/Path", "resolve",
                "(Ljava/lang/String;)Ljava/nio/file/Path;", true);
        body.visitLdcInsn("probe");
        body.visitFieldInsn(Opcodes.GETSTATIC, "java/nio/charset/StandardCharsets", "UTF_8",
                "Ljava/nio/charset/Charset;");
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "getBytes",
                "(Ljava/nio/charset/Charset;)[B", false);
        body.visitInsn(Opcodes.ICONST_0);
        body.visitTypeInsn(Opcodes.ANEWARRAY, "java/nio/file/OpenOption");
        body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/nio/file/Files", "write",
                "(Ljava/nio/file/Path;[B[Ljava/nio/file/OpenOption;)Ljava/nio/file/Path;", false);
        body.visitInsn(Opcodes.POP);
        println(body, "CONFIG_FILE_WRITTEN=true");
        body.visitLabel(writeEnd);
        body.visitJumpInsn(Opcodes.GOTO, afterLoader);

        body.visitLabel(writeHandler);
        body.visitVarInsn(Opcodes.ASTORE, 2);
        body.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        body.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        body.visitInsn(Opcodes.DUP);
        body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        body.visitLdcInsn("CONFIG_FILE_WRITE_THREW=");
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitVarInsn(Opcodes.ALOAD, 2);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Throwable", "toString",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println",
                "(Ljava/lang/String;)V", false);
        body.visitJumpInsn(Opcodes.GOTO, afterLoader);

        body.visitLabel(loaderThrew);
        body.visitVarInsn(Opcodes.ASTORE, 2);
        body.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        body.visitTypeInsn(Opcodes.NEW, "java/lang/StringBuilder");
        body.visitInsn(Opcodes.DUP);
        body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false);
        body.visitLdcInsn("CONFIG_DIR_THREW=");
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitVarInsn(Opcodes.ALOAD, 2);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Throwable", "getMessage",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append",
                "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString",
                "()Ljava/lang/String;", false);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println",
                "(Ljava/lang/String;)V", false);

        body.visitLabel(afterLoader);
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void println(MethodVisitor body, String text) {
        body.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
        body.visitLdcInsn(text);
        body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println",
                "(Ljava/lang/String;)V", false);
    }
}
