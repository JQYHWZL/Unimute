package net.minecraftforge.event;

import dev.unimute.failure.HostCodes;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.class_1263;
import net.minecraft.class_1266;
import net.minecraft.class_1268;
import net.minecraft.class_1269;
import net.minecraft.class_1271;
import net.minecraft.class_1297;
import net.minecraft.class_1299;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1311;
import net.minecraft.class_1315;
import net.minecraft.class_1429;
import net.minecraft.class_1538;
import net.minecraft.class_1542;
import net.minecraft.class_161;
import net.minecraft.class_1642;
import net.minecraft.class_1657;
import net.minecraft.class_167;
import net.minecraft.class_1676;
import net.minecraft.class_1684;
import net.minecraft.class_1799;
import net.minecraft.class_1836;
import net.minecraft.class_1838;
import net.minecraft.class_1917;
import net.minecraft.class_1923;
import net.minecraft.class_1927;
import net.minecraft.class_1928;
import net.minecraft.class_1936;
import net.minecraft.class_1937;
import net.minecraft.class_1952;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2244;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_2371;
import net.minecraft.class_2424;
import net.minecraft.class_239;
import net.minecraft.class_243;
import net.minecraft.class_2487;
import net.minecraft.class_2561;
import net.minecraft.class_2680;
import net.minecraft.class_2818;
import net.minecraft.class_29;
import net.minecraft.class_2960;
import net.minecraft.class_2975;
import net.minecraft.class_3193;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3302;
import net.minecraft.class_3324;
import net.minecraft.class_3414;
import net.minecraft.class_3419;
import net.minecraft.class_3730;
import net.minecraft.class_3746;
import net.minecraft.class_3956;
import net.minecraft.class_4048;
import net.minecraft.class_4050;
import net.minecraft.class_52;
import net.minecraft.class_5268;
import net.minecraft.class_5321;
import net.minecraft.class_5350;
import net.minecraft.class_5425;
import net.minecraft.class_5455;
import net.minecraft.class_5483;
import net.minecraft.class_5819;
import net.minecraft.class_6012;
import net.minecraft.class_6880;
import net.minecraft.class_7157;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.brewing.PlayerBrewedPotionEvent;
import net.minecraftforge.event.brewing.PotionBrewEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingPackSizeEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.living.ZombieEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.ArrowNockEvent;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PermissionsChangedEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerFlyableFallEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.event.entity.player.SleepingLocationCheckEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.event.level.AlterGroundEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkTicketLevelUpdatedEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.event.level.SaplingGrowTreeEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.Event.Result;
import net.minecraftforge.fml.LogicalSide;

/**
 * 上游 {@code net/minecraftforge/event/ForgeEventFactory}（Forge 47.4.28，
 * {@code forge-1.20.1-47.4.28-sources.jar} 原文 998 行）。
 *
 * upstream: forge-1.20.1-47.4.28-sources.jar net/minecraftforge/event/ForgeEventFactory.java
 *
 * <h2>它是干什么的</h2>
 *
 * <p>原版代码在「要做某个决定」的地方，Forge 换成了这里的一个静态方法：构造事件、投到
 * {@code MinecraftForge.EVENT_BUS}、再把事件上的结果折回原版要的返回值。所以这些方法的返回值<b>
 * 没有一个是「我们的策略」</b>——它们全是上游写死的那条折算规则。这也正是它们的价值：
 * 没有监听器时事件保持默认值，折算出来就是<b>入参原值</b>，那是一个真答案，不是占位。
 *
 * <h2>本类落地口径（三栏）</h2>
 *
 * <ul>
 *   <li><b>真实现</b>：所有构造 + 投递 + 折算都是照上游逐行翻的，原版成员调用已按三列 tiny 换成
 *       intermediary 名（{@code m_8055_} → {@code method_8320} 这一类），事件类型与构造器与本仓的垫片
 *       一一对上；</li>
 *   <li><b>上游本来也无操作</b>：只有 {@code onExplosionDetonate} 里那段被注释掉的实体过滤——
 *       上游把它注释掉了，我们原样保留注释与行为（不预先过滤，注入的是整张表）；</li>
 *   <li><b>未实现（带码抛）</b>：{@code gatherCapabilities} 一族。能力系统的根不在这一步：
 *       我们的 {@code CapabilityDispatcher} 能转发查询、能序列化，但「谁在什么时候把能力挂到实体上」
 *       这条装配还没接（{@code AttachCapabilitiesEvent} 目前没有任何派发点）。这里返回 {@code null}
 *       会让模组读到「这个实体没有能力」——那是假值且不会报错，所以抛 {@code CAPABILITIES_UNSUPPORTED}。</li>
 * </ul>
 *
 * <h2>两处「按上游默认值作答」的地方（登记为缺口，不是假值）</h2>
 *
 * <ul>
 *   <li>{@code onItemExpire}：上游问 {@code IForgeItem#getEntityLifespan(ItemStack, Level)}，
 *       它在上游是 {@code default} 且默认返回 {@code 6000}。我们的 {@code IForgeItem} 垫片上还没有这个方法
 *       （extensions 那一批的补全项目），所以这里答 6000——<b>对没覆写该方法的物品这正是真值</b>，
 *       覆写了它的模组会拿到 6000；</li>
 *   <li>{@code fireSleepingLocationCheck}：上游问 {@code IForgeBlock#isBed}，默认实现是
 *       {@code self() instanceof BedBlock}。我们直接判 {@code 方块 instanceof BedBlock}，
 *       这对全部原版床与未覆写该扩展的模组方块是真值。</li>
 * </ul>
 *
 * <p>两处都是「按上游默认实现答」，覆写者会失真，已登记；补全 extensions 之后要改成真实委派。
 *
 * <p><b>与模组的优先级</b>：本类是我们<b>主路径上的实现</b>——我们自己的宿主代码会直接调用它；
 * 模组若自带同名类，那一份仍可覆盖（一个名字一个定义者），但本类不是兜底。
 */
public class ForgeEventFactory {

    // ---------------------------------------------------------------- 放置

    public static boolean onMultiBlockPlace(class_1297 entity, List<BlockSnapshot> blockSnapshots,
            class_2350 direction) {
        BlockSnapshot snap = blockSnapshots.get(0);
        class_2680 placedAgainst = snap.getLevel()
                .method_8320(snap.getPos().method_10093(direction.method_10153()));
        BlockEvent.EntityMultiPlaceEvent event =
                new BlockEvent.EntityMultiPlaceEvent(blockSnapshots, placedAgainst, entity);
        return MinecraftForge.EVENT_BUS.post(event);
    }

    public static boolean onBlockPlace(class_1297 entity, BlockSnapshot blockSnapshot, class_2350 direction) {
        class_2680 placedAgainst = blockSnapshot.getLevel()
                .method_8320(blockSnapshot.getPos().method_10093(direction.method_10153()));
        BlockEvent.EntityPlaceEvent event =
                new BlockEvent.EntityPlaceEvent(blockSnapshot, placedAgainst, entity);
        return MinecraftForge.EVENT_BUS.post(event);
    }

