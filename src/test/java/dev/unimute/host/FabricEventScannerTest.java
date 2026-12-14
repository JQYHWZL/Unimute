package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.event.EventRule;
import dev.unimute.adapt.event.EventScanResult;
import dev.unimute.adapt.event.EventSubscription;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Fabric 事件扫描器：只认「{@code GETSTATIC <EventHolder>.<CONSTANT>} + {@code register(...)}」这一形态，
 * 且回调只有 lambda 的方法引用（{@code LambdaMetafactory} 的 impl {@code Handle}）才可静态命名。
 *
 * <p>四向必须同时钉住：
 * <ol>
 *   <li>白名单内常量 + 方法引用 → 收成订阅，{@code eventType} 用 {@code EventKind} 的规范化键（证明没另建常量表）；</li>
 *   <li>白名单内常量 + 非 lambda 实参 → {@link EventRule#CALLBACK} 未映射，理由写清「匿名类/运行期取值」；</li>
 *   <li>认得容器、常量没登记 → {@link EventRule#EVENT_TYPE} 未映射（与「不认识这个 API」同一桶，与回调形态分开）；</li>
 *   <li>完全不认识的容器 → 不产任何行（那不是事件注册点）。</li>
 * </ol>
 */
class FabricEventScannerTest {

    private static final String NETWORKING = "net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents";
    private static final String EVENT = "net/fabricmc/fabric/api/event/Event";

    @Test
    void aMethodReferenceRegistrationIsNamed() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering(NETWORKING, "JOIN", true))).result();

        assertEquals(1, result.subscriptions().size(), "lambda 方法引用必须被静态命名：" + result.unmapped());
        EventSubscription subscription = result.subscriptions().get(0);
        assertEquals("player:join", subscription.eventType(), "事件键必须来自 EventKind 的规范化键");
        assertEquals("Listener", subscription.callbackClass());
        assertEquals("onJoin", subscription.callbackMethod());
        assertTrue(result.unmapped().isEmpty(), result.unmapped().toString());
    }

    @Test
    void anAnonymousOrRuntimeListenerIsUnmappedWithItsOwnRule() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering(NETWORKING, "JOIN", false))).result();

        assertTrue(result.subscriptions().isEmpty(), "匿名类实例不许被当成已命名：" + result.subscriptions());
        assertEquals(1, result.unmapped().size());
        assertEquals(EventRule.CALLBACK, result.unmapped().get(0).rule());
        assertTrue(result.unmapped().get(0).reason().contains("匿名类"),
                "理由必须读出是匿名类/运行期取值，而不是一句「未映射」：" + result.unmapped().get(0).reason());
    }

    @Test
    void aKnownHolderWithAnUnregisteredConstantIsEventType() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering(NETWORKING, "INIT", true))).result();

        assertEquals(1, result.unmapped().size());
        assertEquals(EventRule.EVENT_TYPE, result.unmapped().get(0).rule(),
                "认得容器、常量没登记：这是「我们没承载这个事件」，不是回调形态问题");
    }

    @Test
    void anUnknownHolderProducesNothing() {
        EventScanResult result = FabricEventScanner.scan(Map.of(
                "demo/Mod", registering("com/example/NotAnEvent", "JOIN", true))).result();

        assertTrue(result.subscriptions().isEmpty(), result.subscriptions().toString());
        assertTrue(result.unmapped().isEmpty(), "不是事件容器就不该产行：" + result.unmapped());
    }

    @Test
    void theTwoOutputsAgreeWithEachOther() {
        FabricEventScanner.Scan scan =
                FabricEventScanner.scan(Map.of("demo/Mod", registering(NETWORKING, "JOIN", true)));

        assertEquals(scan.result().subscriptions().size(), scan.registrations().size(),
                "两份产出必须同一次扫描、同一个循环里生成，一条对一条：" + scan.result() + " / " + scan.registrations());
        var subscription = scan.result().subscriptions().get(0);
        var registration = scan.registrations().get(0);
        assertEquals(subscription.eventType(), registration.eventType(), "事件键必须同一份");
        assertEquals("Listener#onJoin", subscription.callbackClass() + "#" + subscription.callbackMethod());
        assertEquals("demo.Mod", registration.modClass(), "modClass 是写法类（归属用）");
        assertEquals("net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents",
                registration.holderClass(), "holderClass 是事件容器（派发反射用）");
        assertEquals("JOIN", registration.field(), "派发要能定位事件字段");
    }

    /**
     * 造一个类：{@code static void run() { <Holder>.<CONSTANT>.register(<回调>); }}。
     * {@code named=true} 时回调是 lambda 方法引用（invokedynamic + LambdaMetafactory 的 impl Handle），
     * 否则是 {@code new Object()}（匿名类/运行期取值那一路的代表）。
     */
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
                                    + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                                    + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false),
                    Type.getType("(Ljava/lang/Object;)V"),
                    new Handle(Opcodes.H_INVOKESTATIC, "demo/Listener", "onJoin", "()V", false),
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
