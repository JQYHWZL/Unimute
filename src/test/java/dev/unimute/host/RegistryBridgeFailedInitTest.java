package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「第一次就失败的类，**第二次**再取用」必须是**带码拒绝**，不许是 {@code NoClassDefFoundError}。
 *
 * <p><b>为什么不测第一次就够</b>：这条缺陷的触发条件是「第二次」。第一次取一个 {@code <clinit>} 抛异常的类，
 * 抛的是 {@code ExceptionInInitializerError}——产品原本就捕它；同一个 JVM 里**第二次**再取，抛的是
 * {@code NoClassDefFoundError: Could not initialize class …}，它是 {@code LinkageError} 而**不是**
 * {@code ExceptionInInitializerError}，于是结局从「带码拒绝」变成「崩穿调用方」。只测第一次会绿，
 * 而且绿得毫无意义。
 *
 * <p>真机形态：引导失败之后同一张原版注册表会被多处取用（落地、读回、派发各一次），第一处拿到「这张表这次没有」，
 * 第二处直接把加载器崩掉——玩家看到的是「加载器崩了」而不是「少了一张表」。
 *
 * <p><b>这是产品缺陷的专测，不是测试基建</b>：被测对象是 {@code RegistryBridge#staticValue} 的异常边界，
 * 夹具只负责造一个「第一次就失败」的类。
 */
class RegistryBridgeFailedInitTest {

    private static final String BROKEN_INTERNAL = "dev/unimute/probe/BrokenInit";
    private static final String BROKEN_BINARY = "dev.unimute.probe.BrokenInit";

    @Test
    void theSecondTouchOfAClassWhoseInitFailedIsACodedRefusalNotANoClassDefFoundError() throws Exception {
        InitFailingLoader loader = new InitFailingLoader();
        loader.defineBroken();

        // 第一次：初始化，抛 ExceptionInInitializerError（产品原本就捕它）。
        assertThrows(
                ExceptionInInitializerError.class,
                () -> Class.forName(BROKEN_BINARY, true, loader),
                "夹具前提：第一次取用必须真的炸在 <clinit> 里");

        // 第二次：同一个类已经初始化失败过——JVM 这次抛 NoClassDefFoundError（也是 LinkageError，但不是 EIIE）。
        // 注意 `getDeclaredFields()` **不触发初始化**，所以这里必须真的去读一个静态字段。
        Class<?> sameClass = Class.forName(BROKEN_BINARY, false, loader);
        Field probe = sameClass.getDeclaredField("PROBE");
        probe.setAccessible(true);
        assertThrows(
                LinkageError.class,
                () -> probe.get(null),
                "夹具前提：第二次取用必须走「已初始化失败过」这条 JVM 路径");

        // 被测：产品在第二次取用时给出的结局必须是带码拒绝（Absent），不是 LinkageError。
        Method staticValue = RegistryBridge.class.getDeclaredMethod("staticValue", Field.class);
        staticValue.setAccessible(true);

        InvocationTargetException refused = assertThrows(
                InvocationTargetException.class,
                () -> staticValue.invoke(null, probe),
                "第二个取用点不许把 NoClassDefFoundError 直接放出来");

        Throwable cause = refused.getCause();
        assertNotNull(cause, "反射调用必须带出被包装的结局");
        assertFalse(
                cause instanceof LinkageError,
                "第二次取用仍抛 LinkageError（第一次 ExceptionInInitializerError 之后的那一次）："
                        + "那会让加载器崩掉而不是带码拒绝：" + cause);
        assertTrue(
                cause.getClass().getName().startsWith("dev.unimute.host.RegistryBridge$Absent"),
                "结局必须是 RegistryBridge 的带码拒绝（Absent），实际是 " + cause.getClass().getName()
                        + "：" + cause.getMessage());
        assertTrue(
                String.valueOf(cause.getMessage()).contains(RegistryBridge.LANDING_GAP_CODE),
                "拒绝必须带可聚合的码 " + RegistryBridge.LANDING_GAP_CODE + "，实际：" + cause.getMessage());
    }

    /** 一个只看得见 bootstrap 的加载器：用来定义「`<clinit>` 必炸」的探针类。 */
    private static final class InitFailingLoader extends ClassLoader {

        InitFailingLoader() {
            super(null);
        }

        Class<?> defineBroken() {
            byte[] bytes = bytes();
            return defineClass(BROKEN_BINARY, bytes, 0, bytes.length);
        }

        private static byte[] bytes() {
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
            writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, BROKEN_INTERNAL, null,
                    "java/lang/Object", null);
            writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "PROBE", "Ljava/lang/Object;", null, null)
                    .visitEnd();
            MethodVisitor init = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            init.visitCode();
            init.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
            init.visitInsn(Opcodes.DUP);
            init.visitLdcInsn("probe: clinit fails on purpose");
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                    "(Ljava/lang/String;)V", false);
            init.visitInsn(Opcodes.ATHROW);
            init.visitMaxs(0, 0);
            init.visitEnd();
            writer.visitEnd();
            return writer.toByteArray();
        }
    }
}