    public static BlockEvent.NeighborNotifyEvent onNeighborNotify(class_1937 level, class_2338 pos,
            class_2680 state, EnumSet<class_2350> notifiedSides, boolean forceRedstoneUpdate) {
        BlockEvent.NeighborNotifyEvent event =
                new BlockEvent.NeighborNotifyEvent(level, pos, state, notifiedSides, forceRedstoneUpdate);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static boolean doPlayerHarvestCheck(class_1657 player, class_2680 state, boolean success) {
        PlayerEvent.HarvestCheck event = new PlayerEvent.HarvestCheck(player, state, success);
        MinecraftForge.EVENT_BUS.post(event);
        return event.canHarvest();
    }

    /** 上游：被取消时返回 {@code -1}（原版据此判「别挖了」），否则返回事件里改过的速度。 */
    public static float getBreakSpeed(class_1657 player, class_2680 state, float original, class_2338 pos) {
        PlayerEvent.BreakSpeed event = new PlayerEvent.BreakSpeed(player, state, original, pos);
        return MinecraftForge.EVENT_BUS.post(event) ? -1 : event.getNewSpeed();
    }

    public static void onPlayerDestroyItem(class_1657 player, class_1799 stack, class_1268 hand) {
        MinecraftForge.EVENT_BUS.post(new PlayerDestroyItemEvent(player, stack, hand));
    }

    // ---------------------------------------------------------------- 生成

    public static boolean checkSpawnPlacements(class_1299<?> entityType, class_5425 level,
            class_3730 spawnType, class_2338 pos, class_5819 random, boolean defaultResult) {
        MobSpawnEvent.SpawnPlacementCheck event =
                new MobSpawnEvent.SpawnPlacementCheck(entityType, level, spawnType, pos, random, defaultResult);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResult() == Result.DEFAULT ? defaultResult : event.getResult() == Result.ALLOW;
    }

    public static boolean checkSpawnPosition(class_1308 mob, class_5425 level, class_3730 spawnType) {
        MobSpawnEvent.PositionCheck event = new MobSpawnEvent.PositionCheck(mob, level, spawnType, null);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() == Result.DEFAULT) {
            return mob.method_5979(level, spawnType) && mob.method_5957(level);
        }
        return event.getResult() == Result.ALLOW;
    }

