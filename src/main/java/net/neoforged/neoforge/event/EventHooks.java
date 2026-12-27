package net.neoforged.neoforge.event;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.event.EventHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/event/EventHooks.java}。
 * <p>本类承载注入点面引用的 86 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class EventHooks {
    private EventHooks() {
    }

    /** 上游成员 {@code alterGround(Lnet/minecraft/class_4662.class_7402;Ljava/util/List;Lnet/neoforged/neoforge/event/level/AlterGroundEvent/StateProvider;)Lnet/neoforged/neoforge/event/level/AlterGroundEvent/StateProvider;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.level.AlterGroundEvent.StateProvider alterGround(net.minecraft.class_4662.class_7402 p0, java.util.List p1, net.neoforged.neoforge.event.level.AlterGroundEvent.StateProvider p2) {
        if (p1.isEmpty()) return p2;
        net.neoforged.neoforge.event.level.AlterGroundEvent event = new net.neoforged.neoforge.event.level.AlterGroundEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getStateProvider();
    }

    /** 上游成员 {@code canCreateFluidSource(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Z}；语义未实现，调用即抛。 */
    public static boolean canCreateFluidSource(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent(p0, p1, p2)).canConvert();
    }

    /** 上游成员 {@code canEntityContinueSleeping(Lnet/minecraft/class_1309;Lnet/minecraft/world/entity/player/Player/net.minecraft.class_1657.class_1658;)Z}；语义未实现，调用即抛。 */
    public static boolean canEntityContinueSleeping(net.minecraft.class_1309 p0, net.minecraft.class_1657.class_1658 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent(p0, p1)).mayContinueSleeping();
    }

    /** 上游成员 {@code canEntityGrief(Lnet/minecraft/class_1937;Lnet/minecraft/class_1297;)Z}；语义未实现，调用即抛。 */
    public static boolean canEntityGrief(net.minecraft.class_1937 p0, net.minecraft.class_1297 p1) {
        if (p1 == null) {
            return p0.method_8450().method_8355(net.minecraft.class_1928.field_19388);
        }
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityMobGriefingEvent(p0, p1)).canGrief();
    }

    /** 上游成员 {@code canLivingConvert(Lnet/minecraft/class_1309;Lnet/minecraft/class_1299;Ljava/util/function/Consumer;)Z}；语义未实现，调用即抛。 */
    public static boolean canLivingConvert(net.minecraft.class_1309 p0, net.minecraft.class_1299 p1, java.util.function.Consumer p2) {
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingConversionEvent.Pre(p0, p1, p2)).isCanceled();
    }

    /** 上游成员 {@code canMountEntity(Lnet/minecraft/class_1297;Lnet/minecraft/class_1297;Z)Z}；语义未实现，调用即抛。 */
    public static boolean canMountEntity(net.minecraft.class_1297 p0, net.minecraft.class_1297 p1, boolean p2) {
        boolean isCanceled = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityMountEvent(p0, p1, p0.method_37908(), p2)).isCanceled();
        if (isCanceled) {
            p0.method_5641(p0.method_23317(), p0.method_23318(), p0.method_23321(), (float) p0.field_6038, (float) p0.field_5982);
            return false;
        }
        return true;
    }

    /** 上游成员 {@code canPlayerStartSleeping(Lnet/minecraft/class_3222;Lnet/minecraft/class_2338;Lcom/mojang/datafixers/util/Either;)Lcom/mojang/datafixers/util/Either;}；语义未实现，调用即抛。 */
    public static com.mojang.datafixers.util.Either canPlayerStartSleeping(net.minecraft.class_3222 p0, net.minecraft.class_2338 p1, com.mojang.datafixers.util.Either p2) {
        net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent event = new net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent(p0, p1, (net.minecraft.class_1657.class_1658) p2.left().orElse(null));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getProblem() != null ? com.mojang.datafixers.util.Either.left(event.getProblem()) : com.mojang.datafixers.util.Either.right(net.minecraft.class_3902.field_17274);
    }

    /** 上游成员 {@code checkMobDespawn(Lnet/minecraft/class_1308;)Z}；语义未实现，调用即抛。 */
    public static boolean checkMobDespawn(net.minecraft.class_1308 p0) {
        net.neoforged.neoforge.event.entity.living.MobDespawnEvent event = new net.neoforged.neoforge.event.entity.living.MobDespawnEvent(p0, (net.minecraft.class_3218) p0.method_37908());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        switch (event.getResult()) {
            case ALLOW -> p0.method_31472();
            case DENY -> p0.method_16826(0);
            case DEFAULT -> { }
        }
        return event.getResult() != net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DEFAULT;
    }

    /** 上游成员 {@code checkSpawnPlacements(Lnet/minecraft/class_1299;Lnet/minecraft/class_5425;Lnet/minecraft/class_3730;Lnet/minecraft/class_2338;Lnet/minecraft/class_5819;Z)Z}；语义未实现，调用即抛。 */
    public static boolean checkSpawnPlacements(net.minecraft.class_1299 p0, net.minecraft.class_5425 p1, net.minecraft.class_3730 p2, net.minecraft.class_2338 p3, net.minecraft.class_5819 p4, boolean p5) {
        net.neoforged.neoforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck event = new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.SpawnPlacementCheck(p0, p1, p2, p3, p4, p5);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).getPlacementCheckResult();
    }

    /** 上游成员 {@code checkSpawnPosition(Lnet/minecraft/class_1308;Lnet/minecraft/class_5425;Lnet/minecraft/class_3730;)Z}；语义未实现，调用即抛。 */
    public static boolean checkSpawnPosition(net.minecraft.class_1308 p0, net.minecraft.class_5425 p1, net.minecraft.class_3730 p2) {
        net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck event = new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck(p0, p1, p2, null);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if (event.getResult() == net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.DEFAULT) {
            return p0.method_5979(p1, p2) && p0.method_5957(p1);
        }
        return event.getResult() == net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED;
    }

    /** 上游成员 {@code checkSpawnPositionSpawner(Lnet/minecraft/class_1308;Lnet/minecraft/class_5425;Lnet/minecraft/class_3730;Lnet/minecraft/class_1952;Lnet/minecraft/class_1917;)Z}；语义未实现，调用即抛。 */
    public static boolean checkSpawnPositionSpawner(net.minecraft.class_1308 p0, net.minecraft.class_5425 p1, net.minecraft.class_3730 p2, net.minecraft.class_1952 p3, net.minecraft.class_1917 p4) {
        net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck event = new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck(p0, p1, p2, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if (event.getResult() == net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.DEFAULT) {
            return (p3.method_38097().isPresent() || p0.method_5979(p1, p2)) && p0.method_5957(p1);
        }
        return event.getResult() == net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result.SUCCEED;
    }

    /** 上游成员 {@code doPlayerHarvestCheck(Lnet/minecraft/class_1657;Lnet/minecraft/class_2680;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;)Z}；语义未实现，调用即抛。 */
    public static boolean doPlayerHarvestCheck(net.minecraft.class_1657 p0, net.minecraft.class_2680 p1, net.minecraft.class_1922 p2, net.minecraft.class_2338 p3) {
        boolean vanillaValue = p0.method_7305(p1);
        net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck event = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(p0, p1, p2, p3, vanillaValue));
        return event.canHarvest();
    }

    /** 上游成员 {@code finalizeMobSpawnSpawner(Lnet/minecraft/class_1308;Lnet/minecraft/class_5425;Lnet/minecraft/class_1266;Lnet/minecraft/class_3730;Lnet/minecraft/class_1315;Lnet/neoforged/neoforge/common/extensions/IOwnedSpawner;Z)Lnet/neoforged/neoforge/event/entity/living/FinalizeSpawnEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent finalizeMobSpawnSpawner(net.minecraft.class_1308 p0, net.minecraft.class_5425 p1, net.minecraft.class_1266 p2, net.minecraft.class_3730 p3, net.minecraft.class_1315 p4, net.neoforged.neoforge.common.extensions.IOwnedSpawner p5, boolean p6) {
        net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event =
                new net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent(p0, p1, p0.method_23317(), p0.method_23318(), p0.method_23321(), p2, p3, p4, p5.getOwner());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if (!event.isCanceled() && p6) {
            p0.method_5943(p1, event.getDifficulty(), event.getSpawnType(), event.getSpawnData());
        }
        return event;
    }

    /** 上游成员 {@code fireBlockGrowFeature(Lnet/minecraft/class_1936;Lnet/minecraft/class_5819;Lnet/minecraft/class_2338;Lnet/minecraft/class_6880;)Lnet/neoforged/neoforge/event/level/BlockGrowFeatureEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.level.BlockGrowFeatureEvent fireBlockGrowFeature(net.minecraft.class_1936 p0, net.minecraft.class_5819 p1, net.minecraft.class_2338 p2, net.minecraft.class_6880 p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockGrowFeatureEvent(p0, p1, p2, p3));
    }

    /** 上游成员 {@code fireChunkSent(Lnet/minecraft/class_3222;Lnet/minecraft/class_2818;Lnet/minecraft/class_3218;)V}；语义未实现，调用即抛。 */
    public static void fireChunkSent(net.minecraft.class_3222 p0, net.minecraft.class_2818 p1, net.minecraft.class_3218 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent(p0, p1, p2));
    }

    /** 上游成员 {@code fireChunkTicketLevelUpdated(Lnet/minecraft/class_3218;JIILnet/minecraft/class_3193;)V}；语义未实现，调用即抛。 */
    public static void fireChunkTicketLevelUpdated(net.minecraft.class_3218 p0, long p1, int p2, int p3, net.minecraft.class_3193 p4) {
        if (p2 != p3) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent(p0, p1, p2, p3, p4));
    }

    /** 上游成员 {@code fireChunkUnWatch(Lnet/minecraft/class_3222;Lnet/minecraft/class_1923;Lnet/minecraft/class_3218;)V}；语义未实现，调用即抛。 */
    public static void fireChunkUnWatch(net.minecraft.class_3222 p0, net.minecraft.class_1923 p1, net.minecraft.class_3218 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch(p0, p1, p2));
    }

    /** 上游成员 {@code fireChunkWatch(Lnet/minecraft/class_3222;Lnet/minecraft/class_2818;Lnet/minecraft/class_3218;)V}；语义未实现，调用即抛。 */
    public static void fireChunkWatch(net.minecraft.class_3222 p0, net.minecraft.class_2818 p1, net.minecraft.class_3218 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch(p0, p1, p2));
    }

    /** 上游成员 {@code fireEntityTickPost(Lnet/minecraft/class_1297;)V}；语义未实现，调用即抛。 */
    public static void fireEntityTickPost(net.minecraft.class_1297 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(p0));
    }

    /** 上游成员 {@code fireEntityTickPre(Lnet/minecraft/class_1297;)Lnet/neoforged/neoforge/event/tick/EntityTickEvent$Pre;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.tick.EntityTickEvent.Pre fireEntityTickPre(net.minecraft.class_1297 p0) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(p0));
    }

    /** 上游成员 {@code fireFluidPlaceBlockEvent(Lnet/minecraft/class_1936;Lnet/minecraft/class_2338;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Lnet/minecraft/class_2680;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2680 fireFluidPlaceBlockEvent(net.minecraft.class_1936 p0, net.minecraft.class_2338 p1, net.minecraft.class_2338 p2, net.minecraft.class_2680 p3) {
        net.neoforged.neoforge.event.level.BlockEvent.FluidPlaceBlockEvent event = new net.neoforged.neoforge.event.level.BlockEvent.FluidPlaceBlockEvent(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getNewState();
    }

    /** 上游成员 {@code fireItemPickupPost(Lnet/minecraft/class_1542;Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;)V}；语义未实现，调用即抛。 */
    public static void fireItemPickupPost(net.minecraft.class_1542 p0, net.minecraft.class_1657 p1, net.minecraft.class_1799 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post(p1, p0, p2));
    }

    /** 上游成员 {@code fireItemPickupPre(Lnet/minecraft/class_1542;Lnet/minecraft/class_1657;)Lnet/neoforged/neoforge/event/entity/player/ItemEntityPickupEvent$Pre;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre fireItemPickupPre(net.minecraft.class_1542 p0, net.minecraft.class_1657 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre(p1, p0));
    }

    /** 上游成员 {@code fireLevelTickPost(Lnet/minecraft/class_1937;Ljava/util/function/BooleanSupplier;)V}；语义未实现，调用即抛。 */
    public static void fireLevelTickPost(net.minecraft.class_1937 p0, java.util.function.BooleanSupplier p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.LevelTickEvent.Post(p1, p0));
    }

    /** 上游成员 {@code fireLevelTickPre(Lnet/minecraft/class_1937;Ljava/util/function/BooleanSupplier;)V}；语义未实现，调用即抛。 */
    public static void fireLevelTickPre(net.minecraft.class_1937 p0, java.util.function.BooleanSupplier p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.LevelTickEvent.Pre(p1, p0));
    }

    /** 上游成员 {@code firePlayerChangedDimensionEvent(Lnet/minecraft/class_1657;Lnet/minecraft/class_5321;Lnet/minecraft/class_5321;)V}；语义未实现，调用即抛。 */
    public static void firePlayerChangedDimensionEvent(net.minecraft.class_1657 p0, net.minecraft.class_5321 p1, net.minecraft.class_5321 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(p0, p1, p2));
    }

    /** 上游成员 {@code firePlayerLoggedIn(Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void firePlayerLoggedIn(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(p0));
    }

    /** 上游成员 {@code firePlayerLoggedOut(Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void firePlayerLoggedOut(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p0));
    }

    /** 上游成员 {@code firePlayerRespawnEvent(Lnet/minecraft/class_3222;Z)V}；语义未实现，调用即抛。 */
    public static void firePlayerRespawnEvent(net.minecraft.class_3222 p0, boolean p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(p0, p1));
    }

    /** 上游成员 {@code firePlayerTickPost(Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void firePlayerTickPost(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p0));
    }

    /** 上游成员 {@code firePlayerTickPre(Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void firePlayerTickPre(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre(p0));
    }

    /** 上游成员 {@code fireServerTickPost(Ljava/util/function/BooleanSupplier;Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void fireServerTickPost(java.util.function.BooleanSupplier p0, net.minecraft.server.MinecraftServer p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.ServerTickEvent.Post(p0, p1));
    }

    /** 上游成员 {@code fireServerTickPre(Ljava/util/function/BooleanSupplier;Lnet/minecraft/server/MinecraftServer;)V}；语义未实现，调用即抛。 */
    public static void fireServerTickPre(java.util.function.BooleanSupplier p0, net.minecraft.server.MinecraftServer p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.ServerTickEvent.Pre(p0, p1));
    }

    /** 上游成员 {@code getBlockLootEnchantmentLevel(Lnet/minecraft/class_1799;Lnet/minecraft/class_6880;ILnet/minecraft/class_47;)I}；语义未实现，调用即抛。 */
    public static int getBlockLootEnchantmentLevel(net.minecraft.class_1799 p0, net.minecraft.class_6880 p1, int p2, net.minecraft.class_47 p3) {
        net.minecraft.class_2680 state = (net.minecraft.class_2680) p3.method_296(net.minecraft.class_181.field_1224);
        net.minecraft.class_243 pos = (net.minecraft.class_243) p3.method_296(net.minecraft.class_181.field_24424);
        if (state != null && pos != null) {
            net.minecraft.class_2338 blockPos = new net.minecraft.class_2338((int) Math.floor(pos.field_1352), (int) Math.floor(pos.field_1351), (int) Math.floor(pos.field_1350));
            net.neoforged.neoforge.event.enchanting.EnchantedBlockLootEvent event = new net.neoforged.neoforge.event.enchanting.EnchantedBlockLootEvent(p3.method_299(), blockPos, state, p0, p1, p2, (net.minecraft.class_1297) p3.method_296(net.minecraft.class_181.field_1226));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            return event.getEnchantmentLevel();
        }
        return p2;
    }

    /** 上游成员 {@code getBreakSpeed(Lnet/minecraft/class_1657;Lnet/minecraft/class_2680;FLnet/minecraft/class_2338;)F}；语义未实现，调用即抛。 */
    public static float getBreakSpeed(net.minecraft.class_1657 p0, net.minecraft.class_2680 p1, float p2, net.minecraft.class_2338 p3) {
        net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed(p0, p1, p2, p3);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? -1 : event.getNewSpeed();
    }

    /** 上游成员 {@code getCustomSpawners(Lnet/minecraft/class_3218;Ljava/util/List;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List getCustomSpawners(net.minecraft.class_3218 p0, java.util.List p1) {
        net.neoforged.neoforge.event.level.ModifyCustomSpawnersEvent event = new net.neoforged.neoforge.event.level.ModifyCustomSpawnersEvent(p0, new java.util.ArrayList(p1));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getCustomSpawners();
    }

    /** 上游成员 {@code getEntityLootEnchantmentLevel(Lnet/minecraft/class_6880;ILnet/minecraft/class_47;)I}；语义未实现，调用即抛。 */
    public static int getEntityLootEnchantmentLevel(net.minecraft.class_6880 p0, int p1, net.minecraft.class_47 p2) {
        net.minecraft.class_1282 src = (net.minecraft.class_1282) p2.method_296(net.minecraft.class_181.field_1231);
        Object target = p2.method_296(net.minecraft.class_181.field_1226);
        if (src != null && target instanceof net.minecraft.class_1309 living) {
            net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent event = new net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent(living, src, p0, p1);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            return event.getEnchantmentLevel();
        }
        return p1;
    }

    /** 上游成员 {@code getExperienceDrop(Lnet/minecraft/class_1309;Lnet/minecraft/class_1657;I)I}；语义未实现，调用即抛。 */
    public static int getExperienceDrop(net.minecraft.class_1309 p0, net.minecraft.class_1657 p1, int p2) {
        net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent event = new net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent(p0, p1, p2);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            return 0;
        }
        return event.getDroppedExperience();
    }

    /** 上游成员 {@code getExplosionKnockback(Lnet/minecraft/class_1937;Lnet/minecraft/class_1927;Lnet/minecraft/class_1297;Lnet/minecraft/class_243;)Lnet/minecraft/class_243;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_243 getExplosionKnockback(net.minecraft.class_1937 p0, net.minecraft.class_1927 p1, net.minecraft.class_1297 p2, net.minecraft.class_243 p3) {
        net.neoforged.neoforge.event.level.ExplosionKnockbackEvent event = new net.neoforged.neoforge.event.level.ExplosionKnockbackEvent(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getKnockbackVelocity();
    }

    /** 上游成员 {@code getMaxSpawnClusterSize(Lnet/minecraft/class_1308;)I}；语义未实现，调用即抛。 */
    public static int getMaxSpawnClusterSize(net.minecraft.class_1308 p0) {
        net.neoforged.neoforge.event.entity.living.SpawnClusterSizeEvent event = new net.neoforged.neoforge.event.entity.living.SpawnClusterSizeEvent(p0);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getSize();
    }

    /** 上游成员 {@code getPlayerDisplayName(Lnet/minecraft/class_1657;Lnet/minecraft/class_2561;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 getPlayerDisplayName(net.minecraft.class_1657 p0, net.minecraft.class_2561 p1) {
        net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getDisplayname();
    }

    /** 上游成员 {@code getPlayerTabListDisplayName(Lnet/minecraft/class_1657;)Lnet/minecraft/class_2561;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2561 getPlayerTabListDisplayName(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.event.entity.player.PlayerEvent.TabListNameFormat event = new net.neoforged.neoforge.event.entity.player.PlayerEvent.TabListNameFormat(p0);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getDisplayName();
    }

    /** 上游成员 {@code getPotentialSpawns(Lnet/minecraft/class_1936;Lnet/minecraft/class_1311;Lnet/minecraft/class_2338;Lnet/minecraft/class_6012;)Lnet/minecraft/class_6012;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_6012 getPotentialSpawns(net.minecraft.class_1936 p0, net.minecraft.class_1311 p1, net.minecraft.class_2338 p2, net.minecraft.class_6012 p3) {
        net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns event = new net.neoforged.neoforge.event.level.LevelEvent.PotentialSpawns(p0, p1, p2, p3);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            return net.minecraft.class_6012.method_34990();
        }
        if (event.getSpawnerDataList() == p3.method_34994()) {
            return p3;
        }
        return net.minecraft.class_6012.method_34988(event.getSpawnerDataList());
    }

    /** 上游成员 {@code onAnimalTame(Lnet/minecraft/class_1429;Lnet/minecraft/class_1657;)Z}；语义未实现，调用即抛。 */
    public static boolean onAnimalTame(net.minecraft.class_1429 p0, net.minecraft.class_1657 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.AnimalTameEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onArrowLoose(Lnet/minecraft/class_1799;Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;IZ)I}；语义未实现，调用即抛。 */
    public static int onArrowLoose(net.minecraft.class_1799 p0, net.minecraft.class_1937 p1, net.minecraft.class_1657 p2, int p3, boolean p4) {
        net.neoforged.neoforge.event.entity.player.ArrowLooseEvent event = new net.neoforged.neoforge.event.entity.player.ArrowLooseEvent(p2, p0, p1, p3, p4);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) return -1;
        return event.getCharge();
    }

    /** 上游成员 {@code onArrowNock(Lnet/minecraft/class_1799;Lnet/minecraft/class_1937;Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;Z)Lnet/minecraft/class_1271;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1271 onArrowNock(net.minecraft.class_1799 p0, net.minecraft.class_1937 p1, net.minecraft.class_1657 p2, net.minecraft.class_1268 p3, boolean p4) {
        net.neoforged.neoforge.event.entity.player.ArrowNockEvent event = new net.neoforged.neoforge.event.entity.player.ArrowNockEvent(p2, p0, p3, p1, p4);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            return new net.minecraft.class_1271(net.minecraft.class_1269.field_5814, p0);
        }
        return event.getAction();
    }

    /** 上游成员 {@code onBlockPlace(Lnet/minecraft/class_1297;Lnet/neoforged/neoforge/common/util/BlockSnapshot;Lnet/minecraft/class_2350;)Z}；语义未实现，调用即抛。 */
    public static boolean onBlockPlace(net.minecraft.class_1297 p0, net.neoforged.neoforge.common.util.BlockSnapshot p1, net.minecraft.class_2350 p2) {
        net.minecraft.class_2680 placedAgainst = p1.getLevel().method_8320(p1.getPos().method_10093(p2.method_10153()));
        net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event = new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(p1, placedAgainst, p0);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    /** 上游成员 {@code onCreateWorldSpawn(Lnet/minecraft/class_1937;Lnet/minecraft/class_5268;)Z}；语义未实现，调用即抛。 */
    public static boolean onCreateWorldSpawn(net.minecraft.class_1937 p0, net.minecraft.class_5268 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.LevelEvent.CreateSpawnPosition(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onCreativeModeTabBuildContents(Lnet/minecraft/class_1761;Lnet/minecraft/class_5321;Lnet/minecraft/class_1761.class_7914;Lnet/minecraft/class_1761.class_8128;Lnet/minecraft/class_1761.class_7704;)V}；按上游语义实现。 */
    public static void onCreativeModeTabBuildContents(net.minecraft.class_1761 p0, net.minecraft.class_5321 p1, net.minecraft.class_1761.class_7914 p2, net.minecraft.class_1761.class_8128 p3, net.minecraft.class_1761.class_7704 p4) {
        final net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> parentEntries = new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<>();
        final net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> searchEntries = new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<>();
        p2.accept(p3, (stack, visibility) -> {
            if (stack.method_7914() != 1) {
                throw new IllegalArgumentException("The stack count must be 1");
            }
            if (BuildCreativeModeTabContentsEvent.isParentTab(visibility)) {
                parentEntries.add(stack);
            }
            if (BuildCreativeModeTabContentsEvent.isSearchTab(visibility)) {
                searchEntries.add(stack);
            }
        });
        net.neoforged.fml.ModLoader.postEvent(new BuildCreativeModeTabContentsEvent(p0, p1, p3, parentEntries, searchEntries));
        for (net.minecraft.class_1799 entry : parentEntries) {
            p4.method_45417(entry, net.minecraft.class_1761.class_7705.field_40192);
        }
        for (net.minecraft.class_1799 entry : searchEntries) {
            p4.method_45417(entry, net.minecraft.class_1761.class_7705.field_40193);
        }
    }

    /** 上游成员 {@code onEnchantmentLevelSet(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;IILnet/minecraft/class_1799;I)I}；语义未实现，调用即抛。 */
    public static int onEnchantmentLevelSet(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, int p2, int p3, net.minecraft.class_1799 p4, int p5) {
        net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent e = new net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent(p0, p1, p2, p3, p4, p5);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(e);
        return e.getEnchantLevel();
    }

    /** 上游成员 {@code onEnderTeleport(Lnet/minecraft/class_1309;DDD)Lnet/neoforged/neoforge/event/entity/EntityTeleportEvent$EnderEntity;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity onEnderTeleport(net.minecraft.class_1309 p0, double p1, double p2, double p3) {
        net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity event = new net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onEntityDestroyBlock(Lnet/minecraft/class_1309;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Z}；语义未实现，调用即抛。 */
    public static boolean onEntityDestroyBlock(net.minecraft.class_1309 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2) {
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent(p0, p1, p2)).isCanceled();
    }

    /** 上游成员 {@code onEntityStruckByLightning(Lnet/minecraft/class_1297;Lnet/minecraft/class_1538;)Z}；语义未实现，调用即抛。 */
    public static boolean onEntityStruckByLightning(net.minecraft.class_1297 p0, net.minecraft.class_1538 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onEntityTeleportCommand(Lnet/minecraft/class_1297;DDD)Lnet/neoforged/neoforge/event/entity/EntityTeleportEvent$TeleportCommand;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.EntityTeleportEvent.TeleportCommand onEntityTeleportCommand(net.minecraft.class_1297 p0, double p1, double p2, double p3) {
        net.neoforged.neoforge.event.entity.EntityTeleportEvent.TeleportCommand event = new net.neoforged.neoforge.event.entity.EntityTeleportEvent.TeleportCommand(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onEntityTeleportSpreadPlayersCommand(Lnet/minecraft/class_1297;DDD)Lnet/neoforged/neoforge/event/entity/EntityTeleportEvent$SpreadPlayersCommand;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.EntityTeleportEvent.SpreadPlayersCommand onEntityTeleportSpreadPlayersCommand(net.minecraft.class_1297 p0, double p1, double p2, double p3) {
        net.neoforged.neoforge.event.entity.EntityTeleportEvent.SpreadPlayersCommand event = new net.neoforged.neoforge.event.entity.EntityTeleportEvent.SpreadPlayersCommand(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onEquipmentDropChance(Lnet/minecraft/class_3218;Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;Lorg/apache/commons/lang3/mutable/MutableFloat;FLnet/minecraft/class_1304;)V}；语义未实现，调用即抛。 */
    public static void onEquipmentDropChance(net.minecraft.class_3218 p0, net.minecraft.class_1309 p1, net.minecraft.class_1282 p2, org.apache.commons.lang3.mutable.MutableFloat p3, float p4, net.minecraft.class_1304 p5) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.GetEquipmentDropChanceEvent(p0, p1, p2, p3, p4, p5));
    }

    /** 上游成员 {@code onExplosionDetonate(Lnet/minecraft/class_1937;Lnet/minecraft/class_1927;Ljava/util/List;D)V}；语义未实现，调用即抛。 */
    public static void onExplosionDetonate(net.minecraft.class_1937 p0, net.minecraft.class_1927 p1, java.util.List p2, double p3) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ExplosionEvent.Detonate(p0, p1, p2));
    }

    /** 上游成员 {@code onExplosionStart(Lnet/minecraft/class_1937;Lnet/minecraft/class_1927;)Z}；语义未实现，调用即抛。 */
    public static boolean onExplosionStart(net.minecraft.class_1937 p0, net.minecraft.class_1927 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.ExplosionEvent.Start(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onItemExpire(Lnet/minecraft/class_1542;)I}；语义未实现，调用即抛。 */
    public static int onItemExpire(net.minecraft.class_1542 p0) {
        net.neoforged.neoforge.event.entity.item.ItemExpireEvent event = new net.neoforged.neoforge.event.entity.item.ItemExpireEvent(p0);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getExtraLife();
    }

    /** 上游成员 {@code onItemUseFinish(Lnet/minecraft/class_1309;Lnet/minecraft/class_1799;ILnet/minecraft/class_1799;)Lnet/minecraft/class_1799;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1799 onItemUseFinish(net.minecraft.class_1309 p0, net.minecraft.class_1799 p1, int p2, net.minecraft.class_1799 p3) {
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish event = new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getResultStack();
    }

    /** 上游成员 {@code onItemUseTick(Lnet/minecraft/class_1309;Lnet/minecraft/class_1799;I)I}；语义未实现，调用即抛。 */
    public static int onItemUseTick(net.minecraft.class_1309 p0, net.minecraft.class_1799 p1, int p2) {
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick event = new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick(p0, p1, p2);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? -1 : event.getDuration();
    }

    /** 上游成员 {@code onLivingConvert(Lnet/minecraft/class_1309;Lnet/minecraft/class_1309;)V}；语义未实现，调用即抛。 */
    public static void onLivingConvert(net.minecraft.class_1309 p0, net.minecraft.class_1309 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingConversionEvent.Post(p0, p1));
    }

    /** 上游成员 {@code onLivingHeal(Lnet/minecraft/class_1309;F)F}；语义未实现，调用即抛。 */
    public static float onLivingHeal(net.minecraft.class_1309 p0, float p1) {
        net.neoforged.neoforge.event.entity.living.LivingHealEvent event = new net.neoforged.neoforge.event.entity.living.LivingHealEvent(p0, p1);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? 0 : event.getAmount();
    }

    /** 上游成员 {@code onMobSplit(Lnet/minecraft/class_1308;Ljava/util/List;)Lnet/neoforged/neoforge/event/entity/living/MobSplitEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.MobSplitEvent onMobSplit(net.minecraft.class_1308 p0, java.util.List p1) {
        net.neoforged.neoforge.event.entity.living.MobSplitEvent event = new net.neoforged.neoforge.event.entity.living.MobSplitEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onNeighborNotify(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Ljava/util/EnumSet;Z)Lnet/neoforged/neoforge/event/level/BlockEvent/NeighborNotifyEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent onNeighborNotify(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2, java.util.EnumSet p3, boolean p4) {
        net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event = new net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent(p0, p1, p2, p3, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onPermissionChanged(Lcom/mojang/authlib/GameProfile;ILnet/minecraft/class_3324;)Z}；语义未实现，调用即抛。 */
    public static boolean onPermissionChanged(com.mojang.authlib.GameProfile p0, int p1, net.minecraft.class_3324 p2) {
        int oldLevel = p2.method_14561().method_3835(p0);
        net.minecraft.class_3222 player = p2.method_14602(p0.getId());
        if (p1 != oldLevel && player != null) {
            return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PermissionsChangedEvent(player, p1, oldLevel)).isCanceled();
        }
        return false;
    }

    /** 上游成员 {@code onPistonMovePost(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;Z)V}；语义未实现，调用即抛。 */
    public static void onPistonMovePost(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2350 p2, boolean p3) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.PistonEvent.Post(p0, p1, p2, p3 ? net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.EXTEND : net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.RETRACT));
    }

    /** 上游成员 {@code onPistonMovePre(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;Z)Z}；语义未实现，调用即抛。 */
    public static boolean onPistonMovePre(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2350 p2, boolean p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.PistonEvent.Pre(p0, p1, p2, p3 ? net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.EXTEND : net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.RETRACT)).isCanceled();
    }

    /** 上游成员 {@code onPlaySoundAtEntity(Lnet/minecraft/class_1297;Lnet/minecraft/class_6880;Lnet/minecraft/class_3419;FF)LPlayLevelSoundEvent/AtEntity;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity onPlaySoundAtEntity(net.minecraft.class_1297 p0, net.minecraft.class_6880 p1, net.minecraft.class_3419 p2, float p3, float p4) {
        net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity event = new net.neoforged.neoforge.event.PlayLevelSoundEvent.AtEntity(p0, p1, p2, p3, p4);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onPlaySoundAtPosition(Lnet/minecraft/class_1937;DDDLnet/minecraft/class_6880;Lnet/minecraft/class_3419;FF)LPlayLevelSoundEvent/AtPosition;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition onPlaySoundAtPosition(net.minecraft.class_1937 p0, double p1, double p2, double p3, net.minecraft.class_6880 p4, net.minecraft.class_3419 p5, float p6, float p7) {
        net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition event = new net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition(p0, new net.minecraft.class_243(p1, p2, p3), p4, p5, p6, p7);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onPlayerBrewedPotion(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;)V}；语义未实现，调用即抛。 */
    public static void onPlayerBrewedPotion(net.minecraft.class_1657 p0, net.minecraft.class_1799 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent(p0, p1));
    }

    /** 上游成员 {@code onPlayerClone(Lnet/minecraft/class_1657;Lnet/minecraft/class_1657;Z)V}；语义未实现，调用即抛。 */
    public static void onPlayerClone(net.minecraft.class_1657 p0, net.minecraft.class_1657 p1, boolean p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone(p0, p1, p2));
    }

    /** 上游成员 {@code onPlayerDestroyItem(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Lnet/minecraft/class_1268;)V}；语义未实现，调用即抛。 */
    public static void onPlayerDestroyItem(net.minecraft.class_1657 p0, net.minecraft.class_1799 p1, net.minecraft.class_1268 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent(p0, p1, p2));
    }

    /** 上游成员 {@code onPlayerFall(Lnet/minecraft/class_1657;FF)V}；语义未实现，调用即抛。 */
    public static void onPlayerFall(net.minecraft.class_1657 p0, float p1, float p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent(p0, p1, p2));
    }

    /** 上游成员 {@code onPlayerSpawnSet(Lnet/minecraft/class_1657;Lnet/minecraft/class_5321;Lnet/minecraft/class_2338;Z)Z}；语义未实现，调用即抛。 */
    public static boolean onPlayerSpawnSet(net.minecraft.class_1657 p0, net.minecraft.class_5321 p1, net.minecraft.class_2338 p2, boolean p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onPlayerWakeup(Lnet/minecraft/class_1657;ZZ)V}；语义未实现，调用即抛。 */
    public static void onPlayerWakeup(net.minecraft.class_1657 p0, boolean p1, boolean p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent(p0, p1, p2));
    }

    /** 上游成员 {@code onPotionAttemptBrew(Lnet/minecraft/class_2371;)Z}；语义未实现，调用即抛。 */
    public static boolean onPotionAttemptBrew(net.minecraft.class_2371 p0) {
        net.minecraft.class_2371 tmp = net.minecraft.class_2371.method_10213(p0.size(), net.minecraft.class_1799.field_8037);
        for (int x = 0; x < tmp.size(); x++) {
            tmp.set(x, ((net.minecraft.class_1799) p0.get(x)).method_7972());
        }
        net.neoforged.neoforge.event.brewing.PotionBrewEvent.Pre event = new net.neoforged.neoforge.event.brewing.PotionBrewEvent.Pre(tmp);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            boolean changed = false;
            for (int x = 0; x < p0.size(); x++) {
                changed |= net.minecraft.class_1799.method_7973((net.minecraft.class_1799) tmp.get(x), (net.minecraft.class_1799) p0.get(x));
                p0.set(x, event.getItem(x));
            }
            if (changed) {
                onPotionBrewed(p0);
            }
            return true;
        }
        return false;
    }

    /** 上游成员 {@code onPotionBrewed(Lnet/minecraft/class_2371;)V}；语义未实现，调用即抛。 */
    public static void onPotionBrewed(net.minecraft.class_2371 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.brewing.PotionBrewEvent.Post(p0));
    }

    /** 上游成员 {@code onProjectileImpact(Lnet/minecraft/class_1676;Lnet/minecraft/class_239;)Z}；语义未实现，调用即抛。 */
    public static boolean onProjectileImpact(net.minecraft.class_1676 p0, net.minecraft.class_239 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.ProjectileImpactEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onResourceReload(Lnet/minecraft/class_5350;Lnet/minecraft/class_5455;)Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List onResourceReload(net.minecraft.class_5350 p0, net.minecraft.class_5455 p1) {
        net.neoforged.neoforge.event.AddReloadListenerEvent event = new net.neoforged.neoforge.event.AddReloadListenerEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getListeners();
    }

    /** 上游成员 {@code onSleepFinished(Lnet/minecraft/class_3218;JJ)J}；语义未实现，调用即抛。 */
    public static long onSleepFinished(net.minecraft.class_3218 p0, long p1, long p2) {
        net.neoforged.neoforge.event.level.SleepFinishedTimeEvent event = new net.neoforged.neoforge.event.level.SleepFinishedTimeEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getNewTime();
    }

    /** 上游成员 {@code onStartEntityTracking(Lnet/minecraft/class_1297;Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void onStartEntityTracking(net.minecraft.class_1297 p0, net.minecraft.class_1657 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking(p1, p0));
    }

    /** 上游成员 {@code onStatAward(Lnet/minecraft/class_1657;Lnet/minecraft/class_3445;I)Lnet/neoforged/neoforge/event/StatAwardEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.StatAwardEvent onStatAward(net.minecraft.class_1657 p0, net.minecraft.class_3445 p1, int p2) {
        net.neoforged.neoforge.event.StatAwardEvent event = new net.neoforged.neoforge.event.StatAwardEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onStopEntityTracking(Lnet/minecraft/class_1297;Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void onStopEntityTracking(net.minecraft.class_1297 p0, net.minecraft.class_1657 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.StopTracking(p1, p0));
    }

    /** 上游成员 {@code onTrySpawnPortal(Lnet/minecraft/class_1936;Lnet/minecraft/class_2338;Ljava/util/Optional;)Ljava/util/Optional;}；语义未实现，调用即抛。 */
    public static java.util.Optional onTrySpawnPortal(net.minecraft.class_1936 p0, net.minecraft.class_2338 p1, java.util.Optional p2) {
        if (!p2.isPresent()) return p2;
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.PortalSpawnEvent(p0, p1, p0.method_8320(p1), (net.minecraft.class_2424) p2.get())).isCanceled() ? p2 : java.util.Optional.empty();
    }

    /** 上游成员 {@code onUseItemStop(Lnet/minecraft/class_1309;Lnet/minecraft/class_1799;I)Z}；语义未实现，调用即抛。 */
    public static boolean onUseItemStop(net.minecraft.class_1309 p0, net.minecraft.class_1799 p1, int p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop(p0, p1, p2)).isCanceled();
    }
}
