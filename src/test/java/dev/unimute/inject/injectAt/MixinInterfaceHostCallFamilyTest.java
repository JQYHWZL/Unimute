package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 合入到<b>接口</b>宿主时，处理器登记的 {@code ownerIsInterface} 必须照实说 {@code true}。
 *
 * <p>为什么这条判据单独存在：这个标志只有一个用途——决定调用点的符号引用族（接口成员要
 * {@code InterfaceMethodref} + {@code invokeinterface}，类成员要 {@code Methodref} + {@code invokevirtual}）。
 * 合入那一步把它写死成 {@code false}，真实制品就在第一次调用时炸：
 * {@code IncompatibleClassChangeError: Method 'void net.minecraft.class_5955.createOxidationLevelIncreasesMap(…)'
 * must be InterfaceMethodref constant}——fabric 的 {@code OxidizableMixin} 正是往接口 {@code class_5955}
 * 里合一个 {@code private static} 处理器。
 *
 * <p>判据卡在「登记的归属」上，因为三个发射点（{@code InjectTransform} / {@code ArgTransform} /
 * {@code ConstantTransform}）读的都是这一个字段：它错了，三条路一起错。
 */
class MixinInterfaceHostCallFamilyTest {

    private static final String INTERFACE_HOST = "bench/CallFamilyInterface";
    private static final String CLASS_HOST = "bench/CallFamilyClass";
    private static final String MIXIN = "bench/CallFamilyMixin";
    private static final String TARGET = "method_34740()Ljava/lang/Object;";
    private static final String HANDLER =
            "createOxidationLevelIncreasesMap(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V";

    @Test
    void aHandlerMergedIntoAnInterfaceHostIsRegisteredAsAnInterfaceMember() {
        MixinMerge.Applied merged = merge(INTERFACE_HOST);

        HandlerMethod handler = merged.handlers().get(MIXIN.replace('/', '.') + "#" + HANDLER);
        assertNotNull(handler, "合入之后处理器必须登记，否则调用点找不到它");
        assertTrue(handler.ownerIsInterface(),
                "宿主是接口时这个标志必须为 true：调用点据此选 InterfaceMethodref，"
                        + "写死 false 就是第一次调用抛 IncompatibleClassChangeError");
    }

    @Test
    void aHandlerMergedIntoAClassHostStaysAClassMember() {
        HandlerMethod handler = merge(CLASS_HOST).handlers().get(MIXIN.replace('/', '.') + "#" + HANDLER);
        assertNotNull(handler, "类宿主同样要登记");
        assertFalse(handler.ownerIsInterface(), "宿主是类时不许说成接口成员：反过来会写成 invokeinterface");
    }

    private static MixinMerge.Applied merge(String hostInternal) {
        byte[] host = host(hostInternal);
        MixinMerge.Result result = MixinMerge.mergeHandlers(host, hostInternal, mixin(), List.of(HANDLER),
                Map.<String, byte[]>of(), Set.<String>of(), Map.<String, byte[]>of(), UnaryOperator.identity(),
                unused -> { });
        return assertInstanceOf(MixinMerge.Applied.class, result);
    }

    /** 夹具宿主：接口或类，都声明一个静态目标方法（注入点本身与这条判据无关）。 */
    private static byte[] host(String internal) {
        boolean iface = internal.equals(INTERFACE_HOST);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | (iface ? Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT
                : Opcodes.ACC_SUPER), internal, null, "java/lang/Object", null);
        MethodVisitor target = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "method_34740",
                "()Ljava/lang/Object;", null, null);
        target.visitCode();
        target.visitInsn(Opcodes.ACONST_NULL);
        target.visitInsn(Opcodes.ARETURN);
        target.visitMaxs(0, 0);
        target.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 夹具混入：接口形态（与 fabric 的 {@code OxidizableMixin} 同形），只有一个 private static 处理器。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, MIXIN, null,
                "java/lang/Object", null);
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC,
                "createOxidationLevelIncreasesMap",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
