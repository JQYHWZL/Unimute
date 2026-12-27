package net.neoforged.neoforge.common;

/**
 * NeoForge 1.21.1 注入点面垫片：{@code net.neoforged.neoforge.common.CommonHooks}。
 *
 * <p>upstream: NeoForge 1.21.1 {@code net/neoforged/neoforge/common/CommonHooks.java}。
 * <p>本类承载注入点面引用的 61 个成员；语义尚未实现，调用即抛
 * {@code SHIM_MEMBER_UNIMPLEMENTED}（加载器能力缺口，不是模组写错）。
 */
public final class CommonHooks {
    private CommonHooks() {
    }

    /** 上游成员 {@code canContinueUsing(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;)Z}；语义未实现，调用即抛。 */
    public static boolean canContinueUsing(net.minecraft.class_1799 p0, net.minecraft.class_1799 p1) {
        if (!p0.method_7960() && !p1.method_7960()) {
            return ((net.minecraftforge.common.extensions.IForgeItem) p0.method_7909()).canContinueUsing(p0, p1);
        }
        return false;
    }

    /** 上游成员 {@code canCropGrow(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Z)Z}；语义未实现，调用即抛。 */
    public static boolean canCropGrow(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2, boolean p3) {
        net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre ev = new net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(ev);
        return ev.getResult() == net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result.GROW || (ev.getResult() == net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result.DEFAULT && p3);
    }

    /** 上游成员 {@code canEntityDestroy(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_1309;)Z}；语义未实现，调用即抛。 */
    public static boolean canEntityDestroy(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_1309 p2) {
        if (!p0.method_8477(p1)) return false;
        net.minecraft.class_2680 state = p0.method_8320(p1);
        boolean blockAllows;
        if (p2 instanceof net.minecraft.class_1510) {
            blockAllows = !state.method_26164(net.minecraft.class_3481.field_17753);
        } else if (p2 instanceof net.minecraft.class_1528) {
            blockAllows = state.method_26215() || net.minecraft.class_1528.method_6883(state);
        } else {
            blockAllows = true;
        }
        return net.neoforged.neoforge.event.EventHooks.canEntityGrief(p0, p2) && blockAllows
                && net.neoforged.neoforge.event.EventHooks.onEntityDestroyBlock(p2, p1, state);
    }

    /** 上游成员 {@code canUseEntitySelectors(Lnet/minecraft/class_2172;)Z}；语义未实现，调用即抛。 */
    public static boolean canUseEntitySelectors(net.minecraft.class_2172 p0) {
        return selectorsAllowed();
    }

    private static boolean selectorsAllowed() {
        try {
            java.lang.reflect.Field field = net.minecraft.class_2303.class.getDeclaredField("field_10846");
            field.setAccessible(true);
            return field.getBoolean(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("读取 EntitySelectorParser 的 allowSelectors 失败", failure);
        }
    }

    /** 上游成员 {@code extractLookupProvider(Lnet/minecraft/class_6903;)Lnet/minecraft/class_7225.class_7874;}；按上游语义实现。 */
    public static net.minecraft.class_7225.class_7874 extractLookupProvider(net.minecraft.class_6903 p0) {
        Object adapter = readDeclaredField(p0, "field_40852");
        if (adapter != null && adapter.getClass().getName().equals("net.minecraft.class_6903$class_9683")) {
            Object provider = readDeclaredField(adapter, "field_51501");
            if (provider instanceof net.minecraft.class_7225.class_7874) {
                return (net.minecraft.class_7225.class_7874) provider;
            }
        }
        throw new IllegalArgumentException("Registry ops has lookup provider " + adapter + " which is not a HolderLookupAdapter");
    }

    private static Object readDeclaredField(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("读取 RegistryOps 字段 " + name + " 失败", failure);
        }
    }

