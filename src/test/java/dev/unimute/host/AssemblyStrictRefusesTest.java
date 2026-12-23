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
import dev.unimute.testsupport.ModJarBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code --strict} 在**装配面**必须真的中止（D15）。
 *
 * <p>默认口径是「宽松 + 响亮」：能做多少做多少、每条缺口都打出来。{@code --strict} 换的是另一档——
 * 任何「加载器自己的问题」直接拒绝并停止。判决路径（{@code --run}）上这条早就成立
 * （`LoaderMain` 里 `if (strict && !pipeline.unmappedDebts().isEmpty())` 那一支），
 * 而装配面（`--assemble-only`）此前**没有**对应的判据：同一个制品、同一批缺口，
 * 带不带 {@code --strict} 得到同一个退出码——那等于严格档在装配面失效。
 *
 * <p>两条用例只改一个变量：{@code --strict} 在不在。第一件制品带一条「我们没实现的元数据键」，
 * 它在默认档下是**缺口**（继续装配、逐条记录），严格档下必须变成**拒绝**。
 */
class AssemblyStrictRefusesTest {

    /** 宿主夹具的 internal name：jar 条目名、要造的那份字节、映射表左端三处必须是同一个字符串。 */
    private static final String HOST_INTERNAL_NAME = "bench/Host";

    @Test
    void strictRefusesAtTheAssemblyFaceWhenThereIsALoaderGap(@TempDir Path directory) throws IOException {
        Captured strict = assemble(directory, true);

        assertEquals(
                LoaderMain.EXIT_REFUSED,
                strict.exit(),
                "严格档下装配面有缺口必须中止（不是 0，也不是崩溃 3）: " + strict.out() + "\n--- stderr ---\n" + strict.err());
        assertTrue(
                strict.out().contains("STRICT-REFUSED gaps="),
                "拒绝行要点名严格档与缺口数，否则读的人分不清「模组被拒」与「我们没做到」: " + strict.out());
    }

    @Test
    void withoutStrictTheSameAssemblyStillLoads(@TempDir Path directory) throws IOException {
        Captured lenient = assemble(directory, false);

        assertEquals(
                LoaderMain.EXIT_PLANNED,
                lenient.exit(),
                "默认档是宽松：同一条缺口只记录、继续装配（唯一变量是 --strict）: "
                        + lenient.out() + "\n--- stderr ---\n" + lenient.err());
        assertFalse(
                lenient.out().contains("STRICT-REFUSED"),
                "没给 --strict 时不许出现严格档的判决行: " + lenient.out());
    }

    private record Captured(int exit, String out, String err) {}

    private static Captured assemble(Path directory, boolean strict) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mappings = mappings(directory);
        Path mods = Files.createDirectories(directory.resolve("mods"));
        Path mod = gapMod(mods);
        Path game = Files.createDirectories(directory.resolve("game"));

        java.util.List<String> args = new java.util.ArrayList<>();
        args.add(LoaderMain.ASSEMBLE_ONLY_FLAG);
        if (strict) {
            args.add(LoaderMain.STRICT_FLAG);
        }
        args.add(LoaderMain.GAME_DIR_FLAG);
        args.add(game.toString());
        args.add(LoaderMain.MAPPINGS_FLAG);
        args.add(mappings.toString());
        // 宿主 jar 是**位置参数**（第一个非选项参数），不是 `--hostJar`：与 `LoaderMainAssembleOnlyTest` 一致。
        args.add(host.toString());
        args.add(mod.toString());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            int code = LoaderMain.run(args.toArray(new String[0]), outStream, errStream);
            return new Captured(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    /** 一件只有描述符、没有代码的 Fabric 制品，带一个我们没映射的元数据键（＝一条加载器侧缺口）。 */
    private static Path gapMod(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"gapmod\",\"version\":\"1.0.0\","
                                + "\"unimuteStrictProbe\":{\"note\":\"这一版加载器不认这个键\"}}")
                        .getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, "gapmod.jar", entries);
    }

    /**
     * 宿主 jar：一个带 {@code run()V} 的类，够装配面建索引与类表。
     *
     * <p>**字节在运行时生成，不从类路径取**：`bench.Host` 只是这个夹具里的一个名字，
     * 仓里从来没有（也不该有）这个真类。此前这里写的是 `ModJarBuilder.classBytes("bench.Host")`，
     * 那条路径要求「被测类的 .class 真的在测试类路径上」，于是它在构造夹具的第一步就抛
     * `IllegalStateException: 测试类不在类路径上: bench/Host.class`——红在夹具上，
     * 而被测的「严格档在装配面必须中止」一条断言都没执行到（ci run 51088096705）。
     *
     * <p>和同一个包里的 `LoaderMainAssembleOnlyTest` 用同一种做法：ASM 现造字节。两条理由：
     * ① 夹具要能被装配面当成真实宿主索引（有类、有方法），而不是「跳过」；
     * ② 不去 `src/test/java/bench/` 新建一个顶层包——那会让别的用例里「这个类不存在」的断言变味。
     */
    private static byte[] syntheticHostClass() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST_INTERNAL_NAME, null,
                "java/lang/Object", null);
        MethodVisitor run = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        run.visitCode();
        run.visitInsn(Opcodes.RETURN);
        run.visitMaxs(0, 0);
        run.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path hostJar(Path directory) throws IOException {
        return ModJarBuilder.write(
                directory, "host.jar", Map.of(HOST_INTERNAL_NAME + ".class", syntheticHostClass()));
    }

    /** 一份真的会改名的 Tiny v2：恒等映射会被装配按 `MOD_MAPPINGS_ABSENT` 拒。 */
    private static Path mappings(Path directory) throws IOException {
        return Files.writeString(
                directory.resolve("mappings.tiny"),
                String.join(
                        "\n",
                        "tiny\t2\t0\tofficial\tintermediary",
                        "c\t" + HOST_INTERNAL_NAME + "\tbench/class_1",
                        ""),
                StandardCharsets.UTF_8);
    }
}
