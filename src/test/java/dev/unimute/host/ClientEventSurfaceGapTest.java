package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 客户端**事件面**上的注册必须逐条留痕，而不是一条都不出现。
 *
 * <p>此前 {@link ClientHookScanner} 只认 {@code net/fabricmc/fabric/api/client/**} 上名字以
 * {@code register} 开头的**静态**调用；{@code HudRenderCallback.EVENT.register(...)} 这一族的
 * {@code register} 挂在 {@code net/fabricmc/fabric/api/event/Event} 上，于是整族（语料里
 * {@code ScreenEvents.AFTER_INIT} 9 处、{@code HudRenderCallback.EVENT} 7 处、
 * {@code ClientLifecycleEvents} 7 处等）在报表里与「模组没声明客户端面」长得一模一样。
 *
 * <p>三向各钉一条：
 * <ol>
 *   <li>客户端事件面 → 一条 {@code CLIENT_UNMAPPED}，形态里点名是哪个面；</li>
 *   <li>{@code ClientTickEvents} 仍走白名单那条路，不许被这两条判据同时算一次（否则同一处注册两个结局）；</li>
 *   <li>非客户端的事件（{@code UseBlockCallback}）不归这一栏——它属于事件面的判据。</li>
 * </ol>
 */
class ClientEventSurfaceGapTest {

    private static final String EVENT = "net/fabricmc/fabric/api/event/Event";
    private static final String EVENT_TYPE = "Lnet/fabricmc/fabric/api/event/Event;";

    @Test
    void aClientEventSurfaceRegistrationIsACodedGap() {
        byte[] bytes = clientRegistering(
                "net/fabricmc/fabric/api/client/rendering/v1/HudRenderCallback", "EVENT");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientUi", bytes));

        List<UnmappedClientDeclaration> unmapped = scan.unmapped();
        assertEquals(1, unmapped.size(), "客户端事件面必须逐条留痕：" + unmapped);
        assertEquals(ClientRule.HOOK, unmapped.get(0).rule(), unmapped.get(0).message());
        assertTrue(unmapped.get(0).shape().contains("HudRenderCallback.EVENT"),
                "缺口要点名是哪个事件面，否则无法按面聚合：" + unmapped.get(0).message());
        assertTrue(unmapped.get(0).reason().contains("加载器侧缺口"),
                "归因必须是我方（我们没派发这个面），不是模组写错：" + unmapped.get(0).message());
    }

    @Test
    void theWhitelistedTickEventsPathIsNotCountedTwice() {
        // 真实字段类型是 ClientTickEvents$EndTick，不是 Event——这条是回归护栏（修前也绿）：
        // 它钉的是「分支次序」与「真实形态天然不命中事件面判据」，不证明本笔新增的那一档。
        byte[] bytes = clientRegistering(
                "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents", "END_CLIENT_TICK",
                "Lnet/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents$EndTick;");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientTick", bytes));

        assertEquals(1, scan.unmapped().size(), "这处注册只有一个结局：" + scan.unmapped());
        assertEquals(ClientRule.LISTENER, scan.unmapped().get(0).rule(),
                "实例监听器认不出名字 → 监听器那条规则；不许再叠一条事件面缺口：" + scan.unmapped().get(0).message());
    }

    /** 回归护栏（修前也绿）：挡的是「判据写成 fabric/api/ 而不是 fabric/api/client/」这种过宽实现。 */
    @Test
    void aNonClientEventIsNotRecordedOnTheClientFace() {
        byte[] bytes = clientRegistering("net/fabricmc/fabric/api/event/player/UseBlockCallback", "EVENT");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/Events", bytes));

        assertFalse(scan.unmapped().stream().anyMatch(gap -> gap.rule() == ClientRule.HOOK),
                "非客户端的事件由事件面作答，客户端这一栏不许抢：" + scan.unmapped());
    }

    /**
     * 造一个类：在 {@code init()} 里做 {@code GETSTATIC <owner>.<field>} 然后
     * {@code Event.register(new Listener())}。监听器刻意用实例（{@code NEW}），
     * 这样它走「认不出名字」那一档，不会把 tick 的白名单结果掩盖掉。
     */
    private static byte[] clientRegistering(String owner, String field) {
        return clientRegistering(owner, field, EVENT_TYPE);
    }

    private static byte[] clientRegistering(String owner, String field, String fieldType) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/ClientUi", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, owner, field, fieldType);
        method.visitTypeInsn(Opcodes.NEW, "demo/Listener");
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "demo/Listener", "<init>", "()V", false);
        method.visitMethodInsn(
                Opcodes.INVOKEVIRTUAL, EVENT, "register", "(Ljava/lang/Object;)Lnet/fabricmc/fabric/api/event/EventResult;", false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(3, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
