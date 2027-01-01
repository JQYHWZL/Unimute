package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.event.EventRule;
import dev.unimute.adapt.event.EventScanResult;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Fabric 事件扫描器：**读事件常量发火不是订阅**。
 *
 * <p>fabric-api 自己的实现类会读同一个静态事件常量，紧接着调 {@code Event.invoker()}——那是它在把事件
 * 投给监听器（发火点），不是模组在订阅。只有 {@code <CONSTANT>} 之后真的被 {@code Event.register(...)}
 * 收走的才是订阅。此前扫描器在 {@code GETSTATIC} 当场就给「认得的容器、没登记的常量」记一条
 * {@code EVENT_UNMAPPED}，于是 fabric-api 自己的发火点（{@code MinecraftServerMixin} 的
 * {@code START_DATA_PACK_RELOAD}/{@code END_DATA_PACK_RELOAD}/{@code SYNC_DATA_PACK_CONTENTS}、
 * {@code ServerPlayNetworkAddon} 的 {@code ServerPlayConnectionEvents.INIT}）被记成「模组订阅了加载器
 * 没承载的事件」——根本没有监听器被登记，这条债是假的。
 *
 * <p>四向钉住：发火不产行；发火之后同方法里的无关 {@code register(...)} 也不产行（待定常量已作废）；
 * 认不出的常量**真的**被 {@code register} 时仍然产 {@link EventRule#EVENT_TYPE}（lambda 与匿名类回调
 * 都一样）；认得且已登记的常量走原来的两向（这一组由 {@code FabricEventScannerTest} 钉）。
 */
class FabricEventScannerFiringSiteTest {

    private static final String LIFECYCLE = "net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents";
    private static final String NETWORKING = "net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents";
    private static final String EVENT = "net/fabricmc/fabric/api/event/Event";

    @Test
    void aFiringSiteIsNotASubscription() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", firing(NETWORKING, "INIT"))).result();

        assertTrue(result.subscriptions().isEmpty(), "发火点不是订阅：" + result.subscriptions());
        assertTrue(result.unmapped().isEmpty(),
                "fabric-api 自己调 invoker() 不是「模组订阅了没承载的事件」，不产缺口：" + result.unmapped());
    }

    @Test
    void aFiringSiteDoesNotLeakIntoALaterUnrelatedRegister() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", firingThenUnrelatedRegister())).result();

        assertTrue(result.subscriptions().isEmpty(), "非事件 register 不是事件订阅：" + result.subscriptions());
        assertTrue(result.unmapped().isEmpty(),
                "发火之后同方法里出现的 register(...) 不许算到那个事件常量头上：" + result.unmapped());
    }

    @Test
    void anUnknownConstantThatIsReallyRegisteredIsStillEventType() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering(LIFECYCLE, "END_DATA_PACK_RELOAD", true))).result();

        assertTrue(result.subscriptions().isEmpty(), "没登记的常量不成订阅：" + result.subscriptions());
        assertEquals(1, result.unmapped().size(), "真被 register(...) 订阅了才产未映射：" + result.unmapped());
        assertEquals(EventRule.EVENT_TYPE, result.unmapped().get(0).rule(),
                "认得容器、常量没登记：这是「我们没承载这个事件」，不是回调形态问题");
        assertTrue(result.unmapped().get(0).shape().contains("ServerLifecycleEvents.END_DATA_PACK_RELOAD"),
                "未映射行要写出是哪个常量：" + result.unmapped().get(0).shape());
    }

    @Test
    void anUnknownConstantWithAnAnonymousCallbackIsStillEventType() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering(LIFECYCLE, "END_DATA_PACK_RELOAD", false))).result();

        assertEquals(1, result.unmapped().size(), "回调是匿名类不改变「事件类型没登记」这一归因："
                + result.unmapped());
        assertEquals(EventRule.EVENT_TYPE, result.unmapped().get(0).rule(),
                "未映射的字段是事件类型，不是回调形态");
        assertTrue(result.subscriptions().isEmpty(), result.subscriptions().toString());
    }

    @Test
    void firingInOneMethodDoesNotHideRegistrationInAnother() {
        // 同一个类里：run() 是 fabric-api 的发火点，register() 是模组（或 fabric-api）自己的订阅。
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", firingAndRegistering())).result();

        assertEquals(1, result.unmapped().size(),
                "发火方法不产行、订阅方法仍产一条：" + result.unmapped());
        assertEquals(EventRule.EVENT_TYPE, result.unmapped().get(0).rule());
    }

    /** {@code static void run() { <Holder>.<CONSTANT>.invoker(); }}——fabric-api 的发火形态。 */
    private static byte[] firing(String holder, String constant) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/Mod", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, holder, constant, "L" + EVENT + ";");
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "invoker", "()Ljava/lang/Object;", false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 发火之后同方法里再出现一个名字叫 register 的无关调用（不是事件总线）。 */
    private static byte[] firingThenUnrelatedRegister() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/Mod", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, LIFECYCLE, "SERVER_STARTED", "L" + EVENT + ";");
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "invoker", "()Ljava/lang/Object;", false);
        method.visitInsn(Opcodes.POP);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, "demo/Registry", "register", "()V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] firingAndRegistering() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/Mod", null, "java/lang/Object", null);
        MethodVisitor fire = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        fire.visitCode();
        fire.visitFieldInsn(Opcodes.GETSTATIC, LIFECYCLE, "END_DATA_PACK_RELOAD", "L" + EVENT + ";");
        fire.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "invoker", "()Ljava/lang/Object;", false);
        fire.visitInsn(Opcodes.POP);
        fire.visitInsn(Opcodes.RETURN);
        fire.visitMaxs(0, 0);
        fire.visitEnd();
        MethodVisitor register =
                writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "register", "()V", null, null);
        register.visitCode();
        register.visitFieldInsn(Opcodes.GETSTATIC, LIFECYCLE, "END_DATA_PACK_RELOAD", "L" + EVENT + ";");
        register.visitInvokeDynamicInsn("accept", "()Lnet/fabricmc/fabric/api/event/Event;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                                + "Ljava/lang/invoke/CallSite;", false),
                Type.getType("(Ljava/lang/Object;)V"),
                new Handle(Opcodes.H_INVOKESTATIC, "demo/Listener", "onReload", "()V", false),
                Type.getType("()V"));
        register.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "register",
                "(Ljava/lang/Object;)L" + EVENT + ";", false);
        register.visitInsn(Opcodes.POP);
        register.visitInsn(Opcodes.RETURN);
        register.visitMaxs(0, 0);
        register.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code static void run() { <Holder>.<CONSTANT>.register(<回调>); }}——真实订阅形态。 */
    private static byte[] registering(String holder, String constant, boolean named) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/Mod", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, holder, constant, "L" + EVENT + ";");
        if (named) {
            method.visitInvokeDynamicInsn("accept", "()Lnet/fabricmc/fabric/api/event/Event;",
                    new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                                    + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                                    + "Ljava/lang/invoke/CallSite;", false),
                    Type.getType("(Ljava/lang/Object;)V"),
                    new Handle(Opcodes.H_INVOKESTATIC, "demo/Listener", "onReload", "()V", false),
                    Type.getType("()V"));
        } else {
            method.visitTypeInsn(Opcodes.NEW, "java/lang/Object");
            method.visitInsn(Opcodes.DUP);
            method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        }
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "register",
                "(Ljava/lang/Object;)L" + EVENT + ";", false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
