package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 注册扫描面对 {@code DeferredRegister#register(IEventBus)} 的两种结局：**认得下**、**认不下就带码记**。
 *
 * <p>来由：这条形态此前被记成 {@code RC006}（「形态认得出、但没有执行路径」），于是每件用
 * {@code DeferredRegister} 的制品都带一行 {@code REGISTRY_UNMAPPED}。两半同改之后（扫描面认下 + 运行面
 * 在 {@code RegistryBridge#deferredToBus} 真落地），这一族必须**既不产码、也不被静默丢弃**——所以这里两条一起钉：
 * 认得的形态进 {@code executable} 且不留 unmapped 记录；不认得的形态仍然带码进 unmapped。
 *
 * <p>运行期那一半（注册项真的进 {@code HostRegistry}）不在本用例里：夹具父加载器没有原版注册表，
 * 落地必然走带码缺口那条路。那一半由启动摘要的 {@code registry landed=…} 行回答，用例不替它作答。
 */
class DeferredToBusRecognitionTest {

    private static final String PROBE_INTERNAL = "com/example/probe/DeferredBusProbe";
    private static final String PROBE_ENTRY = PROBE_INTERNAL + ".class";

    /** Forge 延迟注册器的落地时刻：{@code register(IEventBus)}。 */
    private static final String DEFERRED_TO_BUS = "(Lnet/minecraftforge/eventbus/api/IEventBus;)V";

    @Test
    void theBusRegistrationIsRecognisedAsExecutableAndLeavesNoUnmappedRecord(@TempDir Path directory)
            throws IOException {
        RegistrySiteScanner.Scan scan = RegistrySiteScanner.scan(
                HostClassLoader.readClasses(jar(directory, probe("net/minecraftforge/registries/DeferredRegister",
                        DEFERRED_TO_BUS))));

        assertEquals(1, scan.matched().size(), "这一处形态必须被规则表命中: " + scan.matched());
        assertTrue(scan.matched().get(0).kind().executable(),
                "DeferredRegister.register(IEventBus) 两半同改之后必须算「有执行路径」，否则它又会退回 RC006");
        assertTrue(scan.unmatched().isEmpty(), "认得下的形态不许再进未识别清单: " + scan.unmatched());
    }

    /**
     * 哨兵：**不认识的注册形态必须留在未识别清单里**。
     *
     * <p>它不是「多余的重复用例」：这条断言守的是「我们的判据不够时，声明不许被静默丢弃」——
     * 一旦有人把未识别分支改成丢弃（或把它并入"已知形态"以求数字好看），这里就会红。
     * 删它等于把这道哨兵拆掉，别删。
     */
    @Test
    void anUnknownRegistrationShapeStillLandsInTheUnmappedList(@TempDir Path directory) throws IOException {
        RegistrySiteScanner.Scan scan = RegistrySiteScanner.scan(
                HostClassLoader.readClasses(jar(directory,
                        probe("net/minecraftforge/registries/UnknownRegistrar", "(Ljava/lang/Object;)V"))));

        assertTrue(scan.unmatched().size() >= 1,
                "认不出的注册形态必须留在未识别清单里（那是我们的判据不够，不许静默丢弃）: " + scan.unmatched());
    }

    /** 一个类，其 {@code blockedRegistration()} 里有一处「形如注册」的调用；扫描读指令表、不看可达性。 */
    private static byte[] probe(String owner, String descriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, PROBE_INTERNAL, null, "java/lang/Object", null);

        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(0, 0);
        constructor.visitEnd();

        MethodVisitor code = writer.visitMethod(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "blockedRegistration", "()V", null, null);
        code.visitCode();
        code.visitInsn(Opcodes.ACONST_NULL);
        code.visitInsn(Opcodes.ACONST_NULL);
        code.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "register", descriptor, false);
        code.visitInsn(Opcodes.POP);
        code.visitInsn(Opcodes.RETURN);
        code.visitMaxs(0, 0);
        code.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Path jar(Path directory, byte[] probeBytes) throws IOException {
        Path jar = directory.resolve("probemod.jar");
        try (OutputStream file = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry(PROBE_ENTRY));
            zip.write(probeBytes);
            zip.closeEntry();
        }
        return jar;
    }
}