    /** 上游成员 {@code fireBlockBreak(Lnet/minecraft/class_1937;Lnet/minecraft/class_1934;Lnet/minecraft/class_3222;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)Lnet/neoforged/neoforge/event/level/BlockEvent$BreakEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.level.BlockEvent.BreakEvent fireBlockBreak(net.minecraft.class_1937 p0, net.minecraft.class_1934 p1, net.minecraft.class_3222 p2, net.minecraft.class_2338 p3, net.minecraft.class_2680 p4) {
        boolean preCancelEvent = false;
        net.minecraft.class_1799 itemstack = p2.method_6047();
        if (!itemstack.method_7960() && !itemstack.method_7909().method_7885(p4, p0, p3, p2)) {
            preCancelEvent = true;
        }
        if (p2.method_21701(p0, p3, p1)) {
            preCancelEvent = true;
        }
        if (p4.method_26204() instanceof net.minecraft.class_5552 && !p2.method_7338()) {
            preCancelEvent = true;
        }
        net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(p0, p3, p4, p2);
        event.setCanceled(preCancelEvent);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            p0.method_8413(p3, p4, p4, 3);
        }
        return event;
    }

    /** 上游成员 {@code fireCriticalHit(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;ZF)Lnet/neoforged/neoforge/event/entity/player/CriticalHitEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.CriticalHitEvent fireCriticalHit(net.minecraft.class_1657 p0, net.minecraft.class_1297 p1, boolean p2, float p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.CriticalHitEvent(p0, p1, p3, p2));
    }

    /** 上游成员 {@code fireCropGrowPost(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)V}；语义未实现，调用即抛。 */
    public static void fireCropGrowPost(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.block.CropGrowEvent.Post(p0, p1, p2, p0.method_8320(p1)));
    }

    /** 上游成员 {@code fireSweepAttack(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;Z)Lnet/neoforged/neoforge/event/entity/player/SweepAttackEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.SweepAttackEvent fireSweepAttack(net.minecraft.class_1657 p0, net.minecraft.class_1297 p1, boolean p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.SweepAttackEvent(p0, p1, p2));
    }

    /** 上游成员 {@code getAttributesView()Ljava/util/Map;}；语义未实现，调用即抛。 */
    private static final java.util.Map<Object, Object> FORGE_ATTRIBUTES = new java.util.HashMap<>();

    public static java.util.Map getAttributesView() {
        return java.util.Collections.unmodifiableMap(FORGE_ATTRIBUTES);
    }

    /** 上游成员 {@code getEntityVisibilityMultiplier(Lnet/minecraft/class_1309;Lnet/minecraft/class_1297;D)D}；语义未实现，调用即抛。 */
    public static double getEntityVisibilityMultiplier(net.minecraft.class_1309 p0, net.minecraft.class_1297 p1, double p2) {
        net.neoforged.neoforge.event.entity.living.LivingEvent.LivingVisibilityEvent event = new net.neoforged.neoforge.event.entity.living.LivingEvent.LivingVisibilityEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return Math.max(0, event.getVisibilityModifier());
    }

    /** 上游成员 {@code getModDataPacks()Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List getModDataPacks() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=getModDataPacks()Ljava/util/List; capability=stub");
    }

    /** 上游成员 {@code getModDataPacksWithVanilla()Ljava/util/List;}；语义未实现，调用即抛。 */
    public static java.util.List getModDataPacksWithVanilla() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=getModDataPacksWithVanilla()Ljava/util/List; capability=stub");
    }

    /** 上游成员 {@code getProjectile(Lnet/minecraft/class_1309;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;)Lnet/minecraft/class_1799;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1799 getProjectile(net.minecraft.class_1309 p0, net.minecraft.class_1799 p1, net.minecraft.class_1799 p2) {
        net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent event = new net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getProjectileItemStack();
    }

    /** 上游成员 {@code getSerializer(ILnet/minecraft/class_3513;)Lnet/minecraft/class_2941;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_2941 getSerializer(int p0, net.minecraft.class_3513 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=getSerializer(ILnet/minecraft/class_3513;)Lnet/minecraft/class_2941; capability=stub");
    }

    /** 上游成员 {@code getSerializerId(Lnet/minecraft/class_2941;Lnet/minecraft/class_3513;)I}；语义未实现，调用即抛。 */
    public static int getSerializerId(net.minecraft.class_2941 p0, net.minecraft.class_3513 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=getSerializerId(Lnet/minecraft/class_2941;Lnet/minecraft/class_3513;)I capability=stub");
    }

    /** 上游成员 {@code getServerChatSubmittedDecorator()Lnet/minecraft/class_7492;}；按上游语义实现。 */
    public static net.minecraft.class_7492 getServerChatSubmittedDecorator() {
        return (sender, message) -> {
            if (sender == null) {
                return message;
            }
            net.neoforged.neoforge.event.ServerChatEvent event =
                    new net.neoforged.neoforge.event.ServerChatEvent(sender, message.getString(), message);
            return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? null : event.getMessage();
        };
    }

    /** 上游成员 {@code handleBlockDrops(Lnet/minecraft/class_3218;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;Lnet/minecraft/class_2586;Ljava/util/List;Lnet/minecraft/class_1297;Lnet/minecraft/class_1799;)V}；语义未实现，调用即抛。 */
    public static void handleBlockDrops(net.minecraft.class_3218 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2, net.minecraft.class_2586 p3, java.util.List p4, net.minecraft.class_1297 p5, net.minecraft.class_1799 p6) {
        net.neoforged.neoforge.event.level.BlockDropsEvent event = new net.neoforged.neoforge.event.level.BlockDropsEvent(p0, p1, p2, p3, p4, p5, p6);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            for (net.minecraft.class_1542 entity : event.getDrops()) {
                p0.method_8649(entity);
            }
            p2.method_26180(p0, p1, p6, false);
            if (event.getDroppedExperience() > 0) {
                popExperience(p2.method_26204(), p0, p1, event.getDroppedExperience());
            }
        }
    }

    /** 上游成员 {@code isEntityInvulnerableTo(Lnet/minecraft/class_1297;Lnet/minecraft/class_1282;Z)Z}；语义未实现，调用即抛。 */
    public static boolean isEntityInvulnerableTo(net.minecraft.class_1297 p0, net.minecraft.class_1282 p1, boolean p2) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent(p0, p1, p2)).isInvulnerable();
    }

    /** 上游成员 {@code isLivingOnLadder(Lnet/minecraft/class_2680;Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_1309;)Ljava/util/Optional;}；语义未实现，调用即抛。 */
    public static java.util.Optional isLivingOnLadder(net.minecraft.class_2680 p0, net.minecraft.class_1937 p1, net.minecraft.class_2338 p2, net.minecraft.class_1309 p3) {
        if (p3 instanceof net.minecraft.class_1657 && p3.method_7325()) {
            return java.util.Optional.empty();
        }
        return p0.method_26164(net.minecraft.class_3481.field_22414) ? java.util.Optional.of(p2) : java.util.Optional.empty();
    }

    /** 上游成员 {@code lootPoolsCodec(Ljava/util/function/BiConsumer;)Lcom/mojang/serialization/Codec;}；语义未实现，调用即抛。 */
    public static com.mojang.serialization.Codec lootPoolsCodec(java.util.function.BiConsumer p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=lootPoolsCodec(Ljava/util/function/BiConsumer;)Lcom/mojang/serialization/Codec; capability=stub");
    }

    /** 上游成员 {@code onAnvilRepair(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;)F}；语义未实现，调用即抛。 */
    public static float onAnvilRepair(net.minecraft.class_1657 p0, net.minecraft.class_1799 p1, net.minecraft.class_1799 p2, net.minecraft.class_1799 p3) {
        net.neoforged.neoforge.event.entity.player.AnvilRepairEvent e = new net.neoforged.neoforge.event.entity.player.AnvilRepairEvent(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(e);
        return e.getBreakChance();
    }

    /** 上游成员 {@code onArmorHurt(Lnet/minecraft/class_1282;[Lnet/minecraft/class_1304;FLnet/minecraft/class_1309;)V}；语义未实现，调用即抛。 */
    public static void onArmorHurt(net.minecraft.class_1282 p0, net.minecraft.class_1304[] p1, float p2, net.minecraft.class_1309 p3) {
        java.util.EnumMap<net.minecraft.class_1304, net.neoforged.neoforge.event.entity.living.ArmorHurtEvent.ArmorEntry> armorMap =
                new java.util.EnumMap<>(net.minecraft.class_1304.class);
        for (net.minecraft.class_1304 slot : p1) {
            net.minecraft.class_1799 armorPiece = p3.method_6118(slot);
            if (armorPiece.method_7960()) continue;
            float damageAfterFireResist = (armorPiece.method_7909() instanceof net.minecraft.class_1738 && armorPiece.method_7909() instanceof net.minecraft.class_1738) ? p2 : 0;
            armorMap.put(slot, new net.neoforged.neoforge.event.entity.living.ArmorHurtEvent.ArmorEntry(armorPiece, damageAfterFireResist));
        }
        net.neoforged.neoforge.event.entity.living.ArmorHurtEvent event = net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.entity.living.ArmorHurtEvent(armorMap, p3, p0));
        if (event.isCanceled()) return;
        event.getArmorMap().forEach((slot, entry) -> entry.armorItemStack.method_7956((int) entry.newDamage, null, null, e -> { }));
    }

    /** 上游成员 {@code onChangeGameType(Lnet/minecraft/class_1657;Lnet/minecraft/class_1934;Lnet/minecraft/class_1934;)Lnet/minecraft/class_1934;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1934 onChangeGameType(net.minecraft.class_1657 p0, net.minecraft.class_1934 p1, net.minecraft.class_1934 p2) {
        if (p1 != p2) {
            net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent evt = new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent(p0, p1, p2);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
            return evt.isCanceled() ? null : evt.getNewGameMode();
        }
        return p2;
    }

    /** 上游成员 {@code onChunkUnload(Lnet/minecraft/class_4153;Lnet/minecraft/class_2791;)V}；按上游语义实现。 */
    public static void onChunkUnload(net.minecraft.class_4153 p0, net.minecraft.class_2791 p1) {
        net.minecraft.class_1923 chunkPos = p1.method_12004();
        p0.method_20436(chunkPos);
        net.minecraft.class_5539 height = (net.minecraft.class_5539) p1;
        int minSectionY = net.minecraft.class_4076.method_18675(height.method_31607());
        int sectionsCount = height.method_32890();
        for (int currentSectionY = 0; currentSectionY < sectionsCount; currentSectionY++) {
            long sectionPosKey = net.minecraft.class_4076.method_18685(chunkPos.field_9181, minSectionY + currentSectionY, chunkPos.field_9180);
            invokePoiRemove(p0, sectionPosKey);
        }
    }

    private static void invokePoiRemove(net.minecraft.class_4153 poiManager, long sectionPosKey) {
        java.lang.reflect.Method found = null;
        for (Class<?> type = poiManager.getClass(); type != null && found == null; type = type.getSuperclass()) {
            for (java.lang.reflect.Method candidate : type.getDeclaredMethods()) {
                if (candidate.getName().equals("method_19288")
                        && candidate.getParameterCount() == 1
                        && candidate.getParameterTypes()[0] == long.class) {
                    found = candidate;
                }
            }
        }
        if (found == null) {
            throw new IllegalStateException("PoiManager 上找不到 remove(long)（method_19288）");
        }
        try {
            found.setAccessible(true);
            found.invoke(poiManager, Long.valueOf(sectionPosKey));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("PoiManager.remove(long) 调用失败", failure);
        }
    }

    /** 上游成员 {@code onClientMineHold(Lnet/minecraft/class_1657;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;)Lnet/neoforged/neoforge/event/entity/player/PlayerInteractEvent$LeftClickBlock;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock onClientMineHold(net.minecraft.class_1657 p0, net.minecraft.class_2338 p1, net.minecraft.class_2350 p2) {
        net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock evt = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(p0, p1, p2, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt;
    }

    /** 上游成员 {@code onDamageBlock(Lnet/minecraft/class_1309;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;Z)Lnet/neoforged/neoforge/event/entity/living/LivingShieldBlockEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent onDamageBlock(net.minecraft.class_1309 p0, net.neoforged.neoforge.common.damagesource.DamageContainer p1, boolean p2) {
        net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent e = new net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(e);
        return e;
    }

    /** 上游成员 {@code onDifficultyChange(Lnet/minecraft/class_1267;Lnet/minecraft/class_1267;)V}；语义未实现，调用即抛。 */
    public static void onDifficultyChange(net.minecraft.class_1267 p0, net.minecraft.class_1267 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.DifficultyChangeEvent(p0, p1));
    }

    /** 上游成员 {@code onEmptyClick(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)V}；语义未实现，调用即抛。 */
    public static void onEmptyClick(net.minecraft.class_1657 p0, net.minecraft.class_1268 p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickEmpty(p0, p1));
    }

    /** 上游成员 {@code onEmptyLeftClick(Lnet/minecraft/class_1657;)V}；语义未实现，调用即抛。 */
    public static void onEmptyLeftClick(net.minecraft.class_1657 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty(p0));
    }

    /** 上游成员 {@code onEntityEnterSection(Lnet/minecraft/class_1297;JJ)V}；语义未实现，调用即抛。 */
    public static void onEntityEnterSection(net.minecraft.class_1297 p0, long p1, long p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityEvent.EnteringSection(p0, p1, p2));
    }

    /** 上游成员 {@code onEntityIncomingDamage(Lnet/minecraft/class_1309;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)Z}；语义未实现，调用即抛。 */
    public static boolean onEntityIncomingDamage(net.minecraft.class_1309 p0, net.neoforged.neoforge.common.damagesource.DamageContainer p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onGrindstoneChange(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1263;I)I}；语义未实现，调用即抛。 */
    public static int onGrindstoneChange(net.minecraft.class_1799 p0, net.minecraft.class_1799 p1, net.minecraft.class_1263 p2, int p3) {
        net.neoforged.neoforge.event.GrindstoneEvent.OnPlaceItem e = new net.neoforged.neoforge.event.GrindstoneEvent.OnPlaceItem(p0, p1, p3);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(e).isCanceled()) {
            p2.method_5447(0, net.minecraft.class_1799.field_8037);
            return -1;
        }
        if (e.getOutput().method_7960()) return Integer.MIN_VALUE;
        p2.method_5447(0, e.getOutput());
        return e.getXp();
    }

    /** 上游成员 {@code onInteractEntity(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1269;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1269 onInteractEntity(net.minecraft.class_1657 p0, net.minecraft.class_1297 p1, net.minecraft.class_1268 p2) {
        net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract evt = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(p0, p2, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt.isCanceled() ? evt.getCancellationResult() : null;
    }

    /** 上游成员 {@code onItemRightClick(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;)Lnet/minecraft/class_1269;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1269 onItemRightClick(net.minecraft.class_1657 p0, net.minecraft.class_1268 p1) {
        net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem evt = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt.isCanceled() ? evt.getCancellationResult() : null;
    }

    /** 上游成员 {@code onItemStackedOn(Lnet/minecraft/class_1799;Lnet/minecraft/class_1799;Lnet/minecraft/class_1735;Lnet/minecraft/class_5536;Lnet/minecraft/class_1657;Lnet/minecraft/class_5630;)Z}；语义未实现，调用即抛。 */
    public static boolean onItemStackedOn(net.minecraft.class_1799 p0, net.minecraft.class_1799 p1, net.minecraft.class_1735 p2, net.minecraft.class_5536 p3, net.minecraft.class_1657 p4, net.minecraft.class_5630 p5) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ItemStackedOnOtherEvent(p0, p1, p2, p3, p4, p5)).isCanceled();
    }

    /** 上游成员 {@code onLeftClickBlock(Lnet/minecraft/class_1657;Lnet/minecraft/class_2338;Lnet/minecraft/class_2350;Lnet/minecraft/class_2846.class_2847;)Lnet/neoforged/neoforge/event/entity/player/PlayerInteractEvent$LeftClickBlock;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock onLeftClickBlock(net.minecraft.class_1657 p0, net.minecraft.class_2338 p1, net.minecraft.class_2350 p2, net.minecraft.class_2846.class_2847 p3) {
        net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock evt = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(p0, p1, p2, net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.convert(p3));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt;
    }

    /** 上游成员 {@code onLivingBreathe(Lnet/minecraft/class_1309;II)V}；语义未实现，调用即抛。 */
    public static void onLivingBreathe(net.minecraft.class_1309 p0, int p1, int p2) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=onLivingBreathe(Lnet/minecraft/class_1309;II)V capability=stub");
    }

    /** 上游成员 {@code onLivingChangeTarget(Lnet/minecraft/class_1309;Lnet/minecraft/class_1309;Lnet/neoforged/neoforge/event/entity/living/LivingChangeTargetEvent$ILivingTargetType;)Lnet/neoforged/neoforge/event/entity/living/LivingChangeTargetEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent onLivingChangeTarget(net.minecraft.class_1309 p0, net.minecraft.class_1309 p1, net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent.ILivingTargetType p2) {
        net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event = new net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent(p0, p1, p2);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onLivingDamagePost(Lnet/minecraft/class_1309;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)V}；语义未实现，调用即抛。 */
    public static void onLivingDamagePost(net.minecraft.class_1309 p0, net.neoforged.neoforge.common.damagesource.DamageContainer p1) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(p0, p1));
    }

    /** 上游成员 {@code onLivingDamagePre(Lnet/minecraft/class_1309;Lnet/neoforged/neoforge/common/damagesource/DamageContainer;)F}；语义未实现，调用即抛。 */
    public static float onLivingDamagePre(net.minecraft.class_1309 p0, net.neoforged.neoforge.common.damagesource.DamageContainer p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre(p0, p1)).getNewDamage();
    }

    /** 上游成员 {@code onLivingDeath(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;)Z}；语义未实现，调用即抛。 */
    public static boolean onLivingDeath(net.minecraft.class_1309 p0, net.minecraft.class_1282 p1) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code onLivingDrops(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;Ljava/util/Collection;Z)Z}；语义未实现，调用即抛。 */
    public static boolean onLivingDrops(net.minecraft.class_1309 p0, net.minecraft.class_1282 p1, java.util.Collection p2, boolean p3) {
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDropsEvent(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onLivingFall(Lnet/minecraft/class_1309;FF)[F}；语义未实现，调用即抛。 */
    public static float[] onLivingFall(net.minecraft.class_1309 p0, float p1, float p2) {
        net.neoforged.neoforge.event.entity.living.LivingFallEvent event = new net.neoforged.neoforge.event.entity.living.LivingFallEvent(p0, p1, p2);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() ? null : new float[] {event.getDistance(), event.getDamageMultiplier()};
    }

    /** 上游成员 {@code onLivingJump(Lnet/minecraft/class_1309;)V}；语义未实现，调用即抛。 */
    public static void onLivingJump(net.minecraft.class_1309 p0) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent(p0));
    }

    /** 上游成员 {@code onLivingKnockBack(Lnet/minecraft/class_1309;FDD)Lnet/neoforged/neoforge/event/entity/living/LivingKnockBackEvent;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent onLivingKnockBack(net.minecraft.class_1309 p0, float p1, double p2, double p3) {
        net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event = new net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onLivingSwapHandItems(Lnet/minecraft/class_1309;)Lnet/neoforged/neoforge/event/entity/living/LivingSwapItemsEvent$Hands;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent.Hands onLivingSwapHandItems(net.minecraft.class_1309 p0) {
        net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent.Hands event = new net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent.Hands(p0);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** 上游成员 {@code onLivingUseTotem(Lnet/minecraft/class_1309;Lnet/minecraft/class_1282;Lnet/minecraft/class_1799;Lnet/minecraft/class_1268;)Z}；语义未实现，调用即抛。 */
    public static boolean onLivingUseTotem(net.minecraft.class_1309 p0, net.minecraft.class_1282 p1, net.minecraft.class_1799 p2, net.minecraft.class_1268 p3) {
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code onNoteChange(Lnet/minecraft/class_1937;Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;II)I}；语义未实现，调用即抛。 */
    public static int onNoteChange(net.minecraft.class_1937 p0, net.minecraft.class_2338 p1, net.minecraft.class_2680 p2, int p3, int p4) {
        net.neoforged.neoforge.event.level.NoteBlockEvent.Change event = new net.neoforged.neoforge.event.level.NoteBlockEvent.Change(p0, p1, p2, p3, p4);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) return -1;
        return event.getVanillaNoteId();
    }

    /** 上游成员 {@code onPlaceItemIntoWorld(Lnet/minecraft/class_1838;)Lnet/minecraft/class_1269;}；语义未实现，调用即抛。 */
    public static net.minecraft.class_1269 onPlaceItemIntoWorld(net.minecraft.class_1838 p0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=onPlaceItemIntoWorld(Lnet/minecraft/class_1838;)Lnet/minecraft/class_1269; capability=stub");
    }

    /** 上游成员 {@code onPlayerAttackTarget(Lnet/minecraft/class_1657;Lnet/minecraft/class_1297;)Z}；按上游语义实现。 */
    public static boolean onPlayerAttackTarget(net.minecraft.class_1657 p0, net.minecraft.class_1297 p1) {
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.AttackEntityEvent(p0, p1)).isCanceled()) {
            return false;
        }
        net.minecraft.class_1799 stack = p0.method_6047();
        return stack.method_7960() || !((net.minecraftforge.common.extensions.IForgeItem) (Object) stack.method_7909()).onLeftClickEntity(stack, p0, p1);
    }

    /** 上游成员 {@code onPlayerEnchantItem(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Ljava/util/List;)V}；语义未实现，调用即抛。 */
    public static void onPlayerEnchantItem(net.minecraft.class_1657 p0, net.minecraft.class_1799 p1, java.util.List p2) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEnchantItemEvent(p0, p1, p2));
    }

    /** 上游成员 {@code onPlayerTossEvent(Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;Z)Lnet/minecraft/class_1542;}；按上游语义实现。 */
    public static net.minecraft.class_1542 onPlayerTossEvent(net.minecraft.class_1657 p0, net.minecraft.class_1799 p1, boolean p2) {
        ((net.minecraftforge.common.extensions.IForgeEntity) p0).captureDrops(new java.util.ArrayList<>());
        net.minecraft.class_1542 ret = p0.method_7329(p1, false, p2);
        ((net.minecraftforge.common.extensions.IForgeEntity) p0).captureDrops(null);
        if (ret == null) {
            return null;
        }
        net.neoforged.neoforge.event.entity.item.ItemTossEvent event = new net.neoforged.neoforge.event.entity.item.ItemTossEvent(ret, p0);
        if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()) {
            return null;
        }
        if (!p0.method_37908().method_8608()) {
            p0.method_37908().method_8649(event.getEntity());
        }
        return event.getEntity();
    }

    /** 上游成员 {@code onRightClickBlock(Lnet/minecraft/class_1657;Lnet/minecraft/class_1268;Lnet/minecraft/class_2338;Lnet/minecraft/class_3965;)Lnet/neoforged/neoforge/event/entity/player/PlayerInteractEvent$RightClickBlock;}；语义未实现，调用即抛。 */
    public static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock onRightClickBlock(net.minecraft.class_1657 p0, net.minecraft.class_1268 p1, net.minecraft.class_2338 p2, net.minecraft.class_3965 p3) {
        net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock evt = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(p0, p1, p2, p3);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(evt);
        return evt;
    }

    /** 上游成员 {@code onTravelToDimension(Lnet/minecraft/class_1297;Lnet/minecraft/class_5321;)Z}；语义未实现，调用即抛。 */
    public static boolean onTravelToDimension(net.minecraft.class_1297 p0, net.minecraft.class_5321 p1) {
        net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event = new net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent(p0, p1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return !event.isCanceled();
    }

    /** 上游成员 {@code onVanillaGameEvent(Lnet/minecraft/class_1937;Lnet/minecraft/class_6880;Lnet/minecraft/class_243;Lnet/minecraft/class_5712.class_7397;)Z}；语义未实现，调用即抛。 */
    public static boolean onVanillaGameEvent(net.minecraft.class_1937 p0, net.minecraft.class_6880 p1, net.minecraft.class_243 p2, net.minecraft.class_5712.class_7397 p3) {
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.VanillaGameEvent(p0, p1, p2, p3)).isCanceled();
    }

    /** 上游成员 {@code readAdditionalLevelSaveData(Lnet/minecraft/class_2487;Lnet/minecraft/class_32.class_7411;)V}；语义未实现，调用即抛。 */
    public static void readAdditionalLevelSaveData(net.minecraft.class_2487 p0, net.minecraft.class_32.class_7411 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=readAdditionalLevelSaveData(Lnet/minecraft/class_2487;Lnet/minecraft/class_32.class_7411;)V capability=stub");
    }

    /** 上游 {@code resolveLookup}：有当前服务端时取 {@code server.registryAccess().lookup(key)}，否则转到客户端当前关卡的注册表；都取不到返回 {@code null}。 */
    public static net.minecraft.class_7225.class_7226 resolveLookup(net.minecraft.class_5321 p0) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return (net.minecraft.class_7225.class_7226) server.method_30611().method_46759(p0).orElse(null);
        }
        return net.neoforged.neoforge.client.ClientHooks.resolveLookup(p0);
    }

    /** 上游成员 {@code shouldSuppressEnderManAnger(Lnet/minecraft/class_1560;Lnet/minecraft/class_1657;Lnet/minecraft/class_1799;)Z}；语义未实现，调用即抛。 */
    public static boolean shouldSuppressEnderManAnger(net.minecraft.class_1560 p0, net.minecraft.class_1657 p1, net.minecraft.class_1799 p2) {
        if (((net.minecraftforge.common.extensions.IForgeItem) p2.method_7909()).isEnderMask(p2, p1, p0)) {
            return true;
        }
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.entity.living.EnderManAngerEvent(p0, p1)).isCanceled();
    }

    /** 上游成员 {@code wrapRegistryLookup(Lnet/minecraft/class_7225.class_7226;)Lnet/minecraft/class_7225.class_7226;}；按上游语义实现。 */
    public static net.minecraft.class_7225.class_7226 wrapRegistryLookup(final net.minecraft.class_7225.class_7226 p0) {
        return new net.minecraft.class_7225.class_7226.class_7875() {
            @Override
            public net.minecraft.class_7225.class_7226 method_46725() {
                return p0;
            }

            @Override
            public java.util.stream.Stream method_42020() {
                return java.util.stream.Stream.empty();
            }

            @Override
            public java.util.Optional method_46733(net.minecraft.class_6862 key) {
                return java.util.Optional.of(net.minecraft.class_6885.method_45924(p0, key));
            }
        };
    }

    /** 上游成员 {@code writeAdditionalLevelSaveData(Lnet/minecraft/class_5219;Lnet/minecraft/class_2487;)V}；语义未实现，调用即抛。 */
    public static void writeAdditionalLevelSaveData(net.minecraft.class_5219 p0, net.minecraft.class_2487 p1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.common.CommonHooks member=writeAdditionalLevelSaveData(Lnet/minecraft/class_5219;Lnet/minecraft/class_2487;)V capability=stub");
    }

    /** 1.20.1 的 {@code Block#popExperience} 是 protected；按上游语义原样调用。 */
    private static void popExperience(net.minecraft.class_2248 block, net.minecraft.class_3218 level, net.minecraft.class_2338 pos, int amount) {
        try {
            java.lang.reflect.Method method = net.minecraft.class_2248.class.getDeclaredMethod("method_9583",
                    net.minecraft.class_3218.class, net.minecraft.class_2338.class, int.class);
            method.setAccessible(true);
            method.invoke(block, level, pos, amount);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("调用 Block#popExperience 失败", failure);
        }
    }
}