    /**
     * 刷怪笼版的检查：原版刷怪笼在<b>写了自己的刷怪规则</b>时不去问 {@code Mob#checkSpawnRules}，
     * 所以这里的分支是 {@code spawnData.getCustomSpawnRules().isPresent() || mob.checkSpawnRules(...)}。
     * 这不是优化，是与原版逐字对齐的短路。
     */
    public static boolean checkSpawnPositionSpawner(class_1308 mob, class_5425 level, class_3730 spawnType,
            class_1952 spawnData, class_1917 spawner) {
        MobSpawnEvent.PositionCheck event = new MobSpawnEvent.PositionCheck(mob, level, spawnType, null);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getResult() == Result.DEFAULT) {
            return (spawnData.method_38097().isPresent() || mob.method_5979(level, spawnType))
                    && mob.method_5957(level);
        }
        return event.getResult() == Result.ALLOW;
    }

    /**
     * 生成结束处的钩子：投递 {@code FinalizeSpawn}，未取消时再真调一次 {@code Mob#finalizeSpawn}
     * （用事件上可能被改过的难度/类型/数据/标签）。
     *
     * <p>被取消返回 {@code null}；返回值不代表实体一定会进世界。
     */
    public static class_1315 onFinalizeSpawn(class_1308 mob, class_5425 level, class_1266 difficulty,
            class_3730 spawnType, class_1315 spawnData, class_2487 spawnTag) {
        MobSpawnEvent.FinalizeSpawn event = new MobSpawnEvent.FinalizeSpawn(mob, level,
                mob.method_23317(), mob.method_23318(), mob.method_23321(),
                difficulty, spawnType, spawnData, spawnTag, null);
        boolean cancel = MinecraftForge.EVENT_BUS.post(event);
        if (!cancel) {
            return mob.method_5943(level, event.getDifficulty(), event.getSpawnType(),
                    event.getSpawnData(), event.getSpawnTag());
        }
        return null;
    }

    /** 刷怪笼专用：返回事件本身（未取消）或 {@code null}（取消）。 */
    public static MobSpawnEvent.FinalizeSpawn onFinalizeSpawnSpawner(class_1308 mob, class_5425 level,
            class_1266 difficulty, class_1315 spawnData, class_2487 spawnTag, class_1917 spawner) {
        MobSpawnEvent.FinalizeSpawn event = new MobSpawnEvent.FinalizeSpawn(mob, level,
                mob.method_23317(), mob.method_23318(), mob.method_23321(),
                difficulty, class_3730.field_16469, spawnData, spawnTag, spawner);
        boolean cancel = MinecraftForge.EVENT_BUS.post(event);
        return cancel ? null : event;
    }

    public static Result canEntityDespawn(class_1308 entity, class_5425 level) {
        MobSpawnEvent.AllowDespawn event = new MobSpawnEvent.AllowDespawn(entity, level);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResult();
    }

    // ---------------------------------------------------------------- 物品 / 经验 / 名字

    public static int getItemBurnTime(class_1799 itemStack, int burnTime, class_3956<?> recipeType) {
        FurnaceFuelBurnTimeEvent event = new FurnaceFuelBurnTimeEvent(itemStack, burnTime, recipeType);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getBurnTime();
    }

    public static int getExperienceDrop(class_1309 entity, class_1657 attackingPlayer, int originalExperience) {
        LivingExperienceDropEvent event =
                new LivingExperienceDropEvent(entity, attackingPlayer, originalExperience);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return 0;
        }
        return event.getDroppedExperience();
    }

    public static int getMaxSpawnPackSize(class_1308 entity) {
        LivingPackSizeEvent event = new LivingPackSizeEvent(entity);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResult() == Result.ALLOW ? event.getMaxPackSize() : entity.method_5945();
    }

    public static class_2561 getPlayerDisplayName(class_1657 player, class_2561 username) {
        PlayerEvent.NameFormat event = new PlayerEvent.NameFormat(player, username);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getDisplayname();
    }

    public static class_2561 getPlayerTabListDisplayName(class_1657 player) {
        PlayerEvent.TabListNameFormat event = new PlayerEvent.TabListNameFormat(player);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getDisplayName();
    }

    // ---------------------------------------------------------------- 方块 / 流体

    public static class_2680 fireFluidPlaceBlockEvent(class_1936 level, class_2338 pos, class_2338 liquidPos,
            class_2680 state) {
        BlockEvent.FluidPlaceBlockEvent event =
                new BlockEvent.FluidPlaceBlockEvent(level, pos, liquidPos, state);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getNewState();
    }

    public static ItemTooltipEvent onItemTooltip(class_1799 itemStack, class_1657 entityPlayer,
            List<class_2561> list, class_1836 flags) {
        ItemTooltipEvent event = new ItemTooltipEvent(itemStack, entityPlayer, list, flags);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static ZombieEvent.SummonAidEvent fireZombieSummonAid(class_1642 zombie, class_1937 level, int x, int y,
            int z, class_1309 attacker, double summonChance) {
        ZombieEvent.SummonAidEvent summonEvent =
                new ZombieEvent.SummonAidEvent(zombie, level, x, y, z, attacker, summonChance);
        MinecraftForge.EVENT_BUS.post(summonEvent);
        return summonEvent;
    }

    public static boolean onEntityStruckByLightning(class_1297 entity, class_1538 bolt) {
        return MinecraftForge.EVENT_BUS.post(new EntityStruckByLightningEvent(entity, bolt));
    }

    public static int onItemUseStart(class_1309 entity, class_1799 item, int duration) {
        LivingEntityUseItemEvent event = new LivingEntityUseItemEvent.Start(entity, item, duration);
        return MinecraftForge.EVENT_BUS.post(event) ? -1 : event.getDuration();
    }

    public static int onItemUseTick(class_1309 entity, class_1799 item, int duration) {
        LivingEntityUseItemEvent event = new LivingEntityUseItemEvent.Tick(entity, item, duration);
        return MinecraftForge.EVENT_BUS.post(event) ? -1 : event.getDuration();
    }

    public static boolean onUseItemStop(class_1309 entity, class_1799 item, int duration) {
        return MinecraftForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Stop(entity, item, duration));
    }

    public static class_1799 onItemUseFinish(class_1309 entity, class_1799 item, int duration,
            class_1799 result) {
        LivingEntityUseItemEvent.Finish event =
                new LivingEntityUseItemEvent.Finish(entity, item, duration, result);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResultStack();
    }

    // ---------------------------------------------------------------- 玩家追踪 / 存档

    public static void onStartEntityTracking(class_1297 entity, class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.StartTracking(player, entity));
    }

    public static void onStopEntityTracking(class_1297 entity, class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.StopTracking(player, entity));
    }

    public static void firePlayerLoadingEvent(class_1657 player, File playerDirectory, String uuidString) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.LoadFromFile(player, playerDirectory, uuidString));
    }

    public static void firePlayerSavingEvent(class_1657 player, File playerDirectory, String uuidString) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.SaveToFile(player, playerDirectory, uuidString));
    }

    /**
     * 存档目录版的重载。
     *
     * <p>它要问 {@code PlayerDataStorage#getPlayerDataFolder()}——那个成员<b>不原版</b>，是 Forge 用补丁
     * 加在 {@code PlayerDataStorage} 上的（我们的补丁面表 {@code ForgeVanillaPatchTable} 里也登记了它）。
     * 我们的编译视图是未打补丁的 intermediary jar，所以这里按名字反射取它；补丁没生效时退到原版的
     * {@code playerDir} 字段（{@code field_144}，私有 {@code final File}）——两者是同一个值，
     * 只是前者在补丁生效时是公开入口。两条都取不到才带 {@code PATCH_SURFACE_ABSENT} 抛，不猜一个目录。
     */
    public static void firePlayerLoadingEvent(class_1657 player, class_29 playerFileData, String uuidString) {
        MinecraftForge.EVENT_BUS.post(
                new PlayerEvent.LoadFromFile(player, playerDataFolder(playerFileData), uuidString));
    }

    private static File playerDataFolder(class_29 playerFileData) {
        Object value = readMember(playerFileData, "getPlayerDataFolder");
        if (value == null) {
            value = readMember(playerFileData, "field_144");
        }
        if (value instanceof File file) {
            return file;
        }
        throw new UnsupportedOperationException(
                HostCodes.PATCH_SURFACE_ABSENT + ": PlayerDataStorage 上既没有 getPlayerDataFolder()（Forge 补丁加的），"
                        + "也没有原版字段 field_144（playerDir），所以这条投递点拿不到存档目录。"
                        + "另一条重载 firePlayerLoadingEvent(Player, File, String) 不受影响。");
    }

    /**

     * 按名字取一个成员的值。**三种结局必须分开**，这是本方法存在的全部理由：
     *
     * <ul>
     *   <li><b>这个类上确实没有这个名字</b>（{@code NoSuchMethodException} 且 {@code NoSuchFieldException}）：
     *       返回 {@code null}，调用方按「这条补丁没生效」退回另一条路——补丁面表与真字节码对不上是合法形态，
     *       不是错误；</li>
     *   <li><b>取到了、但那个成员自己抛了</b>（{@code InvocationTargetException}）：带
     *       {@link HostCodes#SHIM_PATCH_MEMBER_INVOKE} 抛，并把远端首帧带出来。上游是<b>直接调用同一个成员</b>，
     *       异常本来会原样冒过这一层；吞成 {@code null} 等于把「游戏自己的状态坏了」改写成「这条补丁不存在」，
     *       于是归因、原因与修复方向全错；</li>
     *   <li><b>取到了但没有访问权限</b>（{@code IllegalAccessException}）：同一个码抛——那是我们这层反射写错了，
     *       不是游戏或模组的事实。</li>
     * </ul>
     *
     * <p>包内可见（不是 {@code private}）只为一件事：让用例能直接喂一个「成员抛异常」的对象，
     * 因为能触发它的真实路径要整条存档加载链。
     */
    static Object readMember(Object target, String name) {
        try {
            Method method = target.getClass().getMethod(name);
            try {
                return method.invoke(target);
            } catch (InvocationTargetException thrownByTarget) {
                throw invokeFailed(target, name, thrownByTarget.getCause(), null);
            } catch (IllegalAccessException notAccessible) {
                throw invokeFailed(target, name, notAccessible, notAccessible);
            }
        } catch (NoSuchMethodException absent) {
            try {
                java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException gone) {
                return null;
            } catch (IllegalAccessException notAccessible) {
                throw invokeFailed(target, name, notAccessible, notAccessible);
            }
        }
    }

    /**
     * 反射这一层失败时的唯一出口：带码 + 原因原文 + 远端首帧，绝不退成「成员不存在」。
     *
     * <p>原因原文与首帧两样都要：原文说「为什么」（游戏自己的 getter 抛了什么），首帧说「在哪」。
     * 只给首帧时，读日志的人知道位置却不知道原因，还得自己回去翻上游代码。
     */
    private static IllegalStateException invokeFailed(Object target, String name, Throwable cause, Throwable wrapper) {
        StackTraceElement[] frames = cause == null ? new StackTraceElement[0] : cause.getStackTrace();
        String firstFrame = frames.length == 0 ? "（无栈帧）" : frames[0].toString();
        String reason = cause == null
                ? "（没有原始异常）"
                : cause.getClass().getName() + ": " + cause.getMessage();
        return new IllegalStateException(
                HostCodes.SHIM_PATCH_MEMBER_INVOKE + ": 反射取 " + target.getClass().getName() + "#" + name
                        + " 取到了但调用失败，原因=" + reason + "，首帧=" + firstFrame
                        + "。这不是「补丁成员不存在」（那一种返回 null 让调用方退回另一条路）",
                wrapper == null ? cause : wrapper);
    }

    // ---------------------------------------------------------------- 工具 / 骨粉 / 桶 / 声音

    public static class_2680 onToolUse(class_2680 originalState, class_1838 context, ToolAction toolAction,
            boolean simulate) {
        BlockEvent.BlockToolModificationEvent event =
                new BlockEvent.BlockToolModificationEvent(originalState, context, toolAction, simulate);
        return MinecraftForge.EVENT_BUS.post(event) ? null : event.getFinalState();
    }

    /** 返回 {@code -1} 表示取消（原版据此认为这次骨粉白用了），{@code 1} 表示事件放行且做了，{@code 0} 表示没做。 */
    public static int onApplyBonemeal(class_1657 player, class_1937 level, class_2338 pos, class_2680 state,
            class_1799 stack) {
        BonemealEvent event = new BonemealEvent(player, level, pos, state, stack);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return -1;
        }
        if (event.getResult() == Result.ALLOW) {
            if (!level.field_9236) {
                stack.method_7934(1);
            }
            return 1;
        }
        return 0;
    }

    public static class_1271<class_1799> onBucketUse(class_1657 player, class_1937 level, class_1799 stack,
            class_239 target) {
        FillBucketEvent event = new FillBucketEvent(player, stack, level, target);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return new class_1271<>(class_1269.field_5814, stack);
        }

        if (event.getResult() == Result.ALLOW) {
            if (player.method_31549().field_7477) {
                return new class_1271<>(class_1269.field_5812, stack);
            }

            stack.method_7934(1);
            if (stack.method_7960()) {
                return new class_1271<>(class_1269.field_5812, event.getFilledBucket());
            }

            if (!player.method_31548().method_7394(event.getFilledBucket())) {
                player.method_7328(event.getFilledBucket(), false);
            }

            return new class_1271<>(class_1269.field_5812, stack);
        }
        return null;
    }

    public static PlayLevelSoundEvent.AtEntity onPlaySoundAtEntity(class_1297 entity,
            class_6880<class_3414> name, class_3419 category, float volume, float pitch) {
        PlayLevelSoundEvent.AtEntity event =
                new PlayLevelSoundEvent.AtEntity(entity, name, category, volume, pitch);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static PlayLevelSoundEvent.AtPosition onPlaySoundAtPosition(class_1937 level, double x, double y,
            double z, class_6880<class_3414> name, class_3419 category, float volume, float pitch) {
        PlayLevelSoundEvent.AtPosition event =
                new PlayLevelSoundEvent.AtPosition(level, new class_243(x, y, z), name, category, volume, pitch);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    // ---------------------------------------------------------------- 掉落物 / 拾取 / 骑乘 / 驯服

    /**
     * 物品实体的存活时长钩子。
     *
     * <p>上游写的是 {@code item.getItem().getEntityLifespan(item, level)}，那个方法在上游
     * {@code IForgeItem} 上是 {@code default}，默认 {@code 6000}。我们的 {@code IForgeItem} 垫片还没有它
     * （extensions 补全那一批的活），所以这里答上游默认值；覆写了它的模组会失真，已登记。
     */
    public static int onItemExpire(class_1542 entity, class_1799 item) {
        if (item.method_7960()) {
            return -1;
        }
        ItemExpireEvent event = new ItemExpireEvent(entity, entityLifespan(item));
        if (!MinecraftForge.EVENT_BUS.post(event)) {
            return -1;
        }
        return event.getExtraLife();
    }

    /** {@code IForgeItem#getEntityLifespan} 的上游默认实现值。 */
    private static int entityLifespan(class_1799 item) {
        return 6000;
    }

    public static int onItemPickup(class_1542 entityItem, class_1657 player) {
        Event event = new EntityItemPickupEvent(player, entityItem);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return -1;
        }
        return event.getResult() == Result.ALLOW ? 1 : 0;
    }

    public static boolean canMountEntity(class_1297 entityMounting, class_1297 entityBeingMounted,
            boolean isMounting) {
        boolean isCanceled = MinecraftForge.EVENT_BUS.post(new EntityMountEvent(entityMounting,
                entityBeingMounted, entityMounting.method_37908(), isMounting));

        if (isCanceled) {
            entityMounting.method_5641(entityMounting.method_23317(), entityMounting.method_23318(),
                    entityMounting.method_23321(), entityMounting.field_5982, entityMounting.field_6004);
            return false;
        }
        return true;
    }

    public static boolean onAnimalTame(class_1429 animal, class_1657 tamer) {
        return MinecraftForge.EVENT_BUS.post(new AnimalTameEvent(animal, tamer));
    }

    // ---------------------------------------------------------------- 睡觉 / 复活

    public static class_1657.class_1658 onPlayerSleepInBed(class_1657 player, Optional<class_2338> pos) {
        PlayerSleepInBedEvent event = new PlayerSleepInBedEvent(player, pos);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResultStatus();
    }

    public static void onPlayerWakeup(class_1657 player, boolean wakeImmediately, boolean updateLevel) {
        MinecraftForge.EVENT_BUS.post(new PlayerWakeUpEvent(player, wakeImmediately, updateLevel));
    }

    public static void onPlayerFall(class_1657 player, float distance, float multiplier) {
        MinecraftForge.EVENT_BUS.post(new PlayerFlyableFallEvent(player, distance, multiplier));
    }

    public static boolean onPlayerSpawnSet(class_1657 player, class_5321<class_1937> levelKey, class_2338 pos,
            boolean forced) {
        return MinecraftForge.EVENT_BUS.post(new PlayerSetSpawnEvent(player, levelKey, pos, forced));
    }

    public static void onPlayerClone(class_1657 player, class_1657 oldPlayer, boolean wasDeath) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(player, oldPlayer, wasDeath));
    }

    /**
     * 睡在床上的位置检查：三态里 {@code DEFAULT} 才回到原版判据
     * （{@code state.getBlock() instanceof BedBlock}，这正是上游 {@code IForgeBlock#isBed} 的默认实现）。
     */
    public static boolean fireSleepingLocationCheck(class_1309 player, class_2338 sleepingLocation) {
        SleepingLocationCheckEvent evt = new SleepingLocationCheckEvent(player, sleepingLocation);
        MinecraftForge.EVENT_BUS.post(evt);

        Result canContinueSleep = evt.getResult();
        if (canContinueSleep == Result.DEFAULT) {
            return player.method_18398().map(pos -> {
                class_2680 state = player.method_37908().method_8320(pos);
                return state.method_26204() instanceof class_2244;
            }).orElse(false);
        }
        return canContinueSleep == Result.ALLOW;
    }

    public static boolean fireSleepingTimeCheck(class_1657 player, Optional<class_2338> sleepingLocation) {
        SleepingTimeCheckEvent evt = new SleepingTimeCheckEvent(player, sleepingLocation);
        MinecraftForge.EVENT_BUS.post(evt);

        Result canContinueSleep = evt.getResult();
        if (canContinueSleep == Result.DEFAULT) {
            return !player.method_37908().method_8530();
        }
        return canContinueSleep == Result.ALLOW;
    }

    // ---------------------------------------------------------------- 爆炸 / 世界

    public static boolean onExplosionStart(class_1937 level, class_1927 explosion) {
        return MinecraftForge.EVENT_BUS.post(new ExplosionEvent.Start(level, explosion));
    }

    /**
     * 爆炸已发生、准备伤实体时投递。
     *
     * <p>上游在这里留了一段被注释掉的「只把真正会被伤到的实体留下」的过滤代码，并注明了启用条件。
     * <b>我们原样保留注释与行为</b>：预先替模组过滤等于改上游语义，而且那段过滤用到的
     * {@code getDistance}/{@code isImmuneToExplosions} 在 1.20.1 里已经换了名字，抄进来是抄错的版本。
     */
    public static void onExplosionDetonate(class_1937 level, class_1927 explosion, List<class_1297> list,
            double diameter) {
        MinecraftForge.EVENT_BUS.post(new ExplosionEvent.Detonate(level, explosion, list));
    }

    public static boolean onCreateWorldSpawn(class_1937 level, class_5268 settings) {
        return MinecraftForge.EVENT_BUS.post(new LevelEvent.CreateSpawnPosition(level, settings));
    }

    public static float onLivingHeal(class_1309 entity, float amount) {
        LivingHealEvent event = new LivingHealEvent(entity, amount);
        return MinecraftForge.EVENT_BUS.post(event) ? 0 : event.getAmount();
    }

    // ---------------------------------------------------------------- 酿造

    public static boolean onPotionAttemptBrew(class_2371<class_1799> stacks) {
        class_2371<class_1799> tmp =
                class_2371.method_10213(stacks.size(), class_1799.field_8037);
        for (int x = 0; x < tmp.size(); x++) {
            tmp.set(x, stacks.get(x).method_7972());
        }

        PotionBrewEvent.Pre event = new PotionBrewEvent.Pre(tmp);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            boolean changed = false;
            for (int x = 0; x < stacks.size(); x++) {
                changed |= class_1799.method_7973(tmp.get(x), stacks.get(x));
                stacks.set(x, event.getItem(x));
            }
            if (changed) {
                onPotionBrewed(stacks);
            }
            return true;
        }
        return false;
    }

    public static void onPotionBrewed(class_2371<class_1799> brewingItemStacks) {
        MinecraftForge.EVENT_BUS.post(new PotionBrewEvent.Post(brewingItemStacks));
    }

    public static void onPlayerBrewedPotion(class_1657 player, class_1799 stack) {
        MinecraftForge.EVENT_BUS.post(new PlayerBrewedPotionEvent(player, stack));
    }

    // ---------------------------------------------------------------- 能力（未实现，带码抛）

    public static <T extends ICapabilityProvider> CapabilityDispatcher gatherCapabilities(
            Class<? extends T> type, T provider) {
        return gatherCapabilities(type, provider, null);
    }

    /**
     * 能力装配的入口。<b>未实现</b>：抛 {@code CAPABILITIES_UNSUPPORTED}。
     *
     * <p>上游这里投 {@code AttachCapabilitiesEvent}，再按收集到的 provider 建
     * {@link CapabilityDispatcher}。我们两头的对象都有了（事件类、Dispatcher），缺的是<b>派发点</b>——
     * 没有人在实体/物品创建时来问，事件也就永远为空，于是「没有能力」会被模组读成事实。
     * 返回 {@code null} 或空 Dispatcher 都是假值，所以抛。
     */
    public static <T extends ICapabilityProvider> CapabilityDispatcher gatherCapabilities(
            Class<? extends T> type, T provider, ICapabilityProvider parent) {
        throw new UnsupportedOperationException(
                HostCodes.CAPABILITIES_UNSUPPORTED + ": ForgeEventFactory#gatherCapabilities 需要 AttachCapabilitiesEvent 的派发点，"
                        + "我们的宿主还没有在实体/物品创建时投递它；"
                        + "此时返回 null 或空 CapabilityDispatcher 会让模组把「我们还没接」读成「这个对象没有能力」。"
                        + "待接口：宿主装配阶段把 AttachCapabilitiesEvent 挂到实体/物品的创建路径上。");
    }

    // ---------------------------------------------------------------- 箭

    public static class_1271<class_1799> onArrowNock(class_1799 item, class_1937 level, class_1657 player,
            class_1268 hand, boolean hasAmmo) {
        ArrowNockEvent event = new ArrowNockEvent(player, item, hand, level, hasAmmo);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return new class_1271<>(class_1269.field_5814, item);
        }
        return event.getAction();
    }

    public static int onArrowLoose(class_1799 stack, class_1937 level, class_1657 player, int charge,
            boolean hasAmmo) {
        ArrowLooseEvent event = new ArrowLooseEvent(player, stack, level, charge, hasAmmo);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return -1;
        }
        return event.getCharge();
    }

    // ---------------------------------------------------------------- 弹射物

    public static ProjectileImpactEvent.ImpactResult onProjectileImpactResult(class_1676 projectile,
            class_239 ray) {
        ProjectileImpactEvent event = new ProjectileImpactEvent(projectile, ray);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return ProjectileImpactEvent.ImpactResult.SKIP_ENTITY;
        }
        return event.getImpactResult();
    }

    /**
     * 上游为兼容 1.20.1 之前「取消即跳过整个 while 循环」的老模组留的姊妹方法：
     * 被取消返回 {@code null}（而不是 {@code SKIP_ENTITY}）。
     */
    public static ProjectileImpactEvent.ImpactResult onProjectileImpactResultNullable(class_1676 projectile,
            class_239 ray) {
        ProjectileImpactEvent event = new ProjectileImpactEvent(projectile, ray);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return null;
        }
        return event.getImpactResult();
    }

    public static boolean onProjectileImpact(class_1676 projectile, class_239 ray) {
        return onProjectileImpactResult(projectile, ray) != ProjectileImpactEvent.ImpactResult.DEFAULT;
    }

    // ---------------------------------------------------------------- 战利品 / 流体源 / 传送门 / 附魔

    public static class_52 loadLootTable(class_2960 name, class_52 table) {
        LootTableLoadEvent event = new LootTableLoadEvent(name, table);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return class_52.field_948;
        }
        return event.getTable();
    }

    public static boolean canCreateFluidSource(class_1937 level, class_2338 pos, class_2680 state, boolean def) {
        BlockEvent.CreateFluidSourceEvent evt = new BlockEvent.CreateFluidSourceEvent(level, pos, state);
        MinecraftForge.EVENT_BUS.post(evt);

        Result result = evt.getResult();
        return result == Result.DEFAULT ? def : result == Result.ALLOW;
    }

    public static Optional<class_2424> onTrySpawnPortal(class_1936 level, class_2338 pos,
            Optional<class_2424> size) {
        if (size.isEmpty()) {
            return size;
        }
        return MinecraftForge.EVENT_BUS.post(
                new BlockEvent.PortalSpawnEvent(level, pos, level.method_8320(pos), size.get()))
                        ? Optional.empty()
                        : size;
    }

    public static int onEnchantmentLevelSet(class_1937 level, class_2338 pos, int enchantRow, int power,
            class_1799 itemStack, int enchantmentLevel) {
        net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent e =
                new net.minecraftforge.event.enchanting.EnchantmentLevelSetEvent(
                        level, pos, enchantRow, power, itemStack, enchantmentLevel);
        MinecraftForge.EVENT_BUS.post(e);
        return e.getEnchantLevel();
    }

    // ---------------------------------------------------------------- 破坏 / 苦力怕 / 生长

    public static boolean onEntityDestroyBlock(class_1309 entity, class_2338 pos, class_2680 state) {
        return !MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(entity, pos, state));
    }

    public static boolean getMobGriefingEvent(class_1937 level, class_1297 entity) {
        if (entity == null) {
            return level.method_8450().method_8355(class_1928.field_19388);
        }

        EntityMobGriefingEvent event = new EntityMobGriefingEvent(entity);
        MinecraftForge.EVENT_BUS.post(event);

        Result result = event.getResult();
        return result == Result.DEFAULT
                ? level.method_8450().method_8355(class_1928.field_19388)
                : result == Result.ALLOW;
    }

    public static SaplingGrowTreeEvent blockGrowFeature(class_1936 level, class_5819 randomSource, class_2338 pos,
            class_6880<class_2975<?, ?>> holder) {
        SaplingGrowTreeEvent event = new SaplingGrowTreeEvent(level, randomSource, pos, holder);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static class_2680 alterGround(class_3746 level, class_5819 random, class_2338 pos,
            class_2680 altered) {
        AlterGroundEvent event = new AlterGroundEvent(level, random, pos, altered);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getNewAlteredState();
    }

    // ---------------------------------------------------------------- 区块

    public static void fireChunkTicketLevelUpdated(class_3218 level, long chunkPos, int oldTicketLevel,
            int newTicketLevel, class_3193 chunkHolder) {
        if (oldTicketLevel != newTicketLevel) {
            MinecraftForge.EVENT_BUS.post(new ChunkTicketLevelUpdatedEvent(
                    level, chunkPos, oldTicketLevel, newTicketLevel, chunkHolder));
        }
    }

    public static void fireChunkWatch(class_3222 entity, class_2818 chunk, class_3218 level) {
        MinecraftForge.EVENT_BUS.post(new ChunkWatchEvent.Watch(entity, chunk, level));
    }

    public static void fireChunkUnWatch(class_3222 entity, class_1923 chunkpos, class_3218 level) {
        MinecraftForge.EVENT_BUS.post(new ChunkWatchEvent.UnWatch(entity, chunkpos, level));
    }

    // ---------------------------------------------------------------- 活塞 / 睡醒

    public static boolean onPistonMovePre(class_1937 level, class_2338 pos, class_2350 direction,
            boolean extending) {
        return MinecraftForge.EVENT_BUS.post(new PistonEvent.Pre(level, pos, direction,
                extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
    }

    public static boolean onPistonMovePost(class_1937 level, class_2338 pos, class_2350 direction,
            boolean extending) {
        return MinecraftForge.EVENT_BUS.post(new PistonEvent.Post(level, pos, direction,
                extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
    }

    public static long onSleepFinished(class_3218 level, long newTime, long minTime) {
        SleepFinishedTimeEvent event = new SleepFinishedTimeEvent(level, newTime, minTime);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getNewTime();
    }

    // ---------------------------------------------------------------- 资源 / 命令

    public static List<class_3302> onResourceReload(class_5350 serverResources, class_5455 registryAccess) {
        AddReloadListenerEvent event = new AddReloadListenerEvent(serverResources, registryAccess);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getListeners();
    }

    public static void onCommandRegister(com.mojang.brigadier.CommandDispatcher<class_2168> dispatcher,
            class_2170.class_5364 environment, class_7157 context) {
        RegisterCommandsEvent event = new RegisterCommandsEvent(dispatcher, environment, context);
        MinecraftForge.EVENT_BUS.post(event);
        // Forge 自己那七个 /forge 子命令也挂在同一个分发器上——上游是在原版 Commands 的构造里 new 一次
        // ForgeCommand；我们这边原版类不归我们改，所以把它放在同一条「命令正在注册」的钩子上：
        // 模组在事件里注册，我们在事件之后注册，两边用的是同一个入口，不存在第二条注册路径。
        new net.minecraftforge.server.command.ForgeCommand(dispatcher);
    }

    // ---------------------------------------------------------------- 实体尺寸 / 转化 / 传送

    public static EntityEvent.Size getEntitySizeForge(class_1297 entity, class_4050 pose, class_4048 size,
            float eyeHeight) {
        EntityEvent.Size evt = new EntityEvent.Size(entity, pose, size, eyeHeight);
        MinecraftForge.EVENT_BUS.post(evt);
        return evt;
    }

    public static EntityEvent.Size getEntitySizeForge(class_1297 entity, class_4050 pose, class_4048 oldSize,
            class_4048 newSize, float newEyeHeight) {
        EntityEvent.Size evt = new EntityEvent.Size(entity, pose, oldSize, newSize,
                entity.method_5751(), newEyeHeight);
        MinecraftForge.EVENT_BUS.post(evt);
        return evt;
    }

    public static boolean canLivingConvert(class_1309 entity, class_1299<? extends class_1309> outcome,
            Consumer<Integer> timer) {
        return !MinecraftForge.EVENT_BUS.post(new LivingConversionEvent.Pre(entity, outcome, timer));
    }

    public static void onLivingConvert(class_1309 entity, class_1309 outcome) {
        MinecraftForge.EVENT_BUS.post(new LivingConversionEvent.Post(entity, outcome));
    }

    public static EntityTeleportEvent.TeleportCommand onEntityTeleportCommand(class_1297 entity, double targetX,
            double targetY, double targetZ) {
        EntityTeleportEvent.TeleportCommand event =
                new EntityTeleportEvent.TeleportCommand(entity, targetX, targetY, targetZ);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static EntityTeleportEvent.SpreadPlayersCommand onEntityTeleportSpreadPlayersCommand(class_1297 entity,
            double targetX, double targetY, double targetZ) {
        EntityTeleportEvent.SpreadPlayersCommand event =
                new EntityTeleportEvent.SpreadPlayersCommand(entity, targetX, targetY, targetZ);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static EntityTeleportEvent.EnderEntity onEnderTeleport(class_1309 entity, double targetX,
            double targetY, double targetZ) {
        EntityTeleportEvent.EnderEntity event =
                new EntityTeleportEvent.EnderEntity(entity, targetX, targetY, targetZ);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static EntityTeleportEvent.EnderPearl onEnderPearlLand(class_3222 entity, double targetX,
            double targetY, double targetZ, class_1684 pearlEntity, float attackDamage, class_239 hitResult) {
        EntityTeleportEvent.EnderPearl event = new EntityTeleportEvent.EnderPearl(
                entity, targetX, targetY, targetZ, pearlEntity, attackDamage, hitResult);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    public static EntityTeleportEvent.ChorusFruit onChorusFruitTeleport(class_1309 entity, double targetX,
            double targetY, double targetZ) {
        EntityTeleportEvent.ChorusFruit event =
                new EntityTeleportEvent.ChorusFruit(entity, targetX, targetY, targetZ);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    // ---------------------------------------------------------------- 权限 / 玩家生命周期

    /**
     * 权限等级变化：<b>只有真的变了、且这个玩家在线</b>才投递。上游这两个条件是同一个 {@code if}
     * ——少了「在线」判据会给已经登出的玩家投一个没有实体的权限事件。
     */
    public static boolean onPermissionChanged(com.mojang.authlib.GameProfile gameProfile, int newLevel,
            class_3324 playerList) {
        int oldLevel = playerList.method_14561().method_3835(gameProfile);
        class_3222 player = playerList.method_14602(gameProfile.getId());
        if (newLevel != oldLevel && player != null) {
            return MinecraftForge.EVENT_BUS.post(new PermissionsChangedEvent(player, newLevel, oldLevel));
        }
        return false;
    }

    public static void firePlayerChangedDimensionEvent(class_1657 player, class_5321<class_1937> fromDim,
            class_5321<class_1937> toDim) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, fromDim, toDim));
    }

    public static void firePlayerLoggedIn(class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    public static void firePlayerLoggedOut(class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    public static void firePlayerRespawnEvent(class_1657 player, boolean endConquered) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, endConquered));
    }

    public static void firePlayerItemPickupEvent(class_1657 player, class_1542 item, class_1799 clone) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemPickupEvent(player, item, clone));
    }

    public static void firePlayerCraftingEvent(class_1657 player, class_1799 crafted, class_1263 craftMatrix) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(player, crafted, craftMatrix));
    }

    public static void firePlayerSmeltedEvent(class_1657 player, class_1799 smelted) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(player, smelted));
    }

    // ---------------------------------------------------------------- tick

    public static void onRenderTickStart(float timer) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.RenderTickEvent(TickEvent.Phase.START, timer));
    }

    public static void onRenderTickEnd(float timer) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.RenderTickEvent(TickEvent.Phase.END, timer));
    }

    public static void onPlayerPreTick(class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, player));
    }

    public static void onPlayerPostTick(class_1657 player) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }

    public static void onPreLevelTick(class_1937 level, BooleanSupplier haveTime) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.LevelTickEvent(
                level.field_9236 ? LogicalSide.CLIENT : LogicalSide.SERVER, TickEvent.Phase.START,
                level, haveTime));
    }

    public static void onPostLevelTick(class_1937 level, BooleanSupplier haveTime) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.LevelTickEvent(
                level.field_9236 ? LogicalSide.CLIENT : LogicalSide.SERVER, TickEvent.Phase.END,
                level, haveTime));
    }

    public static void onPreClientTick() {
        MinecraftForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.START));
    }

    public static void onPostClientTick() {
        MinecraftForge.EVENT_BUS.post(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
    }

    public static void onPreServerTick(BooleanSupplier haveTime, MinecraftServer server) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.START, haveTime, server));
    }

    public static void onPostServerTick(BooleanSupplier haveTime, MinecraftServer server) {
        MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent(TickEvent.Phase.END, haveTime, server));
    }

    // ---------------------------------------------------------------- 刷怪候选 / 成就

    public static class_6012<class_5483.class_1964> getPotentialSpawns(class_1936 level, class_1311 category,
            class_2338 pos, class_6012<class_5483.class_1964> oldList) {
        LevelEvent.PotentialSpawns event = new LevelEvent.PotentialSpawns(level, category, pos, oldList);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return class_6012.method_34990();
        }
        return class_6012.method_34988(event.getSpawnerDataList());
    }

    public static void onAdvancementEarnedEvent(class_1657 player, class_161 earned) {
        MinecraftForge.EVENT_BUS.post(new AdvancementEvent.AdvancementEarnEvent(player, earned));
    }

    public static void onAdvancementProgressedEvent(class_1657 player, class_161 progressed,
            class_167 advancementProgress, String criterion,
            AdvancementEvent.AdvancementProgressEvent.ProgressType progressType) {
        MinecraftForge.EVENT_BUS.post(new AdvancementEvent.AdvancementProgressEvent(
                player, progressed, advancementProgress, criterion, progressType));
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public ForgeEventFactory() {
        super();
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/event/ForgeEventFactory
    public  static net.minecraftforge.event.entity.living.LootingLevelEvent fireLootingLevel(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#fireLootingLevel(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;I)Lnet/minecraftforge/event/entity/living/LootingLevelEvent;");
    }
    public  static void gatherLoginConfigTasks(net.minecraft.class_2535 a0, java.util.function.Consumer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#gatherLoginConfigTasks(Lnet/minecraft/class_2535;Ljava/util/function/Consumer;)V");
    }
    public  static net.minecraftforge.event.entity.player.AnvilRepairEvent onAnvilRepair(net.minecraft.class_1657 a0, net.minecraft.class_1799 a1, net.minecraft.class_1799 a2, net.minecraft.class_1799 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onAnvilRepair(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;)Lnet/minecraftforge/event/entity/player/AnvilRepairEvent;");
    }
    public  static net.minecraftforge.event.entity.living.BabyEntitySpawnEvent onBabySpawn(net.minecraft.class_1308 a0, net.minecraft.class_1308 a1, net.minecraft.class_1296 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onBabySpawn(Lnet/minecraft/class_1308;Lnet/minecraft/class_1308;Lnet/minecraft/class_1296;)Lnet/minecraftforge/event/entity/living/BabyEntitySpawnEvent;");
    }
    public  static void onChunkDataSave(net.minecraft.class_2791 a0, net.minecraft.class_1936 a1, net.minecraft.class_2487 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onChunkDataSave(Lnet/minecraft/class_2791;Lnet/minecraft/class_1936;Lnet/minecraft/class_2487;)V");
    }
    public  static void onChunkLoad(net.minecraft.class_2791 a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onChunkLoad(Lnet/minecraft/class_2791;Z)V");
    }
    public  static void onChunkUnload(net.minecraft.class_2791 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onChunkUnload(Lnet/minecraft/class_2791;)V");
    }
    public  static void onConnectionStart(net.minecraft.class_2535 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onConnectionStart(Lnet/minecraft/class_2535;)V");
    }
    public  static void onDifficultyChange(net.minecraft.class_1267 a0, net.minecraft.class_1267 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onDifficultyChange(Lnet/minecraft/class_1267;Lnet/minecraft/class_1267;)V");
    }
    public  static void onEntityConstructing(net.minecraft.class_1297 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityConstructing(Lnet/minecraft/class_1297;)V");
    }
    public  static void onEntityEnterSection(net.minecraft.class_1297 a0, long a1, long a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityEnterSection(Lnet/minecraft/class_1297;JJ)V");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract onEntityInteract(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1, net.minecraft.class_1268 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityInteract(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;Lnet/minecraft/class_1268;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteract;");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific onEntityInteractSpecific(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1, net.minecraft.class_1268 a2, net.minecraft.class_243 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityInteractSpecific(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;Lnet/minecraft/class_1268;Lnet/minecraft/class_243;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$EntityInteractSpecific;");
    }
    public  static boolean onEntityJoinLevel(net.minecraft.class_1297 a0, net.minecraft.class_1937 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityJoinLevel(Lnet/minecraft/class_1297;Lnet/minecraft/class_1937;)Z");
    }
    public  static boolean onEntityJoinLevel(net.minecraft.class_1297 a0, net.minecraft.class_1937 a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityJoinLevel(Lnet/minecraft/class_1297;Lnet/minecraft/class_1937;Z)Z");
    }
    public  static boolean onEntityLeaveLevel(net.minecraft.class_1297 a0, net.minecraft.class_1937 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onEntityLeaveLevel(Lnet/minecraft/class_1297;Lnet/minecraft/class_1937;)Z");
    }
    public  static net.minecraftforge.event.GrindstoneEvent.OnPlaceItem onGrindstoneChange(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, net.minecraft.class_1263 a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onGrindstoneChange(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1263;I)Lnet/minecraftforge/event/GrindstoneEvent$OnPlaceItem;");
    }
    public  static boolean onItemStackedOn(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, net.minecraft.class_1735 a2, net.minecraft.class_5536 a3, net.minecraft.class_1657 a4, net.minecraft.class_5630 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onItemStackedOn(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1735;Lnet/minecraft/class_5536;Lnet/minecraft/class_1657;Lnet/minecraft/class_5630;)Z");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock onLeftClickBlock(net.minecraft.class_1657 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2, net.minecraft.class_2846.class_2847 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLeftClickBlock(Lnet/minecraft/class_1657;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;Lnet/minecraft/class_2846$class_2847;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickBlock;");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock onLeftClickBlockHold(net.minecraft.class_1657 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLeftClickBlockHold(Lnet/minecraft/class_1657;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$LeftClickBlock;");
    }
    public  static void onLeftClickEmpty(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLeftClickEmpty(Lnet/minecraft/class_1657;)V");
    }
    public  static void onLevelLoad(net.minecraft.class_1937 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLevelLoad(Lnet/minecraft/class_1937;)V");
    }
    public  static void onLevelSave(net.minecraft.class_1937 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLevelSave(Lnet/minecraft/class_1937;)V");
    }
    public  static void onLevelUnload(net.minecraft.class_1937 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLevelUnload(Lnet/minecraft/class_1937;)V");
    }
    public  static boolean onLivingAttackEntity(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingAttackEntity(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;F)Z");
    }
    public  static net.minecraftforge.event.entity.living.LivingBreatheEvent onLivingBreathe(net.minecraft.class_1309 a0, boolean a1, int a2, int a3, boolean a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingBreathe(Lnet/minecraft/class_1309;ZIIZ)Lnet/minecraftforge/event/entity/living/LivingBreatheEvent;");
    }
    public  static net.minecraftforge.event.entity.living.LivingChangeTargetEvent onLivingChangeTargetBehavior(net.minecraft.class_1309 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingChangeTargetBehavior(Lnet/minecraft/class_1309;Lnet/minecraft/class_1309;)Lnet/minecraftforge/event/entity/living/LivingChangeTargetEvent;");
    }
    public  static net.minecraftforge.event.entity.living.LivingChangeTargetEvent onLivingChangeTargetMob(net.minecraft.class_1309 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingChangeTargetMob(Lnet/minecraft/class_1309;Lnet/minecraft/class_1309;)Lnet/minecraftforge/event/entity/living/LivingChangeTargetEvent;");
    }
    public  static boolean onLivingDeath(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingDeath(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;)Z");
    }
    public  static boolean onLivingDrops(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, java.util.Collection a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingDrops(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;Ljava/util/Collection;Z)Z");
    }
    public  static net.minecraftforge.event.entity.living.LivingDrownEvent onLivingDrown(net.minecraft.class_1309 a0, boolean a1, float a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingDrown(Lnet/minecraft/class_1309;ZFI)Lnet/minecraftforge/event/entity/living/LivingDrownEvent;");
    }
    public  static boolean onLivingEffectAdd(net.minecraft.class_1309 a0, net.minecraft.class_1293 a1, net.minecraft.class_1293 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEffectAdd(Lnet/minecraft/class_1309;Lnet/minecraft/class_1293;Lnet/minecraft/class_1293;Lnet/minecraft/class_1297;)Z");
    }
    public  static net.minecraftforge.event.entity.living.MobEffectEvent.Applicable onLivingEffectCanApply(net.minecraft.class_1309 a0, net.minecraft.class_1293 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEffectCanApply(Lnet/minecraft/class_1309;Lnet/minecraft/class_1293;)Lnet/minecraftforge/event/entity/living/MobEffectEvent$Applicable;");
    }
    public  static boolean onLivingEffectExpire(net.minecraft.class_1309 a0, net.minecraft.class_1293 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEffectExpire(Lnet/minecraft/class_1309;Lnet/minecraft/class_1293;)Z");
    }
    public  static boolean onLivingEffectRemove(net.minecraft.class_1309 a0, net.minecraft.class_1291 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEffectRemove(Lnet/minecraft/class_1309;Lnet/minecraft/class_1291;)Z");
    }
    public  static boolean onLivingEffectRemove(net.minecraft.class_1309 a0, net.minecraft.class_1293 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEffectRemove(Lnet/minecraft/class_1309;Lnet/minecraft/class_1293;)Z");
    }
    public  static void onLivingEquipmentChange(net.minecraft.class_1309 a0, net.minecraft.class_1304 a1, net.minecraft.class_1799 a2, net.minecraft.class_1799 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingEquipmentChange(Lnet/minecraft/class_1309;Lnet/minecraft/class_1304;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;)V");
    }
    public  static net.minecraftforge.event.entity.living.LivingFallEvent onLivingFall(net.minecraft.class_1309 a0, float a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingFall(Lnet/minecraft/class_1309;FF)Lnet/minecraftforge/event/entity/living/LivingFallEvent;");
    }
    public  static net.minecraftforge.event.entity.living.LivingKnockBackEvent onLivingKnockBack(net.minecraft.class_1309 a0, float a1, double a2, double a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingKnockBack(Lnet/minecraft/class_1309;FDD)Lnet/minecraftforge/event/entity/living/LivingKnockBackEvent;");
    }
    public  static net.minecraftforge.event.entity.living.LivingSwapItemsEvent.Hands onLivingSwapHandItems(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingSwapHandItems(Lnet/minecraft/class_1309;)Lnet/minecraftforge/event/entity/living/LivingSwapItemsEvent$Hands;");
    }
    public  static boolean onLivingTick(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLivingTick(Lnet/minecraft/class_1309;)Z");
    }
    public  static net.minecraft.class_52 onLoadLootTable(net.minecraft.class_2960 a0, net.minecraft.class_52 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onLoadLootTable(Lnet/minecraft/class_2960;Lnet/minecraft/class_52;)Lnet/minecraft/class_52;");
    }
    public  static void onPlayerChangedDimension(net.minecraft.class_1657 a0, net.minecraft.class_5321 a1, net.minecraft.class_5321 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerChangedDimension(Lnet/minecraft/class_1657;Lnet/minecraft/class_5321;Lnet/minecraft/class_5321;)V");
    }
    public  static void onPlayerCloseContainer(net.minecraft.class_3222 a0, net.minecraft.class_1703 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerCloseContainer(Lnet/minecraft/class_3222;Lnet/minecraft/class_1703;)V");
    }
    public  static net.minecraftforge.event.entity.player.ItemFishedEvent onPlayerFishedItem(java.util.List a0, int a1, net.minecraft.class_1536 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerFishedItem(Ljava/util/List;ILnet/minecraft/class_1536;)Lnet/minecraftforge/event/entity/player/ItemFishedEvent;");
    }
    public  static net.minecraftforge.event.entity.player.PlayerXpEvent.LevelChange onPlayerLevelChange(net.minecraft.class_1657 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerLevelChange(Lnet/minecraft/class_1657;I)Lnet/minecraftforge/event/entity/player/PlayerXpEvent$LevelChange;");
    }
    public  static void onPlayerOpenContainer(net.minecraft.class_3222 a0, net.minecraft.class_1703 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerOpenContainer(Lnet/minecraft/class_3222;Lnet/minecraft/class_1703;)V");
    }
    public  static boolean onPlayerPickupXp(net.minecraft.class_1657 a0, net.minecraft.class_1303 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerPickupXp(Lnet/minecraft/class_1657;Lnet/minecraft/class_1303;)Z");
    }
    public  static net.minecraftforge.event.entity.player.PlayerSpawnPhantomsEvent onPlayerSpawnPhantom(net.minecraft.class_1657 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerSpawnPhantom(Lnet/minecraft/class_1657;I)Lnet/minecraftforge/event/entity/player/PlayerSpawnPhantomsEvent;");
    }
    public  static void onPlayerTradeWithVillager(net.minecraft.class_1657 a0, net.minecraft.class_1914 a1, net.minecraft.class_3988 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerTradeWithVillager(Lnet/minecraft/class_1657;Lnet/minecraft/class_1914;Lnet/minecraft/class_3988;)V");
    }
    public  static net.minecraftforge.event.entity.player.PlayerXpEvent.XpChange onPlayerXpChange(net.minecraft.class_1657 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerXpChange(Lnet/minecraft/class_1657;I)Lnet/minecraftforge/event/entity/player/PlayerXpEvent$XpChange;");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock onRightClickBlock(net.minecraft.class_1657 a0, net.minecraft.class_1268 a1, net.minecraft.class_2338 a2, net.minecraft.class_3965 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onRightClickBlock(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;Lnet/minecraft/class_2338;Lnet/minecraft/class_3965;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickBlock;");
    }
    public  static void onRightClickEmpty(net.minecraft.class_1657 a0, net.minecraft.class_1268 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onRightClickEmpty(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)V");
    }
    public  static net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem onRightClickItem(net.minecraft.class_1657 a0, net.minecraft.class_1268 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onRightClickItem(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraftforge/event/entity/player/PlayerInteractEvent$RightClickItem;");
    }
    public  static net.minecraftforge.event.entity.living.ShieldBlockEvent onShieldBlock(net.minecraft.class_1309 a0, net.minecraft.class_1282 a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onShieldBlock(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;F)Lnet/minecraftforge/event/entity/living/ShieldBlockEvent;");
    }
    public  static boolean onSleepingTimeCheck(net.minecraft.class_1657 a0, java.util.Optional a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onSleepingTimeCheck(Lnet/minecraft/class_1657;Ljava/util/Optional;)Z");
    }
    public  static void onTagsUpdated(net.minecraft.class_5455 a0, boolean a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onTagsUpdated(Lnet/minecraft/class_5455;ZZ)V");
    }
    public  static boolean onTravelToDimension(net.minecraft.class_1297 a0, net.minecraft.class_5321 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onTravelToDimension(Lnet/minecraft/class_1297;Lnet/minecraft/class_5321;)Z");
    }
    public  static boolean onVanillaGameEvent(net.minecraft.class_1937 a0, net.minecraft.class_6880 a1, net.minecraft.class_243 a2, net.minecraft.class_5712.class_7397 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onVanillaGameEvent(Lnet/minecraft/class_1937;Lnet/minecraft/class_6880;Lnet/minecraft/class_243;Lnet/minecraft/class_5712$class_7397;)Z");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/event/ForgeEventFactory
    public  static void addPackFindersServer(java.util.function.Consumer a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#addPackFindersServer(Ljava/util/function/Consumer;)V");
    }
    public  static void onChannelRegistrationChange(net.minecraft.class_2535 a0, net.minecraftforge.event.network.ChannelRegistrationChangeEvent.Type a1, java.util.HashSet a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onChannelRegistrationChange(Lnet/minecraft/class_2535;Lnet/minecraftforge/event/network/ChannelRegistrationChangeEvent$Type;Ljava/util/HashSet;)V");
    }
    public  static net.minecraft.class_1315 onFinalizeSpawn(net.minecraft.class_1308 a0, net.minecraft.class_5425 a1, net.minecraft.class_1266 a2, net.minecraft.class_3730 a3, net.minecraft.class_1315 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onFinalizeSpawn(Lnet/minecraft/class_1308;Lnet/minecraft/class_5425;Lnet/minecraft/class_1266;Lnet/minecraft/class_3730;Lnet/minecraft/class_1315;)Lnet/minecraft/class_1315;");
    }
    public  static void onGameShuttingDown() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onGameShuttingDown()V");
    }
    public  static net.minecraftforge.event.level.NoteBlockEvent.Play onNotePlay(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, int a3, net.minecraft.class_2766 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onNotePlay(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;ILnet/minecraft/class_2766;)Lnet/minecraftforge/event/level/NoteBlockEvent$Play;");
    }
    public  static void onPlayerDestroyItem(net.minecraft.class_1657 a0, net.minecraft.class_1799 a1, net.minecraft.class_1304 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onPlayerDestroyItem(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Lnet/minecraft/class_1304;)V");
    }
    public  static java.util.List onResourceReload(net.minecraft.class_5350 a0, net.minecraft.class_7225.class_7874 a1, net.minecraft.class_5455 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.ForgeEventFactory#onResourceReload(Lnet/minecraft/class_5350;Lnet/minecraft/class_7225.class_7874;Lnet/minecraft/class_5455;)Ljava/util/List;");
    }
    // endregion forge1211gen2
}
