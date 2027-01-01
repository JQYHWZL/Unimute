package dev.unimute.adapt.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 已登记的 Fabric 客户端事件面 / 注册面清单：每一个面给出**处置**与**书面依据**。
 *
 * <p><b>为什么要有这张表</b>：{@code ClientHookScanner} 此前只认两个白名单面
 * （{@code ClientTickEvents} / {@code ResourceManagerHelper}），其余所有
 * {@code net.fabricmc.fabric.api.client.**} 上的注册一律落 {@code CLIENT_UNMAPPED}——
 * 其中绝大多数不是「我们没做到」，而是上游语义下**无头宿主里本来就不会被调用**的面：
 *
 * <ul>
 *   <li>渲染 / 屏幕 / HUD / 粒子 / 着色器 / 模型 / tooltip：只在客户端的绘制与模型管线里被调用，
 *       无头宿主没有窗口、没有渲染循环（{@code ClientHooks#headless()=true}）；</li>
 *   <li>网络（{@code ClientPlayNetworking} / {@code ClientLoginNetworking} / 连接事件）：只在登录、
 *       建立连接、收包时触发，无头宿主不建立连接；</li>
 *   <li>客户端世界 / 区块 / 实体 / 方块实体：只在客户端 world 装载这些对象时触发，无头宿主没有世界；</li>
 *   <li>客户端命令注册：只在客户端构建命令分发器时触发，无头宿主没有客户端命令源；</li>
 *   <li>聊天/消息接收：只在收到消息时触发，无头宿主没有聊天；</li>
 *   <li>按键绑定注册：注册调用由 fabric-api 的 {@code KeyBindingHelper} 原生执行，无头宿主没有按键界面。</li>
 * </ul>
 *
 * <p>把它们继续记成 {@code CLIENT_UNMAPPED} 会让「我们欠的适配」与「上游在无头下就不触发」混成一个数，
 * 报表说不清哪些是债、哪些是事实。反过来，把它们静默丢掉是另一种错——所以每一条仍然逐条产出
 * {@link UnmappedClientDeclaration}（形态、位置、依据都在），只是处置写成
 * {@link ClientDisposition#HEADLESS_NOT_TRIGGERED}：{@code ClientBinder} 不再把它折成开放缺口，
 * 台账另记一行核销（{@code CLIENT_SURFACE_WRITTEN_OFF}），依据就是本表的 {@code basisId} + {@code basis}。
 *
 * <p><b>不在表里的面仍是开放缺口</b>（{@link ClientDisposition#OPEN_GAP}）：{@code ClientHookScanner}
 * 对它们保留原来的 {@code CLIENT_UNMAPPED} 文案与产出点。新面要进表，必须同时写清 {@code basis}
 * ——「为什么按上游语义在无头宿主下不触发」，写不出依据就不进表。
 *
 * <p><b>真派发而不进本表的面</b>：{@code ClientTickEvents}（{@code ClientHook.TICK}）、
 * {@code ResourceManagerHelper}（{@code ClientHook.RESOURCE_RELOAD}），以及
 * {@code ClientLifecycleEvents} 的 {@code CLIENT_STARTING / CLIENT_STARTED / CLIENT_STOPPING}
 * （{@code ClientHook.LIFECYCLE}，无头宿主同样有这条相位序列，按上游语义真触发）。
 */
public final class ClientEventSurfaces {

    /** 表的键形态：静态注册调用（{@code owner#member}）还是事件字段（{@code owner.FIELD} 之后 {@code Event#register}）。 */
    public enum Trigger {
        /** {@code <owner>#<member>(...)} 的静态调用（含 {@code owner$Inner#register}）。 */
        STATIC_CALL,
        /** {@code GETSTATIC <owner>.<FIELD>} 之后调用 {@code Event#register}。 */
        EVENT_FIELD
    }

    /**
     * 一个已登记的面。
     *
     * @param trigger 键形态
     * @param owner   类二进制名（{@code .} 分隔）；静态调用按「本类或它的内部类（{@code $...}）」匹配
     * @param member  静态调用的方法名，或事件字段名
     * @param basisId 依据编号（机器可读，进核销行）
     * @param basis   依据原文（人读，进理由）
     */
    public record Surface(Trigger trigger, String owner, String member, String basisId, String basis) {}

    // ---- 依据编号（机器可读） ----

    public static final String BASIS_NO_RENDER_LOOP = "headless:no-render-loop";
    public static final String BASIS_NO_SCREEN = "headless:no-screen";
    public static final String BASIS_NO_NETWORK = "headless:no-network";
    public static final String BASIS_NO_WORLD = "headless:no-client-world";
    public static final String BASIS_NO_COMMAND_SOURCE = "headless:no-client-command-source";
    public static final String BASIS_NO_CHAT = "headless:no-chat";
    public static final String BASIS_NO_UI_CONSUMER = "headless:no-ui-consumer";

    // ---- 依据原文（人读） ----

    private static final String NO_RENDER_LOOP =
            "无头宿主没有窗口与渲染循环（ClientHooks.headless()=true）：上游只在客户端绘制/模型加载管线里调用这一面，"
                    + "注册表登记得上但没有消费方";
    private static final String NO_SCREEN =
            "无头宿主不打开任何 Screen：上游 ScreenEvents 只在 Screen 初始化/渲染/跳动时触发";
    private static final String NO_NETWORK =
            "无头宿主不登录、不建立网络连接、不接收数据包：上游只在登录握手/建立连接/收包/断线时触发这一面";
    private static final String NO_WORLD =
            "无头宿主不创建客户端世界（ClientLevel）：上游只在客户端 world 装载区块/实体/方块实体时触发这一面";
    private static final String NO_COMMAND_SOURCE =
            "无头宿主没有客户端命令源与客户端命令分发器：上游只在客户端构建命令树（建连后/本地命令）时触发这一面";
    private static final String NO_CHAT =
            "无头宿主不接收聊天/系统消息：上游 ClientReceiveMessageEvents 只在收到消息时触发";
    private static final String NO_UI_CONSUMER =
            "注册调用本身由 fabric-api 的 KeyBindingHelper 原生执行（与上游同形）；无头宿主没有按键界面与按键事件消费方，"
                    + "注册结果不会被读取";

    private static final String RENDERING = "net.fabricmc.fabric.api.client.rendering.v1";
    private static final String OLD_RENDERING = "net.fabricmc.fabric.api.client.rendereregistry.v1";
    private static final String RENDER = "net.fabricmc.fabric.api.client.render";
    private static final String LIFECYCLE = "net.fabricmc.fabric.api.client.event.lifecycle.v1";
    private static final String NETWORKING = "net.fabricmc.fabric.api.client.networking.v1";
    private static final String SCREEN = "net.fabricmc.fabric.api.client.screen.v1";
    private static final String PARTICLE = "net.fabricmc.fabric.api.client.particle.v1";
    private static final String MODEL = "net.fabricmc.fabric.api.client.model.loading.v1";
    private static final String COMMAND = "net.fabricmc.fabric.api.client.command.v2";
    private static final String MESSAGE = "net.fabricmc.fabric.api.client.message.v1";
    private static final String ITEM = "net.fabricmc.fabric.api.client.item.v1";
    private static final String KEYBINDING = "net.fabricmc.fabric.api.client.keybinding.v1";

    private static final List<Surface> SURFACES = build();

    private ClientEventSurfaces() {}

    /** 全部已登记的面（顺序固定：按 trigger、owner、member 排序）。 */
    public static List<Surface> catalog() {
        return SURFACES;
    }

    /** 静态注册调用（{@code ownerInternalName#methodName}）的归属；不属于已登记面时返回空（仍是开放缺口）。 */
    public static Optional<Surface> staticCall(String ownerInternalName, String methodName) {
        String owner = ownerInternalName.replace('/', '.');
        for (Surface surface : SURFACES) {
            if (surface.trigger() != Trigger.STATIC_CALL || !surface.member().equals(methodName)) {
                continue;
            }
            if (owner.equals(surface.owner())) {
                return Optional.of(surface);
            }
            if (owner.startsWith(surface.owner()) && owner.charAt(surface.owner().length()) == '$') {
                return Optional.of(surface);
            }
        }
        return Optional.empty();
    }

    /** 事件字段注册（{@code GETSTATIC owner.FIELD} 后 {@code Event#register}）的归属；不属于已登记面时返回空。 */
    public static Optional<Surface> eventField(String ownerInternalName, String fieldName) {
        String key = ownerInternalName.replace('/', '.') + "." + fieldName;
        for (Surface surface : SURFACES) {
            if (surface.trigger() == Trigger.EVENT_FIELD
                    && (surface.owner() + "." + surface.member()).equals(key)) {
                return Optional.of(surface);
            }
        }
        return Optional.empty();
    }

    private static List<Surface> build() {
        List<Surface> list = new ArrayList<>();
        // ---- 网络：没有连接就不触发 ----
        for (String method : List.of("registerGlobalReceiver", "registerReceiver")) {
            list.add(new Surface(Trigger.STATIC_CALL, NETWORKING + ".ClientPlayNetworking", method,
                    BASIS_NO_NETWORK, NO_NETWORK));
            list.add(new Surface(Trigger.STATIC_CALL, NETWORKING + ".ClientLoginNetworking", method,
                    BASIS_NO_NETWORK, NO_NETWORK));
        }
        for (String field : List.of("REGISTER", "UNREGISTER")) {
            list.add(new Surface(Trigger.EVENT_FIELD, NETWORKING + ".C2SPlayChannelEvents", field,
                    BASIS_NO_NETWORK, NO_NETWORK));
        }
        for (String field : List.of("JOIN", "DISCONNECT")) {
            list.add(new Surface(Trigger.EVENT_FIELD, NETWORKING + ".ClientPlayConnectionEvents", field,
                    BASIS_NO_NETWORK, NO_NETWORK));
        }
        for (String field : List.of("INIT")) {
            list.add(new Surface(Trigger.EVENT_FIELD, NETWORKING + ".ClientLoginConnectionEvents", field,
                    BASIS_NO_NETWORK, NO_NETWORK));
        }

        // ---- 渲染 / HUD / 粒子 / 着色器 / 模型 / tooltip：没有渲染循环 ----
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".LivingEntityFeatureRendererRegistrationCallback",
                "registerRenderers", BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, OLD_RENDERING + ".LivingEntityFeatureRendererRegistrationCallback",
                "registerRenderers", BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        for (String owner : List.of(
                RENDERING + ".LivingEntityFeatureRendererRegistrationCallback",
                RENDERING + ".LivingEntityFeatureRendererRegistrationCallback$RegistrationHelper",
                RENDERING + ".ColorProviderRegistry",
                OLD_RENDERING + ".ColorProviderRegistry",
                RENDER + ".ColorProviderRegistry",
                RENDER + ".ColorProviderRegistry$1",
                RENDER + ".ColorProviderRegistry$2")) {
            list.add(new Surface(Trigger.STATIC_CALL, owner, "register", BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        }
        list.add(new Surface(Trigger.STATIC_CALL, RENDER + ".fluid.v1.FluidRenderHandlerRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".CoreShaderRegistrationCallback", "EVENT",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".LivingEntityFeatureRendererRegistrationCallback",
                "EVENT", BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, OLD_RENDERING + ".LivingEntityFeatureRendererRegistrationCallback",
                "EVENT", BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".CoreShaderRegistrationCallback", "registerShaders",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL,
                RENDERING + ".CoreShaderRegistrationCallback$RegistrationContext", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".EntityRendererRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".BlockEntityRendererRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, OLD_RENDERING + ".BlockEntityRendererRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".EntityModelLayerRegistry", "registerModelLayer",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".HudRenderCallback", "EVENT",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".InvalidateRenderStateCallback", "EVENT",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        for (String field : List.of("START", "END", "AFTER_ENTITIES", "AFTER_TRANSLUCENT", "BEFORE_BLOCK_OUTLINE")) {
            list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".WorldRenderEvents", field,
                    BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        }
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".BuiltinItemRendererRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, RENDERING + ".ArmorRenderer", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, RENDERING + ".TooltipComponentCallback", "EVENT",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.EVENT_FIELD, ITEM + ".ItemTooltipCallback", "EVENT",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, PARTICLE + ".ParticleFactoryRegistry", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, MODEL + ".PreparableModelLoadingPlugin", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));
        list.add(new Surface(Trigger.STATIC_CALL, MODEL + ".ModelLoadingPlugin", "register",
                BASIS_NO_RENDER_LOOP, NO_RENDER_LOOP));

        // ---- 屏幕 ----
        for (String field : List.of("AFTER_INIT", "BEFORE_INIT", "AFTER_RENDER", "BEFORE_RENDER",
                "AFTER_TICK", "BEFORE_TICK", "REMOVE")) {
            list.add(new Surface(Trigger.EVENT_FIELD, SCREEN + ".ScreenEvents", field,
                    BASIS_NO_SCREEN, NO_SCREEN));
        }

        // ---- 客户端世界 / 区块 / 实体 / 方块实体 ----
        for (String field : List.of("CHUNK_LOAD", "CHUNK_UNLOAD")) {
            list.add(new Surface(Trigger.EVENT_FIELD, LIFECYCLE + ".ClientChunkEvents", field,
                    BASIS_NO_WORLD, NO_WORLD));
        }
        for (String field : List.of("ENTITY_LOAD", "ENTITY_UNLOAD")) {
            list.add(new Surface(Trigger.EVENT_FIELD, LIFECYCLE + ".ClientEntityEvents", field,
                    BASIS_NO_WORLD, NO_WORLD));
        }
        for (String field : List.of("BLOCK_ENTITY_LOAD", "BLOCK_ENTITY_UNLOAD")) {
            list.add(new Surface(Trigger.EVENT_FIELD, LIFECYCLE + ".ClientBlockEntityEvents", field,
                    BASIS_NO_WORLD, NO_WORLD));
        }

        // ---- 客户端命令注册 ----
        list.add(new Surface(Trigger.EVENT_FIELD, COMMAND + ".ClientCommandRegistrationCallback", "EVENT",
                BASIS_NO_COMMAND_SOURCE, NO_COMMAND_SOURCE));
        list.add(new Surface(Trigger.STATIC_CALL, COMMAND + ".ClientCommandRegistrationCallback", "register",
                BASIS_NO_COMMAND_SOURCE, NO_COMMAND_SOURCE));

        // ---- 聊天/消息 ----
        for (String field : List.of("ALLOW_CHAT", "ALLOW_GAME", "MODIFY_CHAT", "MODIFY_GAME")) {
            list.add(new Surface(Trigger.EVENT_FIELD, MESSAGE + ".ClientReceiveMessageEvents", field,
                    BASIS_NO_CHAT, NO_CHAT));
        }

        // ---- 按键绑定 ----
        list.add(new Surface(Trigger.STATIC_CALL, KEYBINDING + ".KeyBindingHelper", "registerKeyBinding",
                BASIS_NO_UI_CONSUMER, NO_UI_CONSUMER));

        list.sort(java.util.Comparator.comparing((Surface surface) -> surface.trigger().ordinal())
                .thenComparing(Surface::owner)
                .thenComparing(Surface::member));
        return List.copyOf(list);
    }
}
