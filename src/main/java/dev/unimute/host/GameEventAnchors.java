package dev.unimute.host;

import dev.unimute.versions.Versions;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 游戏内事件的「锚点记录表」：每一条 Forge 游戏事件**挂在哪一个原版成员上**，以及**挂不上的那批缺什么**。
 *
 * <h2>为什么要有这张表</h2>
 *
 * <p>订阅扫描器对「我们派不了的事件」只打得出一句通用理由（{@code EVENT_UNMAPPED}：「两张投递表里都没有它」）。
 * 那句话对读者没有信息量：它分不清「这个事件上游是原版某个方法里发的，我们还没接」与「这个事件根本没有原版锚点，
 * 我们现在接不了」。前一种是排期问题，后一种是能力边界——混在一句话里，两种都会被读成「加载器懒」。
 *
 * <p>所以这张表做两件事：
 *
 * <ol>
 *   <li><b>可注入的那批</b>：{@link Kind#INJECTABLE} 的行给出原版类#成员与描述符的**人类可读键**
 *       （{@link GameAnchors.Key}），是 hook 的判据来源。中转名不写在这里——它由 {@link GameAnchors}
 *       按目标版本从符号表解析，见 {@link Anchor#target(String)}。
 *       一行能不能进这张表，判据是「{@code javap -p -s} 在那个类上点得出这个成员与描述符」。</li>
 *   <li><b>挂不上的那批</b>：{@link Kind#UNANCHORABLE} 的行必须写出**缺哪个锚点**与**为什么缺**
 *       （上游把这条事件埋在条件分支里 / 要用返回值替换原版的分支 / 要读原版私有字段）。
 *       这些行由 {@link #gapReason} 交给订阅扫描器，于是缺口行从「没承载」变成「缺 X，理由是 Y」。</li>
 * </ol>
 *
 * <p><b>这张表不许当补丁用</b>：往 {@link Kind#INJECTABLE} 加行不产生任何投递——投递点在
 * {@code host/builtin} 的钩子里，由 {@link DispatchSites} 逐行钉「证据在 / 调用在 / 方法在」。
 * 表里多一行而钩子没写，{@code GameEventAnchorLedgerTest} 会红。
 *
 * <p><b>锚点证据怎么来的（可复算）</b>：对 {@code forge-1.20.1-47.4.28-client.jar} 做两跳普查——
 * 一跳找「原版类里直接 {@code new 事件}」的点，二跳找「原版类调 {@code ForgeEventFactory}/{@code ForgeHooks}、
 * 投递发生在那个方法里」的点；成员与描述符再用 {@code javap -p -s} 在那个类的 intermediary 名上复核。
 */
public final class GameEventAnchors {

    /** 一条事件在原版侧的处境。 */
    public enum Kind {
        /** 原版某个成员上有一个可用落点，钩子写出来就能接（已接的见 {@link DispatchSites}）。 */
        INJECTABLE,
        /** 只能靠 tick 轮询近似：原版的触发埋在条件分支里，HEAD/RETURN 取不到那一刻。 */
        TICK_POLL,
        /** 确实挂不上：要用返回值替换原版分支，或要读原版私有状态。 */
        UNANCHORABLE
    }

    /**
     * 一条锚点事实。
     *
     * <p>落点存的是 {@link GameAnchors.Key}（mojmap 的名字），不是中转名：中转名属于**某一版**，
     * 而这张表跨版本。要中转名就问 {@link #target()} / {@link #target(String)}，由版本符号表解析出来。
     *
     * @param event       事件类的内部名（与缺口行里印的同一个键）
     * @param kind        处境
     * @param anchor      原版落点的人类可读键（{@code 类#成员(描述符)}，mojmap）
     * @param reason      为什么是这个处境/为什么挂不上（人读的一句话，进缺口行）
     */
    public record Anchor(String event, Kind kind, GameAnchors.Key anchor, String reason) {
        public Anchor {
            if (event == null || !event.startsWith("net/minecraftforge/")) {
                throw new IllegalArgumentException("锚点台账只收 Forge 自有事件：" + event
                        + "（模组自有事件由发起方 post，不由加载器挂锚点）");
            }
            if (kind == null || anchor == null || reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("锚点台账的每一行都必须写出处境、落点与理由：" + event);
            }
        }

        /** 身份版本（{@link Versions#minecraft()}）下的落点原文：{@code 类#成员(描述符)} 的中转形态。 */
        public String target() {
            return target(Versions.minecraft());
        }

        /**
         * 指定版本下的落点原文。
         *
         * @throws IllegalStateException 该版本上解析不出来（带码，已记门面缺口）——
         *                               「这一版没接上」不许被读成「原版没有这个锚点」
         */
        public String target(String version) {
            return GameAnchors.require(version, anchor).text();
        }
    }

    private static final Map<String, Anchor> ROWS = build();

    private GameEventAnchors() {
    }

    /** 这条事件在我们台账里的处境；不在表里时为空（= 还没逐条裁定，不是「能接」）。 */
    public static Optional<Anchor> of(String eventInternalName) {
        return Optional.ofNullable(ROWS.get(eventInternalName));
    }

    /** 整张表（不可变，按事件名排序）。 */
    public static Map<String, Anchor> rows() {
        return ROWS;
    }

    /**
     * 挂不上/只能轮询的事件给一句「缺什么」，进 {@code EVENT_UNMAPPED} 的 detail。
     *
     * <p>可注入的事件**不走这里**：它们的订阅者会因为 {@link DispatchSites} 命中而根本不进缺口。
     * 若某个可注入事件仍然出现在缺口行里，说明钩子没装上——那种情况保持通用理由，别用这张表把它盖住。
     */
    public static Optional<String> gapReason(String eventInternalName) {
        return of(eventInternalName)
                .filter(anchor -> anchor.kind() != Kind.INJECTABLE)
                .map(anchor -> "锚点台账：" + anchor.kind() + " target=" + anchor.anchor().display()
                        + " —— " + anchor.reason());
    }

    private static Map<String, Anchor> build() {
        Map<String, Anchor> table = new LinkedHashMap<>();

        // ---------------------------------------------------------------- 可注入（已接，投递点见 DispatchSites）
        // 落点写人类可读的 mojmap 键；中转名（class_/method_）由 {GameAnchors} 按目标版本解析，
        // 于是换版本时这里一行都不用改，解析不出来会带码进「本次放弃了什么」。
        injectable(table, "net/minecraftforge/client/event/InputEvent$Key",
                GameAnchors.KEY_PRESS, "KeyboardHandler#keyPress 的 HEAD，每次按键都会经过");
        injectable(table, "net/minecraftforge/event/entity/EntityJoinLevelEvent",
                GameAnchors.ENTITY_JOIN_LEVEL, "客户端与服务端的实体入世界都落在这个方法上");
        injectable(table, "net/minecraftforge/event/entity/player/ItemTooltipEvent",
                GameAnchors.ITEM_TOOLTIP, "提示行在 RETURN 处可取到原版那张可变表");
        injectable(table, "net/minecraftforge/event/entity/living/LivingAttackEvent",
                GameAnchors.LIVING_ATTACK, "LivingEntity#hurt 的 HEAD，取消即这次攻击不结算");
        // 关卡卸载：Minecraft#setLevel 一进来就为旧关卡发 Unload（上游 47.4.28 同一位置）。
        // 配对的 LevelEvent$Load 落点在 ClientLevel 构造器 RETURN——构造器不是「成员方法」，
        // 本台账的可执行判据（getDeclaredMethod）点不到它，因此只在 DispatchSites 与 hook javadoc 里取证。
        injectable(table, "net/minecraftforge/event/level/LevelEvent$Unload",
                GameAnchors.LEVEL_UNLOAD,
                "Minecraft#setLevel 的 HEAD，此时当前关卡仍是即将被替换的旧关卡"
                        + "；同族的 Minecraft#clearLevel(Screen) HEAD 也为旧关卡发一次——"
                        + "两处由 LevelUnloadHook 各注入一次，只接一处则「退出世界回标题」收不到 Unload");

        // ---------------------------------------------------------------- 只能 tick 轮询 / 挂不上
        // 这一档的行全部由锚点普查的读数生成（`docs/anchors/game-event-anchors.md` 有逐条出处），
        // 判据是「原版侧点得出/点不出那个成员」。**不许凭印象写**：两条凭印象写的行
        // （`PlayerEvent$HarvestCheck` 的 `Player#harvestBlock`、`LevelEvent$Unload` 的
        // `Minecraft#clearLevel(int)`）在 `javap` 上都是空的，已按「查不到 ≠ 不存在，但也不能当依据」删掉重来。
        injectable(table, "net/minecraftforge/client/event/ClientChatEvent",
                GameAnchors.ANCHOR_CLIENTCHATHOOK, "原版落点 net.minecraft.class_634#method_45729");
        injectable(table, "net/minecraftforge/client/event/ContainerScreenEvent$Render$Background",
                GameAnchors.ANCHOR_CONTAINERSCREENBGHOOK, "原版落点 net.minecraft.class_437#method_25394");
        injectable(table, "net/minecraftforge/client/event/ContainerScreenEvent$Render$Foreground",
                GameAnchors.ANCHOR_CONTAINERSCREENFGHOOK, "原版落点 net.minecraft.class_437#method_25394");
        injectable(table, "net/minecraftforge/client/event/InputEvent$MouseButton$Pre",
                GameAnchors.ANCHOR_INPUTMOUSEBUTTONPREHOOK, "原版落点 net.minecraft.class_312#method_1601");
        injectable(table, "net/minecraftforge/client/event/InputEvent$MouseButton$Post",
                GameAnchors.ANCHOR_INPUTMOUSEBUTTONPOSTHOOK, "原版落点 net.minecraft.class_312#method_1601");
        injectable(table, "net/minecraftforge/client/event/ModelEvent$ModifyBakingResult",
                GameAnchors.ANCHOR_MODIFYBAKINGRESULTHOOK, "原版落点 net.minecraft.class_1092#method_45883");
        injectable(table, "net/minecraftforge/client/event/RegisterColorHandlersEvent$Block",
                GameAnchors.ANCHOR_COLORBLOCKHOOK, "原版落点 net.minecraft.class_324#method_1689");
        injectable(table, "net/minecraftforge/client/event/RegisterColorHandlersEvent$Item",
                GameAnchors.ANCHOR_COLORITEMHOOK, "原版落点 net.minecraft.class_325#method_1706");
        injectable(table, "net/minecraftforge/client/event/RenderLivingEvent$Pre",
                GameAnchors.ANCHOR_RENDERLIVINGPREHOOK, "原版落点 net.minecraft.class_922#method_4054");
        injectable(table, "net/minecraftforge/client/event/RenderLivingEvent$Post",
                GameAnchors.ANCHOR_RENDERLIVINGPOSTHOOK, "原版落点 net.minecraft.class_922#method_4054");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Pre",
                GameAnchors.ANCHOR_SCREENCHARPREHOOK, "原版落点 net.minecraft.class_309#method_1473");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Post",
                GameAnchors.ANCHOR_SCREENCHARPOSTHOOK, "原版落点 net.minecraft.class_309#method_1473");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$KeyPressed$Pre",
                GameAnchors.ANCHOR_SCREENKEYPREHOOK, "原版落点 net.minecraft.class_309#method_1454");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$KeyPressed$Post",
                GameAnchors.ANCHOR_SCREENKEYPOSTHOOK, "原版落点 net.minecraft.class_309#method_1454");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$KeyReleased$Pre",
                GameAnchors.ANCHOR_SCREENKEYRELPREHOOK, "原版落点 net.minecraft.class_309#method_1454");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$KeyReleased$Post",
                GameAnchors.ANCHOR_SCREENKEYRELPOSTHOOK, "原版落点 net.minecraft.class_309#method_1454");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre",
                GameAnchors.ANCHOR_SCREENMOUSEPRESSEDPREHOOK, "原版落点 net.minecraft.class_312#method_1611");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Post",
                GameAnchors.ANCHOR_SCREENMOUSEPRESSEDPOSTHOOK, "原版落点 net.minecraft.class_312#method_1611");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre",
                GameAnchors.ANCHOR_SCREENMOUSERELEASEDPREHOOK, "原版落点 net.minecraft.class_312#method_1605");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Post",
                GameAnchors.ANCHOR_SCREENMOUSERELEASEDPOSTHOOK, "原版落点 net.minecraft.class_312#method_1605");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$Render$Pre",
                GameAnchors.ANCHOR_SCREENRENDERPREHOOK, "原版落点 net.minecraft.class_437#method_25394");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$Render$Post",
                GameAnchors.ANCHOR_SCREENRENDERPOSTHOOK, "原版落点 net.minecraft.class_437#method_25394");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$Init$Pre",
                GameAnchors.ANCHOR_SCREENINITPREHOOK, "原版落点 net.minecraft.class_437#method_25423");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$Init$Post",
                GameAnchors.ANCHOR_SCREENINITPOSTHOOK, "原版落点 net.minecraft.class_437#method_25423");
        injectable(table, "net/minecraftforge/client/event/ScreenEvent$Opening",
                GameAnchors.ANCHOR_SCREENOPENINGHOOK, "原版落点 net.minecraft.class_310#method_1507");
        injectable(table, "net/minecraftforge/client/event/TextureStitchEvent$Post",
                GameAnchors.ANCHOR_TEXTURESTITCHPOSTHOOK, "原版落点 net.minecraft.class_1059#method_45848");
        injectable(table, "net/minecraftforge/client/event/sound/PlaySoundEvent",
                GameAnchors.ANCHOR_PLAYSOUNDHOOK, "原版落点 net.minecraft.class_1140#method_4854");
        injectable(table, "net/minecraftforge/event/CommandEvent",
                GameAnchors.ANCHOR_COMMANDEVENTHOOK, "原版落点 net.minecraft.class_2170#method_9249");
        injectable(table, "net/minecraftforge/event/OnDatapackSyncEvent",
                GameAnchors.ANCHOR_DATAPACKSYNCHOOK, "原版落点 net.minecraft.class_3324#method_14570");
        injectable(table, "net/minecraftforge/event/entity/living/EnderManAngerEvent",
                GameAnchors.ANCHOR_ENDERMANANGERHOOK, "原版落点 net.minecraft.class_1560#method_7026");
        injectable(table, "net/minecraftforge/event/entity/living/LivingDamageEvent",
                GameAnchors.ANCHOR_LIVINGDAMAGEHOOK, "原版落点 net.minecraft.class_1309#method_6074");
        injectable(table, "net/minecraftforge/event/entity/living/LivingHurtEvent",
                GameAnchors.ANCHOR_LIVINGHURTHOOK, "原版落点 net.minecraft.class_1309#method_6074");
        injectable(table, "net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent",
                GameAnchors.ANCHOR_LIVINGJUMPHOOK, "原版落点 net.minecraft.class_1309#method_6043");
        injectable(table, "net/minecraftforge/event/entity/living/LivingFallEvent",
                GameAnchors.ANCHOR_LIVINGFALLHOOK, "原版落点 net.minecraft.class_1309#causeFallDamage");
        injectable(table, "net/minecraftforge/event/entity/player/AttackEntityEvent",
                GameAnchors.ANCHOR_ATTACKENTITYHOOK, "原版落点 net.minecraft.class_1657#method_7324");
        injectable(table, "net/minecraftforge/event/entity/player/EntityItemPickupEvent",
                GameAnchors.ANCHOR_ITEMPICKUPHOOK, "原版落点 net.minecraft.class_1542#playerTouch");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerEvent$PlayerRespawnEvent",
                GameAnchors.ANCHOR_PLAYERRESPAWNHOOK, "原版落点 net.minecraft.class_3324#method_14556");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerFlyableFallEvent",
                GameAnchors.ANCHOR_PLAYERFLYABLEFALLHOOK, "原版落点 net.minecraft.class_1657#causeFallDamage");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract",
                GameAnchors.ANCHOR_ENTITYINTERACTHOOK, "原版落点 net.minecraft.class_1657#method_7287");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem",
                GameAnchors.ANCHOR_RIGHTCLICKITEMHOOK, "原版落点 net.minecraft.class_636#method_41929");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp",
                GameAnchors.ANCHOR_PICKUPXPHOOK, "原版落点 net.minecraft.class_1303#playerTouch");
        injectable(table, "net/minecraftforge/event/level/BlockEvent$FarmlandTrampleEvent",
                GameAnchors.ANCHOR_FARMLANDTRAMPLEHOOK, "原版落点 net.minecraft.class_2344#fallOn");
        injectable(table, "net/minecraftforge/event/level/LevelEvent$Save",
                GameAnchors.ANCHOR_LEVELSAVEHOOK, "原版落点 net.minecraft.class_3218#method_14176");
        injectable(table, "net/minecraftforge/event/entity/living/LivingKnockBackEvent",
                GameAnchors.ANCHOR_LIVINGKNOCKBACKHOOK, "原版落点 net.minecraft.class_1309#method_6005");
        injectable(table, "net/minecraftforge/event/entity/player/AdvancementEvent$AdvancementEarnEvent",
                GameAnchors.ANCHOR_ADVANCEMENTEARNHOOK, "原版落点 net.minecraft.class_2985#method_12878");
        injectable(table, "net/minecraftforge/event/entity/player/AnvilRepairEvent",
                GameAnchors.ANCHOR_ANVILREPAIRHOOK, "原版落点 net.minecraft.class_1706#onTake");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerContainerEvent$Open",
                GameAnchors.ANCHOR_CONTAINEROPENHOOK, "原版落点 net.minecraft.class_3222#openMenu");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerContainerEvent$Close",
                GameAnchors.ANCHOR_CONTAINERCLOSEHOOK, "原版落点 net.minecraft.class_3222#doCloseContainer");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerEvent$ItemPickupEvent",
                GameAnchors.ANCHOR_ITEMPICKUPEVENTHOOK, "原版落点 net.minecraft.class_1542#method_5694");
        injectable(table, "net/minecraftforge/event/server/ServerAboutToStartEvent",
                GameAnchors.ANCHOR_SERVERABOUTTOSTARTHOOK, "原版落点 net.minecraft.class_1132#initServer");
        injectable(table, "net/minecraftforge/event/entity/living/LivingDropsEvent",
                GameAnchors.ANCHOR_LIVINGDROPSHOOK, "原版落点 net.minecraft.class_1309#method_16080");
        injectable(table, "net/minecraftforge/event/entity/EntityMountEvent",
                GameAnchors.ANCHOR_ENTITYMOUNTHOOK, "原版落点 net.minecraft.class_1297#method_5873");
        injectable(table, "net/minecraftforge/client/event/MovementInputUpdateEvent",
                GameAnchors.ANCHOR_MOVEMENTINPUTHOOK, "原版落点 net.minecraft.class_746#method_6007");
        injectable(table, "net/minecraftforge/client/event/RenderPlayerEvent$Pre",
                GameAnchors.ANCHOR_RENDERPLAYERPREHOOK, "原版落点 net.minecraft.class_1007#method_4054");
        injectable(table, "net/minecraftforge/client/event/RenderGuiEvent$Pre",
                GameAnchors.ANCHOR_RENDERGUIPREHOOK, "原版落点 net.minecraft.class_329#method_1753");
        injectable(table, "net/minecraftforge/client/event/RenderGuiEvent$Post",
                GameAnchors.ANCHOR_RENDERGUIPOSTHOOK, "原版落点 net.minecraft.class_329#method_1753");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickEmpty",
                GameAnchors.ANCHOR_RIGHTCLICKEMPTYHOOK, "原版落点 net.minecraft.class_310#method_1583");
        injectable(table, "net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickEmpty",
                GameAnchors.ANCHOR_LEFTCLICKEMPTYHOOK, "原版落点 net.minecraft.class_310#method_1536");
        injectable(table, "net/minecraftforge/client/event/ComputeFovModifierEvent",
                GameAnchors.ANCHOR_COMPUTEFOV, "原版落点 net.minecraft.class_742#method_3118");
        unanchorable(table, "net/minecraftforge/data/event/GatherDataEvent",
                GameAnchors.NO_ANCHOR_SERVER, "数据生成器入口（DatagenModLoader）里发；1.20.1 客户端 jar 没有对应调用点");
        unanchorable(table, "net/minecraftforge/client/event/RegisterClientTooltipComponentFactoriesEvent",
                GameAnchors.NO_ANCHOR_CLIENT, "Forge 在 ClientTooltipComponentManager 静态初始化里发；原版 1.20.1 无调用点");
        unanchorable(table, "net/minecraftforge/event/entity/EntityAttributeModificationEvent",
                GameAnchors.NO_ANCHOR_SERVER, "ForgeHooks.modifyAttributes 由 Forge 模组构造期调；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/registries/DataPackRegistryEvent$NewRegistry",
                GameAnchors.NO_ANCHOR_SERVER, "Forge 注册表初始化期发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/ServerChatEvent",
                GameAnchors.NO_ANCHOR_SERVER, "服务端聊天管线（ForgeEventFactory.onServerChat）发；原版客户端 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/village/VillagerTradesEvent",
                GameAnchors.NO_ANCHOR_SERVER, "Forge 在 VillagerTradingManager 建造交易表时发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/village/WandererTradesEvent",
                GameAnchors.NO_ANCHOR_SERVER, "Forge 在 VillagerTradingManager 建造流浪商人交易表时发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/server/permission/events/PermissionGatherEvent$Nodes",
                GameAnchors.NO_ANCHOR_SERVER, "Forge 权限系统装配期发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/LootTableLoadEvent",
                GameAnchors.NO_ANCHOR_SERVER, "Forge 在战利品表装载路径发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/furnace/FurnaceFuelBurnTimeEvent",
                GameAnchors.NO_ANCHOR_SERVER, "ForgeHooks.getBurnTime 里发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/event/entity/living/LootingLevelEvent",
                GameAnchors.NO_ANCHOR_SERVER, "ForgeHooks.getLootingLevel 里发；原版 jar 无调用点");
        unanchorable(table, "net/minecraftforge/client/event/RegisterRecipeBookCategoriesEvent",
                GameAnchors.NO_ANCHOR_CLIENT, "Forge 在客户端配方书分类初始化时发；原版 jar 无调用点");
        return Collections.unmodifiableMap(table);
    }

    private static void injectable(Map<String, Anchor> table, String event, GameAnchors.Key anchor, String reason) {
        table.put(event, new Anchor(event, Kind.INJECTABLE, anchor, reason));
    }

    private static void tickPoll(Map<String, Anchor> table, String event, GameAnchors.Key anchor, String reason) {
        table.put(event, new Anchor(event, Kind.TICK_POLL, anchor, reason));
    }

    private static void unanchorable(Map<String, Anchor> table, String event, GameAnchors.Key anchor, String reason) {
        table.put(event, new Anchor(event, Kind.UNANCHORABLE, anchor, reason));
    }
}
