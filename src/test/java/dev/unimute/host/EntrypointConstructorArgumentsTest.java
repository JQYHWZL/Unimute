package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import dev.unimute.ir.UmIr;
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
import org.objectweb.asm.Type;

/**
 * D-06 的可红判据：**带参的 {@code @Mod} 构造器入口点必须按签名拿到实参并被执行**。
 *
 * <h2>它钉的那个缺陷</h2>
 *
 * <p>{@code EntrypointInvoker.invoke} 曾把构造器入口点的实参写死成 {@code new Object[0]}，从不问实参来源。
 * 而 Forge 的 {@code @Mod} 构造器常规形态就是带参（{@code (IEventBus, ModContainer)} 这类）。写死的后果：
 * {@code constructor.newInstance(new Object[0])} 抛 {@code IllegalArgumentException}（参数个数不符），
 * 而那个 catch 只覆盖 {@code InvocationTargetException | ReflectiveOperationException | LinkageError}——
 * {@code IllegalArgumentException} 是 RuntimeException，直接逃出去，被上层记成「未分类异常」：
 * 入口点不执行，也不成为一条带码的缺口。
 *
 * <p>判据是最小形态：构造器吃一个 {@code String}，实参来源给出 {@code "ctor-arg"}，构造器把它交给
 * {@link Sink#capture}。改前这条会失败（{@code Outcome} 是 {@code Refused}，`Sink` 收不到值）；改后
 * 必须是 {@code Ran} 且 {@code Sink} 收到了那个值——证明「带参构造器被执行，且实参来自来源」。
 */
class EntrypointConstructorArgumentsTest {

    private static final String PROBE = "com.example.probe.CtorProbe";
    private static final String PROBE_ENTRY = "com/example/probe/CtorProbe.class";

    /** 探针落点：被抓到的实参。public 是因为它要被另一份 class 文件（probe）引用。 */
    public static final class Sink {

        static String captured;

        private Sink() {}

        public static void capture(String value) {
            captured = value;
        }

        static void reset() {
            captured = null;
        }
    }

    @Test
    void aConstructorEntrypointWithArgumentsReceivesThemAndRuns(@TempDir Path directory) throws IOException {
        Sink.reset();
        Path jar = jar(directory, Map.of(PROBE_ENTRY, constructorProbe()));

        EntrypointArgumentProvider provider = new EntrypointArgumentProvider() {
            @Override
            public Set<String> suppliedTypes() {
                return Set.of("java/lang/String");
            }

            @Override
            public Object[] argumentsFor(String ownerClass, String descriptor) {
                return new Object[] {"ctor-arg"};
            }
        };

        HostRunner.Outcome outcome = HostRunner.run(
                List.of(mod(constructorEntrypoint())),
                Map.of("probemod.jar", jar),
                getClass().getClassLoader(),
                provider);

        HostRunner.Outcome.Ran ran = assertInstanceOf(HostRunner.Outcome.Ran.class, outcome,
                "带参构造器入口点必须被执行；改前它因 new Object[0] 抛 IllegalArgumentException 而不执行: " + outcome);
        assertEquals(List.of("probemod@INIT " + PROBE + "#<init>(Ljava/lang/String;)V"), ran.report().executed());
        assertEquals("ctor-arg", Sink.captured, "构造器必须拿到实参来源给的参数，而不是空数组");
    }

    // ---------------------------------------------------------------- fixtures

    private static UmIr.Entrypoint constructorEntrypoint() {
        return new UmIr.Entrypoint(
                UmIr.Slot.INIT,
                PROBE,
                "<init>",
                "(Ljava/lang/String;)V",
                "net.minecraftforge.fml.common.Mod",
                PROBE_ENTRY,
                new UmIr.Origin("FORGE", "META-INF/mods.toml", "/mods/0"));
    }

    private static UmIr.Mod mod(UmIr.Entrypoint entrypoint) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FORGE",
                UmIr.Side.BOTH,
                new UmIr.Artifact("probemod.jar", "0".repeat(63) + "1", 512L),
                new UmIr.Identity("probemod", "1.0.0", "probemod"),
                List.of(entrypoint),
                List.of(),
                List.of(),
                List.of());
    }

    private static Path jar(Path directory, Map<String, byte[]> entries) throws IOException {
        Path jar = directory.resolve("probemod.jar");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(("modLoader=\"javafml\"\nloaderVersion=\"[47,)\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"probemod\"\n"
                    + "version=\"1.0.0\"\n").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    /** 探针类：{@code (String)V} 构造器把实参交给 {@link Sink#capture}，没有入口方法。 */
    private static byte[] constructorProbe() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                PROBE.replace('.', '/'), null, "java/lang/Object", null);

        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/lang/String;)V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitMethodInsn(Opcodes.INVOKESTATIC, Type.getInternalName(Sink.class), "capture",
                "(Ljava/lang/String;)V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
