package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.client.ClientBinder;
import dev.unimute.adapt.client.ClientDisposition;
import dev.unimute.adapt.client.ClientEventSurfaces;
import dev.unimute.adapt.client.ClientHook;
import dev.unimute.adapt.client.ClientRegistration;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.ClientScanResult;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import dev.unimute.boot.ClientEventAnchors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 客户端面的两档分流：认不出的面仍是 {@code CLIENT_UNMAPPED} 开放缺口；面认得、依据在
 * （{@link ClientEventSurfaces}）的记录逐条留着，但按上游语义无头宿主下不触发 → 核销、不占缺口；
 * 客户端生命周期三档（{@code ClientLifecycleEvents}）走 {@link ClientHook#LIFECYCLE} 真派发。
 *
 * <p>四向各钉一条：
 * <ol>
 *   <li>网络面（{@code ClientPlayNetworking#registerGlobalReceiver}）→ 一条核销记录（{@code HEADLESS_NOT_TRIGGERED}），
 *       {@code ClientBinder} 不产缺口、进核销清单——记录仍在（不是删债）；</li>
 *   <li>事件字段面（{@code HudRenderCallback.EVENT}）同样核销，依据编号写进理由；</li>
 *   <li>不在表里的客户端面仍是开放缺口（{@code OPEN_GAP} → 一条 {@code CLIENT_UNMAPPED}）——
 *       核销不是放宽判据，认不出的照旧记债；</li>
 *   <li>生命周期面进白名单真派发：绑得上、{@code fireLifecycle} 真调用监听器；白名单外的相位直接抛。</li>
 * </ol>
 *
 * <p>另有一条语料对账：日志里出现过的全部客户端面（静态调用 23 个键 + 事件字段 25 个键）都必须能在表里查到
 * 处置与依据——表漏一个面，它就退回开放缺口，这条会点名是哪一个。
 */
class ClientEventSurfaceSettlementTest {

    private static final String EVENT = "net/fabricmc/fabric/api/event/Event";
    private static final String EVENT_TYPE = "Lnet/fabricmc/fabric/api/event/Event;";
    private static final String LIFECYCLE_CLASS =
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLifecycleEvents";

    @Test
    void networkSurfaceIsRecordedButSettledInsteadOfAnOpenGap() {
        byte[] bytes = clientCallingStatic(
                "net/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking",
                "registerGlobalReceiver",
                "(Lnet/minecraft/class_2960;Lnet/fabricmc/fabric/api/client/networking/v1/ClientPlayNetworking$PlayChannelHandler;)Z");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientInit", bytes));

        List<UnmappedClientDeclaration> unmapped = scan.unmapped();
        assertEquals(1, unmapped.size(), "核销不等于不记：这一条仍要逐条留痕：" + unmapped);
        UnmappedClientDeclaration record = unmapped.get(0);
        assertEquals(ClientRule.HOOK, record.rule(), record.message());
        assertEquals(ClientDisposition.HEADLESS_NOT_TRIGGERED, record.disposition(),
                "网络面按上游语义无头不触发 → 核销档：" + record.message());
        assertTrue(record.settled(), "settled() 必须与处置一致：" + record.message());
        assertTrue(record.shape().contains("ClientPlayNetworking#registerGlobalReceiver"), record.message());
        assertTrue(record.reason().contains("basis=" + ClientEventSurfaces.BASIS_NO_NETWORK),
                "理由必须带依据编号，核销行才可复核：" + record.message());
        assertTrue(record.reason().contains("加载器侧缺口"),
                "措辞仍点明属于哪一族（不是「模组没声明」）：" + record.message());

        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(event -> { }));
        ClientBinder.Applied applied = ClientBinder.bind(
                hooks,
                Map.of("demo", List.of(new ClientScanResult<ClientRegistration>(
                        scan.mapped(), scan.unmapped(), true))));

        assertTrue(applied.gaps().isEmpty(), "核销档不占开放缺口：" + applied.gaps());
        assertTrue(applied.failures().isEmpty(), "核销档更不是拒绝：" + applied.failures());
        assertEquals(1, applied.settled().size(), "核销清单必须把它带到调用方（台账另记一行）：" + applied.settled());
        assertEquals(record.shape(), applied.settled().get(0).shape());
    }

    @Test
    void renderingEventFieldSurfaceIsWrittenOffWithItsBasis() {
        byte[] bytes = clientRegisteringEvent(
                "net/fabricmc/fabric/api/client/rendering/v1/HudRenderCallback", "EVENT");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientUi", bytes));

        List<UnmappedClientDeclaration> unmapped = scan.unmapped();
        assertEquals(1, unmapped.size(), "事件面逐条留痕：" + unmapped);
        UnmappedClientDeclaration record = unmapped.get(0);
        assertEquals(ClientRule.HOOK, record.rule(), record.message());
        assertEquals(ClientDisposition.HEADLESS_NOT_TRIGGERED, record.disposition(), record.message());
        assertTrue(record.shape().contains("HudRenderCallback.EVENT"), record.message());
        assertTrue(record.reason().contains("basis=" + ClientEventSurfaces.BASIS_NO_RENDER_LOOP),
                "依据编号（无渲染循环）必须写进理由：" + record.message());
        assertTrue(record.reason().contains("加载器侧缺口"), record.message());

        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(event -> { }));
        ClientBinder.Applied applied = ClientBinder.bind(
                hooks,
                Map.of("demo", List.of(new ClientScanResult<ClientRegistration>(
                        scan.mapped(), scan.unmapped(), true))));
        assertTrue(applied.gaps().isEmpty(), "已登记依据的渲染事件面不再记开放缺口：" + applied.gaps());
        assertEquals(1, applied.settled().size(), applied.settled().toString());
    }

    @Test
    void anUnregisteredClientSurfaceStaysAnOpenGap() {
        byte[] bytes = clientCallingStatic(
                "net/fabricmc/fabric/api/client/mystery/v1/MysteryApi",
                "registerWidget",
                "(Ljava/lang/Object;)V");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientInit", bytes));

        List<UnmappedClientDeclaration> unmapped = scan.unmapped();
        assertEquals(1, unmapped.size(), "认不出的面照旧逐条记：" + unmapped);
        UnmappedClientDeclaration record = unmapped.get(0);
        assertEquals(ClientRule.HOOK, record.rule(), record.message());
        assertEquals(ClientDisposition.OPEN_GAP, record.disposition(),
                "不在表里的面仍是开放缺口——核销不是放宽判据：" + record.message());
        assertFalse(record.settled(), record.message());
        assertTrue(record.reason().contains("不在白名单里"), record.message());

        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(event -> { }));
        ClientBinder.Applied applied = ClientBinder.bind(
                hooks,
                Map.of("demo", List.of(new ClientScanResult<ClientRegistration>(
                        scan.mapped(), scan.unmapped(), true))));
        assertEquals(1, applied.gaps().size(), "开放缺口照旧产出：认不出的面必须让调用方看见");
        assertEquals("CLIENT_UNMAPPED", applied.gaps().get(0).code(), applied.gaps().get(0).line());
        assertTrue(applied.settled().isEmpty(), "开放缺口不许混进核销清单：" + applied.settled());
    }

    @Test
    void lifecycleRegistrationIsDispatchedForReal() {
        byte[] bytes = clientRegisteringLifecycle("CLIENT_STARTED");

        ClientHookScanner.Scan scan = ClientHookScanner.scan(Map.of("demo/ClientInit", bytes));

        assertTrue(scan.unmapped().isEmpty(), "生命周期面是真派发钩子，不是核销也不是缺口：" + scan.unmapped());
        assertEquals(1, scan.mapped().size(), "认出的生命周期注册要交 ClientRegistration：" + scan.mapped());
        ClientRegistration registration = scan.mapped().get(0);
        assertEquals(ClientHook.LIFECYCLE, registration.hook(), registration.description());
        assertEquals(ClientEventAnchors.CLIENT_STARTED, registration.point(), registration.description());
        assertEquals("demo.ClientInit#onStarted", registration.listener(), registration.description());

        List<String> seen = new ArrayList<>();
        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(event -> seen.add(listener + ":" + event)));
        ClientBinder.Applied applied = ClientBinder.bind(
                hooks,
                Map.of("demo", List.of(new ClientScanResult<ClientRegistration>(
                        scan.mapped(), scan.unmapped(), true))));
        assertTrue(applied.clean(), applied.failures().toString());
        assertTrue(applied.gaps().isEmpty(), applied.gaps().toString());
        assertEquals(1, applied.bound().size(), "生命周期钩子必须真的挂上：" + applied.bound());

        ClientHooks.LifecycleDispatch started = hooks.fireLifecycle(ClientEventAnchors.CLIENT_STARTED, "client-ctx");
        assertEquals(1, started.delivered().size(), "派发必须真的调用监听器：" + started);
        assertTrue(started.clean(), started.failures().toString());
        assertEquals(List.of("demo.ClientInit#onStarted:client-ctx"), seen);

        ClientHooks.LifecycleDispatch stopping = hooks.fireLifecycle(ClientEventAnchors.CLIENT_STOPPING, "x");
        assertTrue(stopping.delivered().isEmpty(), "没登记 CLIENT_STOPPING 的订阅时派发为空是合法的，不是缺口");
        assertTrue(stopping.failures().isEmpty(), stopping.failures().toString());
    }

    @Test
    void anUnknownLifecyclePointIsACallerErrorNotASilentNoOp() {
        ClientHooks hooks = ClientHooks.headless(
                (modId, listener) -> new HostEvents.Resolution.Bound(event -> { }));

        assertThrows(IllegalArgumentException.class, () -> hooks.fireLifecycle("CLIENT_SLEEPING", "x"),
                "白名单外的相位是调用方的编程错误：静默返回空会把「派发写错名」藏成「没有订阅」");
        assertEquals(
                List.of(ClientEventAnchors.CLIENT_STARTED,
                        ClientEventAnchors.CLIENT_STARTING,
                        ClientEventAnchors.CLIENT_STOPPING),
                ClientHook.LIFECYCLE.points(),
                "生命周期的三档锚点只认上游那三个常量名");
    }

    /** 语料对账：日志（tmp/r45o/logs，baea9894c 的 18 件 gaps）里出现过的客户端面逐个都能查到依据。 */
    @Test
    void everyClientSurfaceSeenInTheCorpusHasARecordedBasis() {
        List<String> staticCalls = List.of(
                "net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback#register",
                "net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper#registerKeyBinding",
                "net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin#register",
                "net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin#register",
                "net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking#registerGlobalReceiver",
                "net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking#registerReceiver",
                "net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking#registerGlobalReceiver",
                "net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking#registerReceiver",
                "net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry#register",
                "net.fabricmc.fabric.api.client.render.ColorProviderRegistry$1#register",
                "net.fabricmc.fabric.api.client.render.ColorProviderRegistry$2#register",
                "net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry#register",
                "net.fabricmc.fabric.api.client.rendereregistry.v1.LivingEntityFeatureRendererRegistrationCallback#registerRenderers",
                "net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer#register",
                "net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry#register",
                "net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry#register",
                "net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry#register",
                "net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback#registerShaders",
                "net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback$RegistrationContext#register",
                "net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry#registerModelLayer",
                "net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry#register",
                "net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback#registerRenderers",
                "net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback$RegistrationHelper#register");
        for (String key : staticCalls) {
            int hash = key.indexOf('#');
            String owner = key.substring(0, hash).replace('.', '/');
            String method = key.substring(hash + 1);
            assertTrue(ClientEventSurfaces.staticCall(owner, method).isPresent(),
                    "日志里出现过的静态注册面必须进表（否则退回开放缺口）：" + key);
        }

        List<String> eventFields = List.of(
                "net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents.BLOCK_ENTITY_LOAD",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_LOAD",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_UNLOAD",
                "net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT",
                "net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT",
                "net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents.REGISTER",
                "net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents.UNREGISTER",
                "net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents.INIT",
                "net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT",
                "net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN",
                "net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback.EVENT",
                "net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT",
                "net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback.EVENT",
                "net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT",
                "net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback.EVENT",
                "net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES",
                "net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT",
                "net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.BEFORE_BLOCK_OUTLINE",
                "net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START",
                "net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT",
                "net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.BEFORE_INIT");
        for (String key : eventFields) {
            int dot = key.lastIndexOf('.');
            String owner = key.substring(0, dot).replace('.', '/');
            String field = key.substring(dot + 1);
            assertTrue(ClientEventSurfaces.eventField(owner, field).isPresent(),
                    "日志里出现过的事件字段面必须进表（否则退回开放缺口）：" + key);
        }

        // 生命周期两档（日志里出现过 STARTED / STOPPING）走真派发白名单，不进核销表。
        for (String point : List.of(ClientEventAnchors.CLIENT_STARTED, ClientEventAnchors.CLIENT_STOPPING)) {
            assertTrue(ClientHook.LIFECYCLE.supportsPoint(point), "生命周期相位必须在真派发白名单里：" + point);
            assertTrue(ClientEventSurfaces.eventField(LIFECYCLE_CLASS, point).isEmpty(),
                    "真派发的面不进核销表（两者互斥，否则同一处两个结局）：" + point);
        }

        assertFalse(ClientEventSurfaces.catalog().isEmpty(), "表为空时上面全部循环会空转——这条防它");
        for (ClientEventSurfaces.Surface surface : ClientEventSurfaces.catalog()) {
            assertFalse(surface.basisId().isBlank(), "每个面必须有依据编号：" + surface);
            assertFalse(surface.basis().isBlank(), "每个面必须有依据原文：" + surface);
            assertTrue(surface.basisId().startsWith("headless:"),
                    "依据编号要能一眼看出是「无头不触发」那一类：" + surface);
        }
    }

    // ---- 夹具 ----

    /** 在 {@code init()} 里调一次 {@code <owner>.<name>(<desc>)}。 */
    private static byte[] clientCallingStatic(String owner, String name, String desc) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/ClientInit", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.ACONST_NULL);
        method.visitInsn(Opcodes.ACONST_NULL);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, owner, name, desc, false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 在 {@code init()} 里 {@code GETSTATIC <owner>.<field>} 然后 {@code Event.register(new Listener())}。 */
    private static byte[] clientRegisteringEvent(String owner, String field) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/ClientUi", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, owner, field, EVENT_TYPE);
        method.visitTypeInsn(Opcodes.NEW, "demo/Listener");
        method.visitInsn(Opcodes.DUP);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "demo/Listener", "<init>", "()V", false);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "register", "(Ljava/lang/Object;)V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(3, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 在 {@code init()} 里 {@code ClientLifecycleEvents.<phase>.register(ClientInit::onStarted)}：
     * 方法引用（{@code invokedynamic}，引导实参第二个是回调方法的 {@code Handle}）。
     */
    private static byte[] clientRegisteringLifecycle(String phase) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "demo/ClientInit", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()V", null, null);
        method.visitCode();
        method.visitFieldInsn(Opcodes.GETSTATIC, LIFECYCLE_CLASS, phase, EVENT_TYPE);
        method.visitInvokeDynamicInsn(
                "onStarted",
                "()Lnet/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLifecycleEvents$ClientStarted;",
                new Handle(
                        Opcodes.H_INVOKESTATIC,
                        "java/lang/invoke/LambdaMetafactory",
                        "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                                + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
                        false),
                Type.getMethodType("(Ljava/lang/Object;)V"),
                new Handle(Opcodes.H_INVOKESTATIC, "demo/ClientInit", "onStarted", "(Ljava/lang/Object;)V", false),
                Type.getMethodType("(Ljava/lang/Object;)V"));
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, EVENT, "register", "(Ljava/lang/Object;)V", false);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(2, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
