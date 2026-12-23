package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.ModJarBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * `--strict` 在装配面必须把**计划期债务**也算进去（D15'）。
 *
 * <p>此前那一支只读「注入面的缺口 + 注入拒绝」两个数：一个制品只要**转换期**为我们记了债、
 * 注入面又恰好干净，它在 `--strict` 下照样装配成功——同一件事两处表态，严格档等于漏了半边。
 * 判据现在只有一处：{@link LandingConclusion}（宿主缺口 / 注入拒绝 / 计划期债）。
 *
 * <p>两条只改一个变量（`--strict` 在不在），同一个制品、同一份映射表、同一个游戏目录。
 */
class AssemblyStrictPlanDebtsTest {

    @Test
    void strictRefusesWhenOnlyThePlanFaceRecordedADebt(@TempDir Path directory) throws IOException {
        Captured strict = assemble(directory, true);

        assertEquals(
                LoaderMain.EXIT_REFUSED,
                strict.exit(),
                "计划期有债 + --strict 必须中止（注入面干净也不例外）: " + strict.out() + "\n--- stderr ---\n"
                        + strict.err());
        assertTrue(
                strict.out().contains("STRICT-REFUSED gaps="),
                "拒绝行要点名严格档与缺口数，否则读的人分不清「模组被拒」与「我们没做到」: " + strict.out());
    }

    @Test
    void withoutStrictTheSameDebtIsOnlyRecorded(@TempDir Path directory) throws IOException {
        Captured lenient = assemble(directory, false);

        assertEquals(
                LoaderMain.EXIT_PLANNED,
                lenient.exit(),
                "默认档是宽松：同一条债只记录、继续装配（唯一变量是 --strict）: "
                        + lenient.out() + "\n--- stderr ---\n" + lenient.err());
        assertFalse(
                lenient.out().contains("STRICT-REFUSED"),
                "没给 --strict 时不许出现严格档的判决行: " + lenient.out());
    }

    private record Captured(int exit, String out, String err) {}

    private static Captured assemble(Path directory, boolean strict) throws IOException {
        Path host = hostJar(directory.resolve("host"));
        Path mappings = mappings(directory);
        Path mod = debtMod(Files.createDirectories(directory.resolve("mods")));
        Path game = Files.createDirectories(directory.resolve("game"));

        java.util.List<String> args = new java.util.ArrayList<>();
        args.add(LoaderMain.ASSEMBLE_ONLY_FLAG);
        args.add(LoaderMain.GAME_DIR_FLAG);
        args.add(game.toString());
        args.add(LoaderMain.MAPPINGS_FLAG);
        args.add(mappings.toString());
        if (strict) {
            args.add(LoaderMain.STRICT_FLAG);
        }
        // 宿主 jar 是**位置参数**（第一个非选项参数），与 `LoaderMainAssembleOnlyTest` 一致。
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

    /** 一件只有描述符的 Fabric 制品：带一个这一版不认的元数据键，转换期为它记一条债。 */
    private static Path debtMod(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"debtmod\",\"version\":\"1.0.0\","
                                + "\"unimuteStrictProbe\":{\"note\":\"这一版加载器不认这个键\"}}")
                        .getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, "debtmod.jar", entries);
    }

    private static final String HOST = "bench/Host";
    private static final String SINK = "bench/Sink";

    /**
     * 宿主 jar 的字节**运行时用 ASM 造**，不从测试 classpath 取。
     *
     * <p>{@code ModJarBuilder.classBytes("bench.Host")} 要求那个类真的编译进测试产物；它不存在时抛
     * 「测试类不在类路径上」，用例连装配面都没进就红——那是夹具在自证环境，不是被测行为。
     * 与 {@code LoaderMainAssembleOnlyTest} 同一个写法：一个 `run()V`、方法体里调一次 `bench/Sink.mix()V`。
     */
    private static Path hostJar(Path directory) throws IOException {
        return ModJarBuilder.write(
                directory,
                "host.jar",
                Map.of(HOST + ".class", hostClass(), SINK + ".class", sinkClass()));
    }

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

    /** 一份真的会改名的 Tiny v2：恒等映射会被装配按 `MOD_MAPPINGS_ABSENT` 拒。 */
    private static Path mappings(Path directory) throws IOException {
        return Files.writeString(
                directory.resolve("mappings.tiny"),
                String.join("\n", "tiny\t2\t0\tofficial\tintermediary", "c\tbench/Host\tbench/class_1", ""),
                StandardCharsets.UTF_8);
    }
}
