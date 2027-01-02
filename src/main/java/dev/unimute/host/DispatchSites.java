package dev.unimute.host;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「我们**真的有投递点**」的第二张表：收的是 {@link PostedForgeEvents} 那张表按形状收不进来的投递。
 *
 * <h2>为什么必须有第二张表</h2>
 *
 * <p>{@link PostedForgeEvents} 的两条判据（{@code PostedForgeEventsDriftTest} 与
 * {@code PostedForgeEventsCallerTest}，都是冻结用例）把「算不算已投递」钉死在一种字面量形态上：
 * 源码里必须有 {@code EVENT_BUS.post(new X(…))}，而且这条调用要包在一个 **static** 方法里、那个方法在别的文件里
 * 有调用方。三点都是好判据，但它们只覆盖了一种写法。
 *
 * <p>仓里有大量**真的在派发**、写法却不同的投递点，于是订阅扫描器把它们的订阅者记成
 * {@code EVENT_UNMAPPED}——记录表朝悲观方向说谎：
 *
 * <ul>
 *   <li><b>变量形态</b>：先构造再 {@code EventDispatch.post(event)}（取消/返回值要读事件对象），
 *       例如 {@code PlayerInteractDispatch}、{@code CapabilityProvider}、{@code ForgeGui}；</li>
 *   <li><b>反射形态</b>：事件类由宿主加载器独占定义，父加载器只能按名字 {@code Class.forName} 再构造，
 *       例如 {@code RegistryBridge} 的生命周期投递。</li>
 * </ul>
 *
 * <p>这两类里没有一类是「没派发」。把它们留在缺口里，玩家被告知「这块功能不会生效」，而它其实生效了——
 * 比多记一条缺口更贵的是**记录表不再可信**：此后没人分得清真缺口和假缺口。
 *
 * <h2>每一行必须自证什么</h2>
 *
 * <p>一行 = 「事件内部名 → 投递点文件 + 该文件里构造/按名解析事件的原文 + 那一次 post 调用的原文 +
 * 发起投递的方法」。{@code DispatchSitesEvidenceTest}（新用例，不是冻结件）逐行核四件事：
 *
 * <ol>
 *   <li><b>文件在</b>，且文件里**逐字**含有 {@link Site#evidence()} 与 {@link Site#call()}——不是「大概是这个意思」；</li>
 *   <li>{@link Site#reachedBy()} 在同文件里**有声明**（{@code reachedBy(}），也就是投递确实从这个方法出去，
 *       而「方法内部到 post 的那一跳」由编译器保证（同一文件、同一类）；</li>
 *   <li>{@code reachedBy} 在**别的文件**里有调用方——「投递点在」与「投递点可达」是两条判据，
 *       只查前一条正是 UNIM-227 挖出来的形态；</li>
 *   <li>不与 {@link PostedForgeEvents} 重复（一个事件不许两张表都说「已投递」，那会让两处证据各自漂）。</li>
 * </ol>
 *
 * <p><b>不许拿这张表当补丁</b>：往这里加行的唯一理由是「已经真的在派发」。写新投递点时优先用
 * {@link PostedForgeEvents} 那种字面量形态，因为它有冻结用例双向钉着；这张表只负责把现有的真投递
 * 从假缺口里取出来。
 */
public final class DispatchSites {

    /**
     * 一处投递点的证据。
     *
     * @param event      事件类的内部名（{@code net/minecraftforge/…}，斜杠形态），与缺口行里印的同一个键
     * @param file       投递点所在文件（仓内相对路径）
     * @param evidence   文件里逐字存在的原文：构造事件的表达式，或（反射/映射形态）登记事件名的那一段
     * @param call       文件里逐字存在的那一次投递调用
     * @param reachedBy  发起投递的方法名（同文件里有声明，且在别的文件里有调用方）
     */
    public record Site(String event, String file, String evidence, String call, String reachedBy) {}

    private static final List<Site> SITES = build();

    private static final Map<String, Site> BY_EVENT = index();

    private DispatchSites() {}

    /** 这条事件真的有投递点吗（只看「在不在表里」，可达性由 {@code DispatchSitesEvidenceTest} 钉）。 */
    public static boolean isDispatched(String internalName) {
        return BY_EVENT.containsKey(internalName);
    }

    /** 这条事件的投递点证据；不在表里时返回 {@code null}。 */
    public static Site siteOf(String internalName) {
        return BY_EVENT.get(internalName);
    }

    /** 整张表（不可变，按加入顺序）。 */
    public static List<Site> sites() {
        return SITES;
    }

    private static List<Site> build() {
        List<Site> rows = new ArrayList<>();
        String interact = "src/main/java/dev/unimute/host/builtin/PlayerInteractDispatch.java";
        // 玩家左右键：ServerPlayerGameMode 的两个入口，HEAD 派发；取消语义按 getCancellationResult 生效。
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickBlock",
                interact,
                "new PlayerInteractEvent.RightClickBlock(",
                "EventDispatch.post(event)",
                "rightClickBlock"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickBlock",
                interact,
                "new PlayerInteractEvent.LeftClickBlock(",
                "EventDispatch.post(event)",
                "leftClickBlock"));
        String crops = "src/main/java/dev/unimute/host/builtin/CropGrowDispatch.java";
        // 作物随机刻：Pre 在 HEAD、Post 在真的长成之后（与上游同一位置）。
        rows.add(new Site(
                "net/minecraftforge/event/level/BlockEvent$CropGrowEvent$Pre",
                crops,
                "new CropGrowEvent.Pre(",
                "EventDispatch.post(event)",
                "before"));
        rows.add(new Site(
                "net/minecraftforge/event/level/BlockEvent$CropGrowEvent$Post",
                crops,
                "new CropGrowEvent.Post(",
                "EventDispatch.post(new CropGrowEvent.Post(",
                "after"));
        String forgeGui = "src/main/java/net/minecraftforge/client/gui/overlay/ForgeGui.java";
        // HUD 叠加层：Pre → 没被取消才画 → Post。派发入口是 InGameHudHook 的每帧注入。
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderGuiOverlayEvent$Pre",
                forgeGui,
                "new net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre(",
                "EventDispatch.post(pre)",
                "renderModOverlays"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderGuiOverlayEvent$Post",
                forgeGui,
                "new net.minecraftforge.client.event.RenderGuiOverlayEvent.Post(",
                "EventDispatch.post(new net.minecraftforge.client.event.RenderGuiOverlayEvent.Post(",
                "renderModOverlays"));
        // 能力挂载：首次查能力时收集（延迟形态，与上游同一个时机）。
        rows.add(new Site(
                "net/minecraftforge/event/AttachCapabilitiesEvent",
                "src/main/java/net/minecraftforge/common/capabilities/CapabilityProvider.java",
                "new AttachCapabilitiesEvent<>(type, provider)",
                "MinecraftForge.EVENT_BUS.post(event)",
                "gatherCapabilities"));
        // 命令注册：`Commands#<init>` 的 RETURN 由 `builtin/CommandRegisterHook` 调到垫片，垫片收尾时投一次。
        // 投递点写在 ForgeEventFactory（变量形态：先构造再 post），所以证据指向那一行原文。
        rows.add(new Site(
                "net/minecraftforge/event/RegisterCommandsEvent",
                "src/main/java/net/minecraftforge/event/ForgeEventFactory.java",
                "new RegisterCommandsEvent(dispatcher, environment, context)",
                "MinecraftForge.EVENT_BUS.post(event)",
                "onCommandRegister"));
        // 注册表事件：落地之前按「注册表 × 模组」各投一次（`RegistryBridge#postRegisterEvents`）。
        // 反射构造（构造器包内可见），所以证据是那段按名解析的原文，投递调用是逐模组那一次。
        rows.add(new Site(
                "net/minecraftforge/registries/RegisterEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java",
                "load(loader, \"net.minecraftforge.registries.RegisterEvent\")",
                "EventDispatch.postModBus(modId, construct(ctor, eventType, key, forgeRegistry, vanillaRegistry))",
                "armAfterEntrypoints"));
        // 配置生命周期事件：容器把事件交给总线（`dispatchConfigEvent`），由 ConfigTracker 读盘时发起。
        // IModBusEvent 按模组投递——这一条判据以前写反过（一律走游戏总线，MOD 总线的订阅者一条也收不到）。
        for (String simple : List.of("Loading", "Reloading", "Unloading")) {
            rows.add(new Site(
                    "net/minecraftforge/fml/event/config/ModConfigEvent$" + simple,
                    "src/main/java/net/minecraftforge/fml/ModContainer.java",
                    "busEvent instanceof net.minecraftforge.fml.event.IModBusEvent",
                    "EventDispatch.postModBus(getModId(), busEvent)",
                    "dispatchConfigEvent"));
        }
        // 客户端重载监听器登记：第一次重载的 HEAD 投一次（反射构造，事件类在宿主加载器里）。
        rows.add(new Site(
                "net/minecraftforge/client/event/RegisterClientReloadListenersEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java",
                "\"net.minecraftforge.client.event.RegisterClientReloadListenersEvent\"",
                "EventDispatch.postModBus(modId, constructor.newInstance(resourceManager))",
                "postClientReloadListeners"));
        // 游戏内事件：每一条都挂在一个 javap 核过的原版成员上，钩子文件见各行的 `builtin/`。
        // 落点用人类可读的键指认（`GameAnchors.KEY_PRESS` = `KeyboardHandler#keyPress`），中途名由
        // `GameAnchors` 按目标版本解析——这一行的注释里不再写 class_/method_，否则换版本时会静默过期。
        // 输入：按键事件的 HEAD，不取消（上游不可取消）。
        rows.add(new Site(
                "net/minecraftforge/client/event/InputEvent$Key",
                "src/main/java/dev/unimute/host/builtin/InputKeyDispatch.java",
                "new InputEvent.Key(",
                "dev.unimute.host.EventDispatch.post(new InputEvent.Key(",
                "key"));
        // 实体进世界：落点键 `GameAnchors.ENTITY_JOIN_LEVEL`（`PersistentEntitySectionManager#addEntity`）的 HEAD，
        // 取消即这次实体不进世界（上游同一位置同一后果）。
        rows.add(new Site(
                "net/minecraftforge/event/entity/EntityJoinLevelEvent",
                "src/main/java/dev/unimute/host/builtin/EntityJoinLevelDispatch.java",
                "new EntityJoinLevelEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "shouldSkipAdd"));
        // 物品提示行：落点键 `GameAnchors.ITEM_TOOLTIP`（`ItemStack#getTooltipLines`）的 RETURN，
        // 把事件里的表交回原版（取消语义不存在：上游不可取消）。1.21.1 起这条方法的签名多了一个参数，
        // 所以那个版本上这个键解析不出来——这是版本事实，不是模组的缺陷。
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/ItemTooltipEvent",
                "src/main/java/dev/unimute/host/builtin/ItemTooltipDispatch.java",
                "new ItemTooltipEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "lines"));
        // 生物受击：落点键 `GameAnchors.LIVING_ATTACK`（`LivingEntity#hurt`）的 HEAD，投递点仍在垫片的 ForgeHooks 里
        // （`onPlayerAttack` 是无条件发事件的那一支，理由见 `LivingAttackHook`），所以证据行指向它。
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingAttackEvent",
                "src/main/java/net/minecraftforge/common/ForgeHooks.java",
                "new LivingAttackEvent(entity, source, amount)",
                "MinecraftForge.EVENT_BUS.post(new LivingAttackEvent(entity, source, amount))",
                "onPlayerAttack"));
        // 生物死亡：落点是 `LivingEntity#die`（`class_1309#method_6078`）的 HEAD，钩子 `builtin/LivingDeathHook`；
        // 投递点仍在垫片的 ForgeHooks 里（`onLivingDeath`，取消即拦下这次死亡）。
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingDeathEvent",
                "src/main/java/net/minecraftforge/common/ForgeHooks.java",
                "new LivingDeathEvent(entity, source)",
                "MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(entity, source))",
                "onLivingDeath"));
        // 按键登记：上游由 ClientModLoader 自己发（原版无锚点），这里紧跟客户端 setup 投一次。
        rows.add(new Site(
                "net/minecraftforge/client/event/RegisterKeyMappingsEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java",
                "final String eventSimpleName = \"RegisterKeyMappingsEvent\"",
                "EventDispatch.postModBus(modId, event)",
                "postKeyMappingsRegistration"));
        // 实体属性注册：上游在 mod 总线上发，原版没有锚点；宿主在建完注册表之后按模组各投一次。
        rows.add(new Site(
                "net/minecraftforge/event/entity/EntityAttributeCreationEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java",
                "final String eventSimpleName = \"EntityAttributeCreationEvent\"",
                "EventDispatch.postModBus(modId, event)",
                "postEntityAttributeCreation"));
        // 能力登记：上游在 mod 装载 CAPABILITIES 阶段由 CapabilityManager.injectCapabilities 构造并 post；
        // 宿主按同一位置（CONSTRUCT 之后、COMMON_SETUP 之前）逐模组投一次。
        rows.add(new Site(
                "net/minecraftforge/common/capabilities/RegisterCapabilitiesEvent",
                "src/main/java/dev/unimute/host/RegistryBridge.java",
                "net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent",
                "EventDispatch.postModBus(modId, event)",
                "postRegisterCapabilities"));
        // 客户端登记期无参事件：上游 ForgeHooksClient 在客户端初始化时 post，宿主按同一时机逐模组投一次。
        for (String simple : List.of(
                "net/minecraftforge/client/event/EntityRenderersEvent$RegisterLayerDefinitions",
                "net/minecraftforge/client/event/EntityRenderersEvent$RegisterRenderers",
                "net/minecraftforge/client/event/RegisterGuiOverlaysEvent")) {
            rows.add(new Site(
                    simple,
                    "src/main/java/dev/unimute/host/RegistryBridge.java",
                    "\"" + simple.replace('/', '.') + "\"",
                    "EventDispatch.postModBus(modId, event)",
                    "postClientRegistrationEvents"));
        }
        // 模组生命周期阶段：由宿主自己的阶段序列按模组各投一次（{@link RegistryBridge#postLifecycleStage}）。
        // 键从 RegistryBridge 的阶段表取：阶段→常量名只有一处定义，这里抄第二份就会在两处之间漂。
        for (String simple : RegistryBridge.lifecycleStageNames().keySet()) {
            rows.add(new Site(
                    "net/minecraftforge/fml/event/lifecycle/" + simple,
                    "src/main/java/dev/unimute/host/RegistryBridge.java",
                    "stages.put(\"" + simple + "\"",
                    "EventDispatch.postModBus(modId, event)",
                    "postLifecycleStage"));
        }
        // 关卡装载/卸载：一对纯通知事件，落点照上游 Forge——Load 在 `ClientLevel` 构造器 RETURN，
        // Unload 在 `Minecraft#setLevel` 一进来为旧关卡发。两条都由 `builtin/LevelEventDispatch` 投递。
        // 语料订阅榜里这一对合计 13 行、4 件，此前整族记成 EVENT_UNMAPPED（模组没写错，是我们没接）。
        String levelEvents = "src/main/java/dev/unimute/host/builtin/LevelEventDispatch.java";
        rows.add(new Site(
                "net/minecraftforge/event/level/LevelEvent$Load",
                levelEvents,
                "new LevelEvent.Load(",
                "EventDispatch.post(new LevelEvent.Load(",
                "loaded"));
        rows.add(new Site(
                "net/minecraftforge/event/level/LevelEvent$Unload",
                levelEvents,
                "new LevelEvent.Unload(",
                "EventDispatch.post(new LevelEvent.Unload(",
                "unloaded"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ClientChatEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ClientChatEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireClientChat"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ContainerScreenEvent$Render$Background",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ContainerScreenEvent.Render.Background(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireContainerBg"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ContainerScreenEvent$Render$Foreground",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ContainerScreenEvent.Render.Foreground(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireContainerFg"));
        rows.add(new Site(
                "net/minecraftforge/client/event/InputEvent$MouseButton$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new InputEvent.MouseButton.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireInputMouseButtonPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/InputEvent$MouseButton$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new InputEvent.MouseButton.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireInputMouseButtonPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ModelEvent$ModifyBakingResult",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ModelEvent.ModifyBakingResult(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireModifyBakingResult"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RegisterColorHandlersEvent$Block",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RegisterColorHandlersEvent.Block(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireColorBlock"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RegisterColorHandlersEvent$Item",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RegisterColorHandlersEvent.Item(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireColorItem"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderLivingEvent$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RenderLivingEvent.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRenderLivingPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderLivingEvent$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RenderLivingEvent.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRenderLivingPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.CharacterTyped.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenCharPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.CharacterTyped.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenCharPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$KeyPressed$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.KeyPressed.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenKeyPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$KeyPressed$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.KeyPressed.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenKeyPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$KeyReleased$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.KeyReleased.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenKeyRelPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$KeyReleased$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.KeyReleased.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenKeyRelPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.MouseButtonPressed.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenMousePressedPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.MouseButtonPressed.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenMousePressedPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.MouseButtonReleased.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenMouseReleasedPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.MouseButtonReleased.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenMouseReleasedPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$Render$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.Render.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenRenderPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$Render$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.Render.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenRenderPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$Init$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.Init.Pre(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenInitPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$Init$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.Init.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenInitPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ScreenEvent$Opening",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ScreenEvent.Opening(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireScreenOpening"));
        rows.add(new Site(
                "net/minecraftforge/client/event/TextureStitchEvent$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new TextureStitchEvent.Post(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireTextureStitchPost"));
        rows.add(new Site(
                "net/minecraftforge/client/event/sound/PlaySoundEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new net.minecraftforge.client.event.sound.PlaySoundEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "firePlaySound"));
        rows.add(new Site(
                "net/minecraftforge/event/CommandEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new net.minecraftforge.event.CommandEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireCommandEvent"));
        rows.add(new Site(
                "net/minecraftforge/event/OnDatapackSyncEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new OnDatapackSyncEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireDatapackSync"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/EnderManAngerEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new EnderManAngerEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireEnderManAnger"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingDamageEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingDamageEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingDamage"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingHurtEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingHurtEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingHurt"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingEvent.LivingJumpEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingJump"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingFallEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingFallEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingFall"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/AttackEntityEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new AttackEntityEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireAttackEntity"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/EntityItemPickupEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new EntityItemPickupEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireEntityItemPickup"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerEvent$PlayerRespawnEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerEvent.PlayerRespawnEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "firePlayerRespawn"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerFlyableFallEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerFlyableFallEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "firePlayerFlyableFall"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerInteractEvent.EntityInteract(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireEntityInteract"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerInteractEvent.RightClickItem(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRightClickItem"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerXpEvent.PickupXp(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "firePickupXp"));
        rows.add(new Site(
                "net/minecraftforge/event/level/BlockEvent$FarmlandTrampleEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new BlockEvent.FarmlandTrampleEvent(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireFarmlandTrample"));
        rows.add(new Site(
                "net/minecraftforge/event/level/LevelEvent$Save",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LevelEvent.Save(", 
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLevelSave"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingKnockBackEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingKnockBackEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingKnockBack"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/AdvancementEvent$AdvancementEarnEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new AdvancementEvent.AdvancementEarnEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireAdvancementEarn"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/AnvilRepairEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new AnvilRepairEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireAnvilRepair"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerContainerEvent$Open",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerContainerEvent.Open(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireContainerOpen"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerContainerEvent$Close",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerContainerEvent.Close(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireContainerClose"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerEvent$ItemPickupEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerEvent.ItemPickupEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireItemPickupEvent"));
        rows.add(new Site(
                "net/minecraftforge/event/server/ServerAboutToStartEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ServerAboutToStartEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireServerAboutToStart"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/living/LivingDropsEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new LivingDropsEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLivingDrops"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/EntityMountEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new EntityMountEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireEntityMount"));
        rows.add(new Site(
                "net/minecraftforge/client/event/MovementInputUpdateEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new MovementInputUpdateEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireMovementInputUpdate"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderPlayerEvent$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RenderPlayerEvent.Pre(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRenderPlayerPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderGuiEvent$Pre",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RenderGuiEvent.Pre(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRenderGuiPre"));
        rows.add(new Site(
                "net/minecraftforge/client/event/RenderGuiEvent$Post",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new RenderGuiEvent.Post(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRenderGuiPost"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickEmpty",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerInteractEvent.RightClickEmpty(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireRightClickEmpty"));
        rows.add(new Site(
                "net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickEmpty",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new PlayerInteractEvent.LeftClickEmpty(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireLeftClickEmpty"));
        rows.add(new Site(
                "net/minecraftforge/client/event/ComputeFovModifierEvent",
                "src/main/java/dev/unimute/host/builtin/UnmappedForgeDispatch.java",
                "new ComputeFovModifierEvent(",
                "dev.unimute.host.EventDispatch.post(event)",
                "fireComputeFov"));
        // 建表事件：RegistryManager 在模组上下文里构造并投到 mod 总线（DeferredRegister 发起，宿主启动也经反射调一次）。
        rows.add(new Site(
                "net/minecraftforge/registries/NewRegistryEvent",
                "src/main/java/net/minecraftforge/registries/RegistryManager.java",
                "new NewRegistryEvent()",
                "dev.unimute.host.EventDispatch.postModBus(owner, new NewRegistryEvent())",
                "postNewRegistryEventForCurrentMod"));
        return Collections.unmodifiableList(rows);
    }

    private static Map<String, Site> index() {
        Map<String, Site> byEvent = new LinkedHashMap<>();
        for (Site site : SITES) {
            Site previous = byEvent.put(site.event(), site);
            if (previous != null) {
                throw new IllegalStateException("投递点表里同一个事件出现两次：" + site.event()
                        + "（" + previous.file() + " 与 " + site.file()
                        + "）——两条证据只能有一个真身，先查清哪一条在派发");
            }
        }
        return Collections.unmodifiableMap(byEvent);
    }
}
