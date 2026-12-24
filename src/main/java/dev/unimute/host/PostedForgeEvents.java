package dev.unimute.host;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 「我们**真的 post 过**的 Forge 事件类型」表：扫描器判「这条订阅我们派不了」之前，先查这张表。
 *
 * <p><b>为什么需要它</b>：仓里的垫片自己就会投递一大批 Forge 事件
 * （{@code MinecraftForge.EVENT_BUS.post(new …)}，例如 {@code ForgeEventFactory} 里的 tick/render 事件、
 * {@code RegistryBridge#postCommonSetup} 反射投递的 {@code FMLCommonSetupEvent}）。
 * 而订阅扫描器此前只认六条 {@link dev.unimute.adapt.event.EventKind} 投影，
 * 于是**已经在派发的事件**也被记成 {@code EVENT_UNMAPPED} 缺口 —— 记录表朝悲观方向说谎，
 * 玩家会以为这块功能没生效，而实际上收到了。
 *
 * <p><b>每一行必须带投递点</b>（{@code 文件:行}）：没有 post 点的行不许进表。
 * 这是「能指出派发路径的实现方法」这条判据在这张表上的落地形式。
 *
 * <p><b>为什么不往 {@code EventKind} 里加</b>：{@code EventKind} 是**版本无关的规范身份**，
 * 它的字段是 Fabric 常量与匿名类校验用的回调方法名；把 Forge 特有的生命周期/客户端事件塞进去是污染，
 * 不是扩展。所以这张表与 {@code EventKind} 并存：前者回答「我们派不派得了」，后者回答「它在规范面叫什么」。
 *
 * <p><b>表不许漂</b>：{@code PostedForgeEventsDriftTest} 会对着源码扫
 * {@code EVENT_BUS.post(new …)}，表与扫出来的集合必须一致——多一条、少一条都红。
 */
public final class PostedForgeEvents {

    /**
     * 事件类内部名 → 投递点（{@code 文件:行}，用于复核）。
     *
     * <p>只收「仓内真的有 post 调用」的类型；{@code FMLClientSetupEvent} 之类没有 post 点的不在这里，
     * 它们的缺口是真的（要新建投递点，那是另一支）。
     */
    private static final Map<String, String> POSTED = build();

    private PostedForgeEvents() {}

    /** 这条事件的字节码名（{@code net/minecraftforge/...}，斜杠形态）是否真的被我们投递过。 */
    public static boolean isPosted(String internalName) {
        return POSTED.containsKey(internalName);
    }

    /** 投递点（{@code 文件:行}）；没投递过返回空串。 */
    public static String siteOf(String internalName) {
        return POSTED.getOrDefault(internalName, "");
    }

    /** 整张表（不可变，按事件名排序后的插入序）。 */
    public static Map<String, String> posted() {
        return POSTED;
    }

    /**
     * 垫片里有 {@code post(...)}、但**宿主在整棵树上没有调用点**的事件：我们不代投递这两类。
     *
     * <h2>为什么它们必须离开上面那张表</h2>
     *
     * <p>「表里有、post 调用也在」不等于「跑得起来」：投递点写在 {@code ForgeHooks#onLivingTick} 这类方法里，
     * 而没有原版注入点去调它时，它在整棵树上**零调用方**。把它留在表里，订阅扫描就会打一行
     * {@code EVENT_DISPATCHED_BY_SHIM} 然后放行：玩家看到「已派发」，实际永远收不到。
     * **「投递点存在」与「投递点可达」是两个判据**，此前只查了前一个。
     *
     * <p>所以这些条目从「已投递」表移到这张「我们不代投递」表：订阅它们的模组会拿到一条
     * {@code EVENT_UNMAPPED} 缺口（模组没写错，是我们没接上），而不是一句假的「已派发」。
     * 要接上它们需要原版注入点，那是另一支——{@code LivingTickEvent} 已经接了
     * （{@code host/builtin/LivingTickHook} 注入 {@code LivingEntity#tick} 的 HEAD），所以它回到了上面那张表；
     * 剩下的两条还需要玩家实体重建与实体追踪广播的注入点。
     *
     * <p>{@code PostedForgeEventsCallerTest} 双向钉住：表内每一行的投递方法必须有调用方；
     * 本表里每一条必须**仍然**没有调用方——哪天接上了，这条就会红，提示把它移回上面那张表。
     */
    private static final Map<String, String> NOT_POSTED = buildNotPosted();

    /** 「我们不代投递」的清单：事件内部名 → 为什么（人读的一句话）。 */
    public static Map<String, String> notPostedByUs() {
        return NOT_POSTED;
    }

    private static Map<String, String> buildNotPosted() {
        Map<String, String> table = new LinkedHashMap<>();
        table.put(
                "net/minecraftforge/event/entity/player/PlayerEvent$SaveToFile",
                "投递点 ForgeEventFactory.firePlayerSavingEvent 全仓零调用方：接上它需要原版玩家存档写入的注入点，加载器还没有");
        return Collections.unmodifiableMap(table);
    }

    private static Map<String, String> build() {
        Map<String, String> table = new LinkedHashMap<>();
        // 行号必须跟着 ForgeEventFactory 的成员走：`PostedForgeEventsCallerTest` 用「file:line 上方最近的
        // static 方法名」反查投递方法。ForgeEventFactory 里 `readMember` 加长（0d350d5b3 / 21d154265）后，
        // 它之前的所有行号整体后移 → 下面这批投递点全部指向了别的 static 方法（判据报「找不到调用方」）。
        // 这一批行号已按当前 ForgeEventFactory 的 `post(new …)` 行重算；**再改 ForgeEventFactory 的成员行号时，
        // 同一笔里必须重算这里。**
        // tick / render tick：客户端主循环每次 tick 由 ForgeEventFactory 投递。
        table.put("net/minecraftforge/event/TickEvent$ClientTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1059");
        // 生物每 tick：投递点在 ForgeHooks#onLivingTick，**调用方**是宿主自建的注入源
        // `host/builtin/LivingTickHook`（`LivingEntity#tick` 的 HEAD，取消即跳过整个 tick）。
        // 加这一行的前提是那个调用方真的存在——`PostedForgeEventsCallerTest` 会去源码里找它。
        table.put("net/minecraftforge/event/entity/living/LivingEvent$LivingTickEvent",
                "src/main/java/net/minecraftforge/common/ForgeHooks.java:226");
        // 通用初始化阶段：落地之后由 RegistryBridge 按模组各投一次（反射，所以 grep 不到 post(new …) 的形态）。
        table.put("net/minecraftforge/fml/event/lifecycle/FMLCommonSetupEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java:975");
        // 实体属性注册：模组在这里把 AttributeSupplier 交给宿主（反射构造，同样 grep 不到 post(new …)）。
        // 投递点是 RegistryBridge#postEntityAttributeCreation，写回原版 DefaultAttributes 的整表替换也写在它旁边。
        table.put("net/minecraftforge/event/entity/EntityAttributeCreationEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java:1275");
        // 下面五条原来都在「有 post 调用、零调用方」那一栏里：钩子接上之后它们才第一次真的可达。
        // 投递点写 post 所在行（调用方由 PostedForgeEventsCallerTest 反查，钩子文件见各行括注）。
        table.put("net/minecraftforge/event/TickEvent$ServerTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1067"); // host/builtin/ServerTickHook
        table.put("net/minecraftforge/event/TickEvent$LevelTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1047"); // ClientLevelTickHook + ServerLevelTickHook
        table.put("net/minecraftforge/event/TickEvent$PlayerTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1039"); // host/builtin/PlayerTickHook
        table.put("net/minecraftforge/event/TickEvent$RenderTickEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1031"); // host/builtin/RenderTickHook
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1005"); // host/builtin/PlayerLoggedInHook
        // 玩家重生复制：投递点 ForgeEventFactory#onPlayerClone，调用方 `host/builtin/PlayerCloneHook`
        // （`ServerPlayer#restoreFrom` 的 RETURN——与上游补丁同位置：持久化数据复制完之后才发）。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$Clone",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:626"); // host/builtin/PlayerCloneHook
        // 玩家起床：投递点 ForgeEventFactory#onPlayerWakeup，调用方 `host/builtin/PlayerWakeUpHook`
        // （`Player#stopSleepInBed` 的 HEAD——与上游补丁同一位置：起身动作开始之前）。
        table.put("net/minecraftforge/event/entity/player/PlayerWakeUpEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:613"); // host/builtin/PlayerWakeUpHook
        // 跨维度：投递点 ForgeEventFactory#firePlayerChangedDimensionEvent，调用方
        // `host/builtin/PlayerChangedDimensionHook`（`ServerPlayer#teleportTo` 里玩家列表更新之后）。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$PlayerChangedDimensionEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1001"); // host/builtin/PlayerChangedDimensionHook
        // 区块 ticket 等级变化：投递点 ForgeEventFactory#fireChunkTicketLevelUpdated，调用方
        // `host/builtin/ChunkTicketLevelHook`（`ChunkMap#updateChunkScheduling` 的 putfield `ChunkMap#modified` 之后）。
        table.put("net/minecraftforge/event/level/ChunkTicketLevelUpdatedEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:866"); // host/builtin/ChunkTicketLevelHook
        // 实体进入视野：投递点 ForgeEventFactory#onStartEntityTracking，调用方 `host/builtin/StartEntityTrackingHook`
        // （`Entity#startSeenByPlayer` 的 RETURN，即上游 `ServerEntity#addPairing` 调的那一步）。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$StartTracking",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:384"); // host/builtin/StartEntityTrackingHook
        // 实体停止被追踪：投递点 ForgeEventFactory#onStopEntityTracking，调用方 `host/builtin/StopEntityTrackingHook`
        // （`Entity#stopSeenByPlayer` 的 RETURN，即上游 `ServerEntity#removePairing` 调的第一步）。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$StopTracking",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:388"); // host/builtin/StopEntityTrackingHook
        // 断线：投递点 ForgeEventFactory#firePlayerLoggedOut，调用方 `host/builtin/PlayerLoggedOutHook`
        // （`PlayerList#remove` 的 HEAD——上游也是把这次投递放在该方法第一条语句上）。
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedOutEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java:1009"); // host/builtin/PlayerLoggedOutHook
        return Collections.unmodifiableMap(table);
    }
}
