package dev.unimute.host;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 事件锚点表：**同一份模组代码，在每一版上挂到哪一个原版方法**，以及那个落点在该版本里的中转名。
 *
 * <h2>数据在哪</h2>
 *
 * <p>数据在 {@code src/main/resources/event-anchors/event-anchors.tsv}（随 jar 发布），由
 * {@code tools/event-anchors/gen.py} 生成。每一行都带**证据**：{@code <上游表>@L<行号> sha256=<前 12 位>}，
 * 于是「这一行说的是哪一份字节里的哪一行」是可复核的，不是凭名字猜出来的。
 *
 * <h2>为什么键是「事件」而不是「名字」</h2>
 *
 * <p>中转名是某一版的事实：1.21.1 里 `ItemStack#getTooltipLines` 还是 {@code method_7950}，
 * 但签名多了一个 {@code Item$TooltipContext}；{@code Minecraft#clearLevel} 改名叫 {@code clearClientLevel}
 * （中转名从 {@code method_18096} 变成 {@code method_52703}）。所以表的身份是**事件**，
 * 落点逐版给：{@link #eventTarget} 回答「这一版把这个事件挂在哪儿」，{@link #of} 回答
 * 「这一版有没有这条签名」（两者共用同一张表，不许各说一套）。
 *
 * <h2>三种结局，三种码</h2>
 *
 * <table border="1">
 *   <caption>结局</caption>
 *   <tr><th>结局</th><th>含义</th><th>码</th></tr>
 *   <tr><td>{@link Answer.Uncovered}</td><td>表里**根本没有这一版**——没查</td>
 *       <td>{@link #VERSION_NOT_IN_TABLE}</td></tr>
 *   <tr><td>{@link Answer.Absent}</td><td>这一版在表里，但这个事件/签名没有落点</td>
 *       <td>{@link #NO_TARGET}</td></tr>
 *   <tr><td>{@link Answer.Resolved}</td><td>给出这一版的中转名</td><td>—</td></tr>
 * </table>
 *
 * <p>三种结局都归「加载器未做到」：锚点没接上是**我们**的事，不是模组写错了。{@link #require} 与
 * {@link #selfEvidence} 会把失败写成门面缺口，所以它不会只剩一行日志。
 */
public final class GameAnchors {

    /** 表里没有这一版：没查，不是没有。 */
    public static final String VERSION_NOT_IN_TABLE = "ANCHOR_VERSION_NOT_IN_TABLE";

    /** 这一版在表里，但这个事件/签名没有落点（含「该版本已经不存在」）。 */
    public static final String NO_TARGET = "ANCHOR_NO_TARGET";

    /** 随包的锚点表。 */
    static final String TABLE = "/event-anchors/event-anchors.tsv";

    /** 表头逐字比对：列序变了就是另一套格式，不许猜着读。 */
    private static final List<String> COLUMNS =
            List.of("mc_version", "loader", "event", "owner", "name", "desc", "target", "evidence", "note");

    /** 落点为空时的写法（与生成器一致）。 */
    private static final String EMPTY = "-";

    // ------------------------------------------------------------------ 声明（产品侧的身份）

    /** {@code InputEvent$Key}。 */
    public static final Key KEY_PRESS = Key.method(
            "net/minecraft/client/KeyboardHandler#keyPress", "(JIIII)V");

    /** {@code EntityJoinLevelEvent}。 */
    public static final Key ENTITY_JOIN_LEVEL = Key.method(
            "net/minecraft/world/level/entity/PersistentEntitySectionManager#addEntity",
            "(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z");

    /** {@code ItemTooltipEvent}。 */
    public static final Key ITEM_TOOLTIP = Key.method(
            "net/minecraft/world/item/ItemStack#getTooltipLines",
            "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;");

    /** {@code LivingAttackEvent}。 */
    public static final Key LIVING_ATTACK = Key.method(
            "net/minecraft/world/entity/LivingEntity#hurt",
            "(Lnet/minecraft/world/damagesource/DamageSource;F)Z");

    /** {@code LevelEvent$Unload} 的第一条落点。 */
    public static final Key LEVEL_UNLOAD = Key.method(
            "net/minecraft/client/Minecraft#setLevel",
            "(Lnet/minecraft/client/multiplayer/ClientLevel;)V");

    /** {@code LevelEvent$Unload} 的第二条落点。 */
    public static final Key LEVEL_CLEAR = Key.method(
            "net/minecraft/client/Minecraft#clearLevel",
            "(Lnet/minecraft/client/gui/screens/Screen;)V");

    /** {@code ExplosionEvent$Start}。 */
    public static final Key EXPLOSION_START = Key.method(
            "net/minecraft/world/level/Level#explode",
            "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;"
                    + "Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZ"
                    + "Lnet/minecraft/world/level/Level$ExplosionInteraction;Z)Lnet/minecraft/world/level/Explosion;");

    /** {@code PlayerEvent$Clone}。 */
    public static final Key PLAYER_RESPAWN = Key.method(
            "net/minecraft/server/players/PlayerList#respawn",
            "(Lnet/minecraft/server/level/ServerPlayer;Z)Lnet/minecraft/server/level/ServerPlayer;");

    /** {@code PlayerEvent$PlayerLoggedInEvent}。 */
    public static final Key PLAYER_LOGGED_IN = Key.method(
            "net/minecraft/server/players/PlayerList#placeNewPlayer",
            "(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)V");

    /** {@code RenderGuiOverlayEvent}。 */
    public static final Key GUI_RENDER = Key.method(
            "net/minecraft/client/gui/Gui#render", "(Lnet/minecraft/client/gui/GuiGraphics;F)V");

    /** {@code PlayerEvent$StartTracking}。 */
    public static final Key CHUNK_WATCH = Key.method(
            "net/minecraft/server/level/ChunkMap#playerLoadedChunk",
            "(Lnet/minecraft/server/level/ServerPlayer;Lorg/apache/commons/lang3/mutable/MutableObject;"
                    + "Lnet/minecraft/world/level/chunk/LevelChunk;)V");

    /** {@code PlayerEvent$StopTracking}。 */
    public static final Key CHUNK_UNWATCH = Key.method(
            "net/minecraft/server/level/ChunkMap#updateChunkTracking",
            "(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/ChunkPos;"
                    + "Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V");

    /** 眼高入口要的原版实体基类。 */
    public static final Key VANILLA_ENTITY = Key.ofClass("net/minecraft/world/entity/Entity");

    /** 眼高入口要的原版姿态。 */
    public static final Key VANILLA_POSE = Key.ofClass("net/minecraft/world/entity/Pose");

    /** 眼高入口要的原版尺寸。 */
    public static final Key VANILLA_DIMENSIONS = Key.ofClass("net/minecraft/world/entity/EntityDimensions");

    /** 眼高入口要的原版方法。 */
    public static final Key EYE_HEIGHT = Key.method(
            "net/minecraft/world/entity/Entity#getEyeHeight",
            "(Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)F");

    /** net/minecraftforge/client/event/ClientChatEvent 的落点（net/minecraft/client/multiplayer/ClientPacketListener#sendChat）。 */
    public static final Key ANCHOR_CLIENTCHATHOOK = Key.method("net/minecraft/client/multiplayer/ClientPacketListener#sendChat", "(Ljava/lang/String;)V");

    /** net/minecraftforge/client/event/InputEvent$MouseButton$Pre 的落点（net/minecraft/client/MouseHandler#onPress）。 */
    public static final Key ANCHOR_INPUTMOUSEBUTTONPREHOOK = Key.method("net/minecraft/client/MouseHandler#onPress", "(JIII)V");

    /** net/minecraftforge/client/event/InputEvent$MouseButton$Post 的落点（net/minecraft/client/MouseHandler#onPress）。 */
    public static final Key ANCHOR_INPUTMOUSEBUTTONPOSTHOOK = Key.method("net/minecraft/client/MouseHandler#onPress", "(JIII)V");

    /** net/minecraftforge/client/event/ModelEvent$ModifyBakingResult 的落点（net/minecraft/client/resources/model/ModelManager#loadModels）。 */
    public static final Key ANCHOR_MODIFYBAKINGRESULTHOOK = Key.method("net/minecraft/client/resources/model/ModelManager#loadModels", "(Lnet/minecraft/util/profiling/ProfilerFiller;Ljava/util/Map;Lnet/minecraft/client/resources/model/ModelBakery;)Lnet/minecraft/client/resources/model/ModelManager$ReloadState;");

    /** net/minecraftforge/client/event/RegisterColorHandlersEvent$Block 的落点（net/minecraft/client/color/block/BlockColors#createDefault）。 */
    public static final Key ANCHOR_COLORBLOCKHOOK = Key.method("net/minecraft/client/color/block/BlockColors#createDefault", "()Lnet/minecraft/client/color/block/BlockColors;");

    /** net/minecraftforge/client/event/RegisterColorHandlersEvent$Item 的落点（net/minecraft/client/color/item/ItemColors#createDefault）。 */
    public static final Key ANCHOR_COLORITEMHOOK = Key.method("net/minecraft/client/color/item/ItemColors#createDefault", "(Lnet/minecraft/client/color/block/BlockColors;)Lnet/minecraft/client/color/item/ItemColors;");

    /** net/minecraftforge/client/event/RenderLivingEvent$Pre 的落点（net/minecraft/client/renderer/entity/LivingEntityRenderer#render）。 */
    public static final Key ANCHOR_RENDERLIVINGPREHOOK = Key.method("net/minecraft/client/renderer/entity/LivingEntityRenderer#render", "(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V");

    /** net/minecraftforge/client/event/RenderLivingEvent$Post 的落点（net/minecraft/client/renderer/entity/LivingEntityRenderer#render）。 */
    public static final Key ANCHOR_RENDERLIVINGPOSTHOOK = Key.method("net/minecraft/client/renderer/entity/LivingEntityRenderer#render", "(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V");

    /** net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Pre 的落点（net/minecraft/client/KeyboardHandler#lambda$charTyped$7）。 */
    public static final Key ANCHOR_SCREENCHARPREHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$charTyped$7", "(Lnet/minecraft/client/gui/components/events/GuiEventListener;CI)V");

    /** net/minecraftforge/client/event/ScreenEvent$CharacterTyped$Post 的落点（net/minecraft/client/KeyboardHandler#lambda$charTyped$7）。 */
    public static final Key ANCHOR_SCREENCHARPOSTHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$charTyped$7", "(Lnet/minecraft/client/gui/components/events/GuiEventListener;CI)V");

    /** net/minecraftforge/client/event/ScreenEvent$KeyPressed$Pre 的落点（net/minecraft/client/KeyboardHandler#lambda$keyPress$5）。 */
    public static final Key ANCHOR_SCREENKEYPREHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$keyPress$5", "(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V");

    /** net/minecraftforge/client/event/ScreenEvent$KeyPressed$Post 的落点（net/minecraft/client/KeyboardHandler#lambda$keyPress$5）。 */
    public static final Key ANCHOR_SCREENKEYPOSTHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$keyPress$5", "(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V");

    /** net/minecraftforge/client/event/ScreenEvent$KeyReleased$Pre 的落点（net/minecraft/client/KeyboardHandler#lambda$keyPress$5）。 */
    public static final Key ANCHOR_SCREENKEYRELPREHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$keyPress$5", "(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V");

    /** net/minecraftforge/client/event/ScreenEvent$KeyReleased$Post 的落点（net/minecraft/client/KeyboardHandler#lambda$keyPress$5）。 */
    public static final Key ANCHOR_SCREENKEYRELPOSTHOOK = Key.method("net/minecraft/client/KeyboardHandler#lambda$keyPress$5", "(ILnet/minecraft/client/gui/screens/Screen;[ZIII)V");

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Pre 的落点（net/minecraft/client/MouseHandler#lambda$onPress$0）。 */
    public static final Key ANCHOR_SCREENMOUSEPRESSEDPREHOOK = Key.method("net/minecraft/client/MouseHandler#lambda$onPress$0", "([ZLnet/minecraft/client/gui/screens/Screen;DDI)V");

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonPressed$Post 的落点（net/minecraft/client/MouseHandler#lambda$onPress$0）。 */
    public static final Key ANCHOR_SCREENMOUSEPRESSEDPOSTHOOK = Key.method("net/minecraft/client/MouseHandler#lambda$onPress$0", "([ZLnet/minecraft/client/gui/screens/Screen;DDI)V");

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Pre 的落点（net/minecraft/client/MouseHandler#lambda$onPress$1）。 */
    public static final Key ANCHOR_SCREENMOUSERELEASEDPREHOOK = Key.method("net/minecraft/client/MouseHandler#lambda$onPress$1", "([ZLnet/minecraft/client/gui/screens/Screen;DDI)V");

    /** net/minecraftforge/client/event/ScreenEvent$MouseButtonReleased$Post 的落点（net/minecraft/client/MouseHandler#lambda$onPress$1）。 */
    public static final Key ANCHOR_SCREENMOUSERELEASEDPOSTHOOK = Key.method("net/minecraft/client/MouseHandler#lambda$onPress$1", "([ZLnet/minecraft/client/gui/screens/Screen;DDI)V");

    /** net/minecraftforge/client/event/ScreenEvent$Init$Pre 的落点（net/minecraft/client/gui/screens/Screen#init）。 */
    public static final Key ANCHOR_SCREENINITPREHOOK = Key.method("net/minecraft/client/gui/screens/Screen#init", "(Lnet/minecraft/client/Minecraft;II)V");

    /** net/minecraftforge/client/event/ScreenEvent$Init$Post 的落点（net/minecraft/client/gui/screens/Screen#init）。 */
    public static final Key ANCHOR_SCREENINITPOSTHOOK = Key.method("net/minecraft/client/gui/screens/Screen#init", "(Lnet/minecraft/client/Minecraft;II)V");

    /** net/minecraftforge/client/event/ScreenEvent$Opening 的落点（net/minecraft/client/Minecraft#setScreen）。 */
    public static final Key ANCHOR_SCREENOPENINGHOOK = Key.method("net/minecraft/client/Minecraft#setScreen", "(Lnet/minecraft/client/gui/screens/Screen;)V");

    /** net/minecraftforge/client/event/TextureStitchEvent$Post 的落点（net/minecraft/client/renderer/texture/TextureAtlas#upload）。 */
    public static final Key ANCHOR_TEXTURESTITCHPOSTHOOK = Key.method("net/minecraft/client/renderer/texture/TextureAtlas#upload", "(Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;)V");

    /** net/minecraftforge/client/event/sound/PlaySoundEvent 的落点（net/minecraft/client/sounds/SoundEngine#play）。 */
    public static final Key ANCHOR_PLAYSOUNDHOOK = Key.method("net/minecraft/client/sounds/SoundEngine#play", "(Lnet/minecraft/client/resources/sounds/SoundInstance;)V");

    /** net/minecraftforge/event/CommandEvent 的落点（net/minecraft/commands/Commands#performCommand）。 */
    public static final Key ANCHOR_COMMANDEVENTHOOK = Key.method("net/minecraft/commands/Commands#performCommand", "(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)I");

    /** net/minecraftforge/event/OnDatapackSyncEvent 的落点（net/minecraft/server/players/PlayerList#placeNewPlayer）。 */
    public static final Key ANCHOR_DATAPACKSYNCHOOK = Key.method("net/minecraft/server/players/PlayerList#placeNewPlayer", "(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)V");

    /** net/minecraftforge/event/entity/living/EnderManAngerEvent 的落点（net/minecraft/world/entity/monster/EnderMan#isLookingAtMe）。 */
    public static final Key ANCHOR_ENDERMANANGERHOOK = Key.method("net/minecraft/world/entity/monster/EnderMan#isLookingAtMe", "(Lnet/minecraft/world/entity/player/Player;)Z");

    /** net/minecraftforge/event/entity/living/LivingDamageEvent 的落点（net/minecraft/world/entity/LivingEntity#actuallyHurt）。 */
    public static final Key ANCHOR_LIVINGDAMAGEHOOK = Key.method("net/minecraft/world/entity/LivingEntity#actuallyHurt", "(Lnet/minecraft/world/damagesource/DamageSource;F)V");

    /** net/minecraftforge/event/entity/living/LivingHurtEvent 的落点（net/minecraft/world/entity/LivingEntity#actuallyHurt）。 */
    public static final Key ANCHOR_LIVINGHURTHOOK = Key.method("net/minecraft/world/entity/LivingEntity#actuallyHurt", "(Lnet/minecraft/world/damagesource/DamageSource;F)V");

    /** net/minecraftforge/event/entity/living/LivingEvent$LivingJumpEvent 的落点（net/minecraft/world/entity/LivingEntity#jumpFromGround）。 */
    public static final Key ANCHOR_LIVINGJUMPHOOK = Key.method("net/minecraft/world/entity/LivingEntity#jumpFromGround", "()V");

    /** net/minecraftforge/event/entity/player/AttackEntityEvent 的落点（net/minecraft/world/entity/player/Player#attack）。 */
    public static final Key ANCHOR_ATTACKENTITYHOOK = Key.method("net/minecraft/world/entity/player/Player#attack", "(Lnet/minecraft/world/entity/Entity;)V");

    /** net/minecraftforge/event/entity/player/PlayerEvent$PlayerRespawnEvent 的落点（net/minecraft/server/players/PlayerList#respawn）。 */
    public static final Key ANCHOR_PLAYERRESPAWNHOOK = Key.method("net/minecraft/server/players/PlayerList#respawn", "(Lnet/minecraft/server/level/ServerPlayer;Z)Lnet/minecraft/server/level/ServerPlayer;");

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract 的落点（net/minecraft/world/entity/player/Player#interactOn）。 */
    public static final Key ANCHOR_ENTITYINTERACTHOOK = Key.method("net/minecraft/world/entity/player/Player#interactOn", "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;");

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem 的落点（net/minecraft/client/multiplayer/MultiPlayerGameMode#lambda$useItem$5）。 */
    public static final Key ANCHOR_RIGHTCLICKITEMHOOK = Key.method("net/minecraft/client/multiplayer/MultiPlayerGameMode#lambda$useItem$5", "(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/entity/player/Player;Lorg/apache/commons/lang3/mutable/MutableObject;I)Lnet/minecraft/network/protocol/Packet;");

    /** net/minecraftforge/event/level/LevelEvent$Save 的落点（net/minecraft/server/level/ServerLevel#save）。 */
    public static final Key ANCHOR_LEVELSAVEHOOK = Key.method("net/minecraft/server/level/ServerLevel#save", "(Lnet/minecraft/util/ProgressListener;ZZ)V");

    /** net/minecraftforge/client/event/ContainerScreenEvent$Render$Background 的落点（net/minecraft/client/gui/components/Renderable#render）。 */
    public static final Key ANCHOR_CONTAINERSCREENBGHOOK = Key.method("net/minecraft/client/gui/components/Renderable#render", "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V");

    /** net/minecraftforge/client/event/ContainerScreenEvent$Render$Foreground 的落点（net/minecraft/client/gui/components/Renderable#render）。 */
    public static final Key ANCHOR_CONTAINERSCREENFGHOOK = Key.method("net/minecraft/client/gui/components/Renderable#render", "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V");

    /** net/minecraftforge/client/event/ScreenEvent$Render$Pre 的落点（net/minecraft/client/gui/components/Renderable#render）。 */
    public static final Key ANCHOR_SCREENRENDERPREHOOK = Key.method("net/minecraft/client/gui/components/Renderable#render", "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V");

    /** net/minecraftforge/client/event/ScreenEvent$Render$Post 的落点（net/minecraft/client/gui/components/Renderable#render）。 */
    public static final Key ANCHOR_SCREENRENDERPOSTHOOK = Key.method("net/minecraft/client/gui/components/Renderable#render", "(Lnet/minecraft/client/gui/GuiGraphics;IIF)V");

    /** net/minecraftforge/event/entity/living/LivingFallEvent 的落点（net/minecraft/world/entity/Entity#causeFallDamage）。 */
    public static final Key ANCHOR_LIVINGFALLHOOK = Key.method("net/minecraft/world/entity/Entity#causeFallDamage", "(FFLnet/minecraft/world/damagesource/DamageSource;)Z");

    /** net/minecraftforge/event/entity/player/EntityItemPickupEvent 的落点（net/minecraft/world/entity/Entity#playerTouch）。 */
    public static final Key ANCHOR_ITEMPICKUPHOOK = Key.method("net/minecraft/world/entity/Entity#playerTouch", "(Lnet/minecraft/world/entity/player/Player;)V");

    /** net/minecraftforge/event/entity/player/PlayerFlyableFallEvent 的落点（net/minecraft/world/entity/Entity#causeFallDamage）。 */
    public static final Key ANCHOR_PLAYERFLYABLEFALLHOOK = Key.method("net/minecraft/world/entity/Entity#causeFallDamage", "(FFLnet/minecraft/world/damagesource/DamageSource;)Z");

    /** net/minecraftforge/event/entity/player/PlayerXpEvent$PickupXp 的落点（net/minecraft/world/entity/Entity#playerTouch）。 */
    public static final Key ANCHOR_PICKUPXPHOOK = Key.method("net/minecraft/world/entity/Entity#playerTouch", "(Lnet/minecraft/world/entity/player/Player;)V");

    /** net/minecraftforge/event/level/BlockEvent$FarmlandTrampleEvent 的落点（net/minecraft/world/level/block/Block#fallOn）。 */
    public static final Key ANCHOR_FARMLANDTRAMPLEHOOK = Key.method("net/minecraft/world/level/block/Block#fallOn", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V");

    /** net/minecraftforge/event/entity/living/LivingKnockBackEvent 的落点（net/minecraft/world/entity/LivingEntity#knockback）。 */
    public static final Key ANCHOR_LIVINGKNOCKBACKHOOK = Key.method("net/minecraft/world/entity/LivingEntity#knockback", "(DDD)V");

    /** net/minecraftforge/event/entity/player/AdvancementEvent$AdvancementEarnEvent 的落点（net/minecraft/server/PlayerAdvancements#award）。 */
    public static final Key ANCHOR_ADVANCEMENTEARNHOOK = Key.method("net/minecraft/server/PlayerAdvancements#award", "(Lnet/minecraft/advancements/Advancement;Ljava/lang/String;)Z");

    /** net/minecraftforge/event/entity/player/PlayerEvent$ItemPickupEvent 的落点（net/minecraft/world/entity/Entity#playerTouch）。 */
    public static final Key ANCHOR_ITEMPICKUPEVENTHOOK = Key.method("net/minecraft/world/entity/Entity#playerTouch", "(Lnet/minecraft/world/entity/player/Player;)V");

    /** net/minecraftforge/event/entity/living/LivingDropsEvent 的落点（net/minecraft/world/entity/LivingEntity#dropAllDeathLoot）。 */
    public static final Key ANCHOR_LIVINGDROPSHOOK = Key.method("net/minecraft/world/entity/LivingEntity#dropAllDeathLoot", "(Lnet/minecraft/world/damagesource/DamageSource;)V");

    /** net/minecraftforge/event/entity/EntityMountEvent 的落点（net/minecraft/world/entity/Entity#startRiding）。 */
    public static final Key ANCHOR_ENTITYMOUNTHOOK = Key.method("net/minecraft/world/entity/Entity#startRiding", "(Lnet/minecraft/world/entity/Entity;Z)Z");

    /** net/minecraftforge/client/event/MovementInputUpdateEvent 的落点（net/minecraft/world/entity/LivingEntity#aiStep）。 */
    public static final Key ANCHOR_MOVEMENTINPUTHOOK = Key.method("net/minecraft/world/entity/LivingEntity#aiStep", "()V");

    /** net/minecraftforge/client/event/RenderPlayerEvent$Pre 的落点（net/minecraft/client/renderer/entity/LivingEntityRenderer#render）。 */
    public static final Key ANCHOR_RENDERPLAYERPREHOOK = Key.method("net/minecraft/client/renderer/entity/LivingEntityRenderer#render", "(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V");

    /** net/minecraftforge/event/entity/player/AnvilRepairEvent 的落点（net/minecraft/world/inventory/ItemCombinerMenu#onTake）。 */
    public static final Key ANCHOR_ANVILREPAIRHOOK = Key.method("net/minecraft/world/inventory/ItemCombinerMenu#onTake", "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V");

    /** net/minecraftforge/event/entity/player/PlayerContainerEvent$Open 的落点（net/minecraft/world/entity/player/Player#openMenu）。 */
    public static final Key ANCHOR_CONTAINEROPENHOOK = Key.method("net/minecraft/world/entity/player/Player#openMenu", "(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;");

    /** net/minecraftforge/event/entity/player/PlayerContainerEvent$Close 的落点（net/minecraft/world/entity/player/Player#doCloseContainer）。 */
    public static final Key ANCHOR_CONTAINERCLOSEHOOK = Key.method("net/minecraft/world/entity/player/Player#doCloseContainer", "()V");

    /** net/minecraftforge/event/server/ServerAboutToStartEvent 的落点（net/minecraft/server/MinecraftServer#initServer）。 */
    public static final Key ANCHOR_SERVERABOUTTOSTARTHOOK = Key.method("net/minecraft/server/MinecraftServer#initServer", "()Z");

    /** net/minecraftforge/client/event/RenderGuiEvent$Pre 的落点（net/minecraft/client/gui/Gui#render）。 */
    public static final Key ANCHOR_RENDERGUIPREHOOK = Key.method("net/minecraft/client/gui/Gui#render", "(Lnet/minecraft/client/gui/GuiGraphics;F)V");

    /** net/minecraftforge/client/event/RenderGuiEvent$Post 的落点（net/minecraft/client/gui/Gui#render）。 */
    public static final Key ANCHOR_RENDERGUIPOSTHOOK = Key.method("net/minecraft/client/gui/Gui#render", "(Lnet/minecraft/client/gui/GuiGraphics;F)V");

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickEmpty 的落点（net/minecraft/client/Minecraft#startUseItem）。 */
    public static final Key ANCHOR_RIGHTCLICKEMPTYHOOK = Key.method("net/minecraft/client/Minecraft#startUseItem", "()V");

    /** net/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickEmpty 的落点（net/minecraft/client/Minecraft#startAttack）。 */
    public static final Key ANCHOR_LEFTCLICKEMPTYHOOK = Key.method("net/minecraft/client/Minecraft#startAttack", "()Z");

    /** ComputeFovModifierEvent 的落点（net/minecraft/client/player/AbstractClientPlayer#getFieldOfViewModifier）。 */
    public static final Key ANCHOR_COMPUTEFOV = Key.method("net/minecraft/client/player/AbstractClientPlayer#getFieldOfViewModifier", "()F");

    /** 无锚点事件（客户端侧）的类键：本版客户端 jar 里没有对应调用点，缺的是成员锚点。 */
    public static final Key NO_ANCHOR_CLIENT = Key.ofClass("net/minecraft/client/Minecraft");

    /** 无锚点事件（服务端/生命周期）的类键：本版客户端 jar 里没有对应调用点。 */
    public static final Key NO_ANCHOR_SERVER = Key.ofClass("net/minecraft/server/MinecraftServer");

    /** 名字 → 键；启动自证与用例都按这张表逐条走。 */
    private static final Map<String, Key> DECLARED = declaredMap();

    /** 事件内部名 → 声明名（表里 {@code event} 列用的就是事件内部名）。 */
    private static final Map<String, String> DECLARED_EVENTS = declaredEventMap();

    // ------------------------------------------------------------------ 数据形态

    /** 一个锚点键：mojmap 的「类#成员 + 描述符」；类键的成员名与描述符都为空串。 */
    public record Key(String owner, String member, String descriptor) {

        public Key {
            Objects.requireNonNull(owner, "anchor.owner");
            Objects.requireNonNull(member, "anchor.member");
            Objects.requireNonNull(descriptor, "anchor.descriptor");
            if (owner.isBlank() || owner.indexOf('.') >= 0) {
                throw new IllegalArgumentException("锚点的类名必须是 mojmap 的内部名（斜杠形态），收到「" + owner + "」");
            }
            boolean classKey = member.isEmpty() && descriptor.isEmpty();
            boolean memberKey = !member.isEmpty() && descriptor.startsWith("(") && descriptor.indexOf(')') > 0;
            if (!classKey && !memberKey) {
                throw new IllegalArgumentException("锚点「" + owner + "#" + member + descriptor
                        + "」不成立：要么类键（成员名与描述符都空），要么「成员名 + (描述符)」都给齐");
            }
        }

        /** 一个类锚点（不带成员）。 */
        public static Key ofClass(String ownerInternalName) {
            return new Key(ownerInternalName, "", "");
        }

        /** 一个成员锚点：{@code owner#member} 与描述符分两段给。 */
        public static Key method(String ownerAndMember, String memberDescriptor) {
            int hash = ownerAndMember.indexOf('#');
            if (hash <= 0 || hash == ownerAndMember.length() - 1) {
                throw new IllegalArgumentException("成员锚点要写成「类#成员」：收到「" + ownerAndMember + "」");
            }
            return new Key(ownerAndMember.substring(0, hash), ownerAndMember.substring(hash + 1), memberDescriptor);
        }

        public boolean isClass() {
            return member.isEmpty();
        }

        /** 人读的一行：类键是类名，成员键是「类#成员(描述符)」。 */
        public String display() {
            return isClass() ? owner : owner + "#" + member + descriptor;
        }
    }

    /** 某个版本里解析出来的中转名（类键的成员名与描述符为空）。 */
    public record Target(String owner, String member, String descriptor) {

        public Target {
            Objects.requireNonNull(owner, "target.owner");
            Objects.requireNonNull(member, "target.member");
            Objects.requireNonNull(descriptor, "target.descriptor");
        }

        /** 解析表里的 {@code owner#name(desc)} / {@code owner} 两种写法。 */
        static Target parse(String text) {
            int hash = text.indexOf('#');
            if (hash < 0) {
                return new Target(text, "", "");
            }
            int paren = text.indexOf('(', hash);
            if (paren < 0) {
                throw new IllegalArgumentException("表里的落点不是「类#成员(描述符)」：「" + text + "」");
            }
            return new Target(text.substring(0, hash), text.substring(hash + 1, paren), text.substring(paren));
        }

        public boolean isClass() {
            return member.isEmpty();
        }

        /** {@code net/minecraft/class_1309#method_5643(...)Z}；类键只有类名。 */
        public String text() {
            return isClass() ? owner : owner + "#" + member + descriptor;
        }

        /** {@code Class.forName} 要的点分形态。 */
        public String dottedOwner() {
            return owner.replace('/', '.');
        }
    }

    /** 一次查询的结局（三种，见类注释；没有第四种）。{@code subject} 是被问的那个键或事件。 */
    public sealed interface Answer {

        String version();

        String subject();

        /** 解析成功：{@code target} 是这一版的中转名，{@code evidence} 是表里那一行指回的上游行。 */
        record Resolved(String version, String subject, Target target, String evidence) implements Answer {}

        /** 表里没有这一版：没查，不是没有。 */
        record Uncovered(String version, String subject, String code, String detail) implements Answer {}

        /** 这一版在表里，但这个事件/签名没有落点。 */
        record Absent(String version, String subject, String code, String detail) implements Answer {}
    }

    private GameAnchors() {}

    // ------------------------------------------------------------------ 对外入口

    /** 本层声明过的锚点（名字 → 键，按声明顺序）。 */
    public static Map<String, Key> declared() {
        return DECLARED;
    }

    /** 本层声明过的事件（事件内部名 → 名字）。 */
    public static Map<String, String> declaredEvents() {
        return DECLARED_EVENTS;
    }

    /** 某个键在某个版本上的结局：这一版**有没有这条签名**、它的中转名是什么。 */
    public static Answer of(String version, Key key) {
        Objects.requireNonNull(key, "anchor.key");
        Table loaded = table();
        if (!loaded.covered(version)) {
            return notCovered(version, key.display(), loaded);
        }
        Optional<Row> row = loaded.byKey(version, key.display());
        if (row.isEmpty()) {
            return new Answer.Absent(version, key.display(), NO_TARGET,
                    "锚点表里没有 " + version + " 的这条签名（这一版登记了事件 " + loaded.events(version).size()
                            + " 条）：先看它是不是换了签名，别拿别的版本顶上");
        }
        return resolved(version, key.display(), row.get());
    }

    /** 某个事件在某个版本上的落点：**同一份模组代码、不同版本得到不同的落点**，就是这张表存在的理由。 */
    public static Answer eventTarget(String version, String eventInternalName) {
        if (eventInternalName == null || eventInternalName.isBlank()) {
            throw new IllegalArgumentException("事件名不能为空");
        }
        Table loaded = table();
        if (!loaded.covered(version)) {
            return notCovered(version, eventInternalName, loaded);
        }
        Optional<Row> row = loaded.byEvent(version, eventInternalName);
        if (row.isEmpty()) {
            return new Answer.Absent(version, eventInternalName, NO_TARGET,
                    "锚点表里没有 " + version + " 的事件「" + eventInternalName + "」（这一版登记了 "
                            + loaded.events(version) + "）");
        }
        return resolved(version, eventInternalName, row.get());
    }

    /**
     * 解析不出来就带码抛（并记一条门面缺口）：给「解析不出来也得有个数」的调用方用。
     */
    public static Target require(String version, Key key) {
        return switch (of(version, key)) {
            case Answer.Resolved resolved -> resolved.target();
            case Answer.Uncovered uncovered -> throw refuseAnchor(version, key.display(), uncovered.code(), uncovered.detail());
            case Answer.Absent absent -> throw refuseAnchor(version, key.display(), absent.code(), absent.detail());
        };
    }

    /** 同上，按事件问。 */
    public static Target requireEvent(String version, String eventInternalName) {
        return switch (eventTarget(version, eventInternalName)) {
            case Answer.Resolved resolved -> resolved.target();
            case Answer.Uncovered uncovered ->
                    throw refuseAnchor(version, eventInternalName, uncovered.code(), uncovered.detail());
            case Answer.Absent absent -> throw refuseAnchor(version, eventInternalName, absent.code(), absent.detail());
        };
    }

    /**
     * 启动自证：逐条问本层声明的事件在目标版本上落在哪，返回要打进日志的行。
     *
     * <p>第一条永远是汇总（{@code events/resolved/unresolved}），其后每条未解析的事件一行带码。
     * 失败同时进 {@link HostBridge#recordGap}，于是它也会出现在「本次加载我们放弃了什么」那一节。
     *
     * <p>本方法**不抛**：自证失败不该让游戏起不来，但也不许无声——每次失败都变成带码的行与缺口。
     */
    public static List<String> selfEvidence(String version) {
        List<String> lines = new ArrayList<>();
        if (version == null || version.isBlank()) {
            lines.add("anchors skipped reason=no-version —— 没有目标版本就不解析锚点（不拿别的版本的表顶上）");
            return lines;
        }
        int resolved = 0;
        for (Map.Entry<String, String> entry : DECLARED_EVENTS.entrySet()) {
            String event = entry.getKey();
            Answer answer;
            try {
                answer = eventTarget(version, event);
            } catch (RuntimeException defect) {
                String detail = "解析器抛出 " + defect.getClass().getSimpleName() + "：" + defect.getMessage();
                lines.add(unresolvedLine(entry.getValue(), version, NO_TARGET, detail));
                HostBridge.recordGap(NO_TARGET, "anchor:" + entry.getValue(), detail, HostBridge.ATTRIBUTION_OURS);
                continue;
            }
            switch (answer) {
                case Answer.Resolved ignored -> resolved++;
                case Answer.Uncovered uncovered -> {
                    lines.add(unresolvedLine(entry.getValue(), version, uncovered.code(), uncovered.detail()));
                    HostBridge.recordGap(uncovered.code(), "anchor:" + entry.getValue(), uncovered.detail(),
                            HostBridge.ATTRIBUTION_OURS);
                }
                case Answer.Absent absent -> {
                    lines.add(unresolvedLine(entry.getValue(), version, absent.code(), absent.detail()));
                    HostBridge.recordGap(absent.code(), "anchor:" + entry.getValue(), absent.detail(),
                            HostBridge.ATTRIBUTION_OURS);
                }
            }
        }
        lines.add(0, "anchors version=" + version + " events=" + DECLARED_EVENTS.size()
                + " resolved=" + resolved + " unresolved=" + (DECLARED_EVENTS.size() - resolved));
        return lines;
    }

    // ------------------------------------------------------------------ 表

    /** 表里的一行（列序与 {@link #COLUMNS} 一致）。 */
    record Row(String version, String loader, String event, String owner, String name, String desc,
               String target, String evidence, String note) {

        Target parsedTarget() {
            return Target.parse(target);
        }
    }

    private static final class Table {

        private final Map<String, Map<String, Row>> byEvent = new LinkedHashMap<>();
        private final Map<String, Map<String, Row>> byKey = new LinkedHashMap<>();

        private Table(List<Row> rows) {
            for (Row row : rows) {
                byEvent.computeIfAbsent(row.version(), ignored -> new LinkedHashMap<>()).put(row.event(), row);
                byKey.computeIfAbsent(row.version(), ignored -> new LinkedHashMap<>())
                        .put(keyOf(row), row);
            }
        }

        private static String keyOf(Row row) {
            return row.name().isEmpty() ? row.owner() : row.owner() + "#" + row.name() + row.desc();
        }

        boolean covered(String version) {
            return byEvent.containsKey(version);
        }

        Set<String> versions() {
            return byEvent.keySet();
        }

        Set<String> events(String version) {
            return new LinkedHashSet<>(byEvent.getOrDefault(version, Map.of()).keySet());
        }

        Optional<Row> byEvent(String version, String event) {
            return Optional.ofNullable(byEvent.getOrDefault(version, Map.of()).get(event));
        }

        Optional<Row> byKey(String version, String key) {
            return Optional.ofNullable(byKey.getOrDefault(version, Map.of()).get(key));
        }
    }

    private static volatile Table loaded;

    private static Table table() {
        Table ready = loaded;
        if (ready != null) {
            return ready;
        }
        synchronized (GameAnchors.class) {
            if (loaded == null) {
                loaded = read();
            }
            return loaded;
        }
    }

    private static Table read() {
        List<Row> rows = new ArrayList<>();
        try (InputStream stream = GameAnchors.class.getResourceAsStream(TABLE)) {
            if (stream == null) {
                throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": 随包的锚点表 " + TABLE
                        + " 读不到——没有这张表就没有任何锚点结论（不拿别的来源顶上）");
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String header = reader.readLine();
                if (header == null) {
                    throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": " + TABLE + " 是空文件");
                }
                List<String> columns = List.of(header.split("\t", -1));
                if (!columns.equals(COLUMNS)) {
                    throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": " + TABLE + " 的表头是 " + columns
                            + "，不是 " + COLUMNS + "——列序变了就是另一套格式");
                }
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    if (line.isBlank()) {
                        continue;
                    }
                    String[] parts = line.split("\t", -1);
                    if (parts.length != COLUMNS.size()) {
                        throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": " + TABLE + " 有一行列数不对：「"
                                + line + "」");
                    }
                    rows.add(new Row(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6],
                            parts[7], parts[8]));
                }
            }
        } catch (IOException unreadable) {
            HostBridge.recordGap(VERSION_NOT_IN_TABLE, "anchor-table", TABLE + " 读不出来：" + unreadable,
                    HostBridge.ATTRIBUTION_OURS);
            throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": " + TABLE + " 读不出来（" + unreadable + "）",
                    unreadable);
        }
        if (rows.isEmpty()) {
            throw new IllegalStateException(VERSION_NOT_IN_TABLE + ": " + TABLE + " 一行数据都没有");
        }
        return new Table(rows);
    }

    // ------------------------------------------------------------------ 结局构造

    private static Answer resolved(String version, String subject, Row row) {
        if (EMPTY.equals(row.target())) {
            return new Answer.Absent(version, subject, NO_TARGET,
                    "表里登记这一版没有落点" + (row.note().isBlank() ? "" : "：" + row.note())
                            + "（证据行 " + row.evidence() + "）");
        }
        return new Answer.Resolved(version, subject, row.parsedTarget(), row.evidence());
    }

    private static Answer notCovered(String version, String subject, Table loaded) {
        return new Answer.Uncovered(version, subject, VERSION_NOT_IN_TABLE,
                "锚点表里没有版本 " + version + "（表内版本=" + loaded.versions()
                        + "）：这是「加载器没这一版的数据、没查」，不是「这一版没有这个事件」，更不是模组的问题");
    }

    private static String unresolvedLine(String name, String version, String code, String detail) {
        return "anchor-unresolved name=" + name + " version=" + version + " code=" + code + " detail=" + detail;
    }

    private static IllegalStateException refuseAnchor(String version, String subject, String code, String detail) {
        HostBridge.recordGap(code, "anchor:" + subject, detail, HostBridge.ATTRIBUTION_OURS);
        return new IllegalStateException(code + ": 锚点 " + subject + " 在 " + version + " 上解析不到——" + detail);
    }

    /** 构建「名字 → 键」；对外只经 {@link #declared()} 读字段，不许两个入口各建一遍。 */
    private static Map<String, Key> declaredMap() {
        Map<String, Key> table = new LinkedHashMap<>();
        table.put("key-press", KEY_PRESS);
        table.put("entity-join-level", ENTITY_JOIN_LEVEL);
        table.put("item-tooltip", ITEM_TOOLTIP);
        table.put("living-attack", LIVING_ATTACK);
        table.put("level-unload", LEVEL_UNLOAD);
        table.put("level-clear", LEVEL_CLEAR);
        table.put("explosion-start", EXPLOSION_START);
        table.put("player-respawn", PLAYER_RESPAWN);
        table.put("player-logged-in", PLAYER_LOGGED_IN);
        table.put("gui-render", GUI_RENDER);
        table.put("chunk-watch", CHUNK_WATCH);
        table.put("chunk-unwatch", CHUNK_UNWATCH);
        table.put("vanilla-entity", VANILLA_ENTITY);
        table.put("vanilla-pose", VANILLA_POSE);
        table.put("vanilla-dimensions", VANILLA_DIMENSIONS);
        table.put("eye-height", EYE_HEIGHT);
        return Map.copyOf(table);
    }

    /** 构建「事件 → 名字」；对外只经 {@link #declaredEvents()} 读字段。 */
    private static Map<String, String> declaredEventMap() {
        Map<String, String> table = new LinkedHashMap<>();
        table.put("net/minecraftforge/client/event/InputEvent$Key", "key-press");
        table.put("net/minecraftforge/event/entity/EntityJoinLevelEvent", "entity-join-level");
        table.put("net/minecraftforge/event/entity/player/ItemTooltipEvent", "item-tooltip");
        table.put("net/minecraftforge/event/entity/living/LivingAttackEvent", "living-attack");
        table.put("net/minecraftforge/event/level/LevelEvent$Unload", "level-unload");
        table.put("net/minecraftforge/event/level/LevelEvent$Unload#clear", "level-clear");
        table.put("net/minecraftforge/event/world/ExplosionEvent$Start", "explosion-start");
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$Clone", "player-respawn");
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$PlayerLoggedInEvent", "player-logged-in");
        table.put("net/minecraftforge/client/event/RenderGuiOverlayEvent", "gui-render");
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$StartTracking", "chunk-watch");
        table.put("net/minecraftforge/event/entity/player/PlayerEvent$StopTracking", "chunk-unwatch");
        return Map.copyOf(table);
    }
}
