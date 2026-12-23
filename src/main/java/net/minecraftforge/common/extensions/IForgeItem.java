package net.minecraftforge.common.extensions;

import dev.unimute.failure.CapabilityGapCodes;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraft.class_1309;
import net.minecraft.class_2680;
import net.minecraft.class_3956;

/**
 * Forge 给 {@code Item} 加的扩展接口（对标 Forge 47.4.28
 * {@code net.minecraftforge.common.extensions.IForgeItem}）。
 *
 * <p><b>为什么这个接口必须存在</b>：模组调用的 {@code itemStack.getBurnTime(type)}、
 * {@code blockState.isCorrectToolForDrops(stack)} 这类方法**不是原版类上的成员**，而是 Forge 让
 * {@code Item} / {@code ItemStack} 实现的接口里的 {@code default}。我们自己不往原版类里塞成员（那样会和
 * 原版已有的成员撞），所以正确形态是：**接口在这里，接收者类由 L5 在类加载时补 {@code interfaces}**。
 *
 * <p><b>已实现（语义照 {@code javap -p -c} 抄）</b>：
 * <ul>
 *   <li>{@link #getBurnTime(class_1799, class_3956)} —— 字节码就是 {@code iconst_m1 / ireturn}，
 *       即**恒 −1**。这不是偷懒：−1 的含义是「这个物品没有自定义燃烧时间」，调用方（燃料表）据此回落到原版查表。
 *       返回 0 才是错——0 会被当成「不燃烧」。</li>
 *   <li>{@link #isCorrectToolForDrops(class_1799, class_2680)} —— 字节码是
 *       {@code self().isCorrectToolForDrops(state)}，即转调原版 {@code Item#method_7856}。
 *       **不许在这里自己比工具类型**：原版那条已经处理了 tier 与方块标签，重写一遍必然漂移。</li>
 *   <li>{@link #self()} —— 上游是 {@code (Item)(Object)this}，泛型桥接的标准写法。</li>
 * </ul>
 *
 * <p><b>未声明</b>：上游这个接口还有 {@code getMaxStackSize}、{@code onHorseArmorTick}、{@code damageItem}、
 * {@code onItemUseFirst} 等二十余个成员，它们要么需要原版上下文对象、要么要靠宿主生命周期才有意义。
 * 这一批只做 {@code registries}/`crafting` 这两条线上被真实引用的那几个；其余按同一标准逐条补，
 * 补的时候一律以 {@code javap -p -c} 为准。
 */
public interface IForgeItem {

    /** 上游 {@code default Item self()}：把 {@code this} 收回具体类型。 */
    @SuppressWarnings("unchecked")
    default class_1792 self() {
        return (class_1792) (Object) this;
    }

    /**
     * 自定义燃烧时间（tick）。上游恒返回 −1：表示「没有自定义值，按原版燃料表走」。
     * 模组覆盖它给出自己的燃烧时长。
     */
    default int getBurnTime(class_1799 stack, class_3956<?> recipeType) {
        return -1;
    }

    /** 这个物品当工具用时能不能正确采集该方块；转调原版实现（上游同一调用）。 */
    default boolean isCorrectToolForDrops(class_1799 stack, class_2680 state) {
        return self().method_7856(state);
    }

    /**
     * 手持这个物品能不能破掉对方的盾。
     *
     * <p>上游 47.4.28 的字节码只有一条：{@code return attacker.canDisableShield();}（{@code LivingEntity}
     * 上的原版方法 {@code method_42149}，不是我们补的）。默认实现因此与攻击者状态一致；
     * 真正会返回 true 的是斧类（{@code AxeItem} 覆写了这条）。
     */
    default boolean canDisableShield(class_1799 stack, class_1799 shield, class_1309 entity, class_1309 attacker) {
        return attacker.method_42149();
    }

    /**
     * {@code ItemStack} 上这个物品的能力面（对标 Forge 1.20.1 / 47.4.x 的
     * {@code IForgeItem#initCapabilities(ItemStack, CompoundTag)}）。
     *
     * <p>上游默认体是 {@code ShulkerItemStackInvWrapper.createDefaultProvider(stack)}：潜影盒类型返回承载
     * inventory 的 {@code ICapabilityProvider}，其余返回 {@code null}。那个 wrapper 我们没有
     * （`IItemHandler` + NBT 承载 + 17 个潜影盒变体判断，是一整类），所以：
     *
     * <ul>
     *   <li>非潜影盒：返回 {@code null}，**与上游一致**；</li>
     *   <li>潜影盒命中：默认返回 {@code null} 并打一行 {@code GAP}，
     *       形如 {@code GAP ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM item=… surface=ITEMSTACK_CAPABILITY}，
     *       归因为**我方债**（能力缺口），继续加载；{@code --strict} 下由宿主侧读这行中止（未接线）。</li>
     * </ul>
     *
     * <p><b>两处与「教科书实现」不同的地方，都有理由</b>：
     * <ol>
     *   <li><b>没有单独的码常量、也没有单独的去重状态类</b>。接口字段一律 {@code public static final}，
     *       往里加常量会给公开面多一条上游没有的差异（`ShimSurfaceCompletenessTest` 记成 {@code EXTRA}）；
     *       而在同一包里新建一个包私有持有类**同样会**多一条 `EXTRA`（实测过：`ItemCapabilityGaps` 就是这么红的）。
     *       把状态挪到 `dev/unimute/**` 是更干净的做法，但那条路径不属于本泳道，所以这里选择内联。</li>
     *   <li><b>每次命中都打一行，未去重</b>。没有可变静态状态（接口放不了），所以放弃了「只打一次」。
     *       潜影盒的能力查询不频繁，一行一条换成「没有状态、没有多余类型」是更小的代价；
     *       若将来宿主侧接 `dev.unimute/**` 的缺口台账，这一行会被合并计数，届时可去掉本方法内的重复。</li>
     * </ol>
     *
     * <p>17 个变体是上游 {@code createDefaultProvider} 里被逐个比较的
     * {@code Items.f_42224_} … {@code f_42275_}，经 `srg→intermediary` 映射成 {@code class_1802.field_xxxx}，
     * 与上游逐个对应，不是猜的。
     */
    default net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(
            class_1799 stack, net.minecraft.class_2487 nbt) {
        class_1792 item = stack.method_7909();
        boolean shulker = item == class_1802.field_8545
                || item == class_1802.field_8722
                || item == class_1802.field_8380
                || item == class_1802.field_8050
                || item == class_1802.field_8829
                || item == class_1802.field_8271
                || item == class_1802.field_8548
                || item == class_1802.field_8520
                || item == class_1802.field_8627
                || item == class_1802.field_8451
                || item == class_1802.field_8213
                || item == class_1802.field_8816
                || item == class_1802.field_8350
                || item == class_1802.field_8584
                || item == class_1802.field_8461
                || item == class_1802.field_8676
                || item == class_1802.field_8268;
        if (shulker) {
            System.out.println("GAP " + CapabilityGapCodes.Code.ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM.code()
                    + " item=" + item
                    + " surface=ITEMSTACK_CAPABILITY"
                    + " —— 我们没有 ShulkerItemStackInvWrapper，潜影盒的 inventory 能力不会提供；"
                    + "默认档返回 null 并继续加载（--strict 下应中止）");
        }
        return null;
    }

    // ---- 以下是 IForgeItemStack 热路径成员的物品侧实现（上游 IForgeItem 的 default，字节码逐条抄） ----

    /**
     * 上游 {@code IForgeItem#getEnchantmentLevel(ItemStack, Enchantment)}：字节码
     * {@code EnchantmentHelper.getTagEnchantmentLevel(enchantment, stack)}（static）。
     * 映射：{@code class_1890.method_8225(class_1887, class_1799)int}。
     */
    default int getEnchantmentLevel(class_1799 stack, net.minecraft.class_1887 enchantment) {
        return net.minecraft.class_1890.method_8225(enchantment, stack);
    }

    /** 上游 {@code IForgeItem#getShareTag(ItemStack)}：字节码 {@code stack.getTag()}（{@code class_1799.method_7969}）。 */
    default net.minecraft.class_2487 getShareTag(class_1799 stack) {
        return stack.method_7969();
    }

    /** 上游 {@code IForgeItem#canPerformAction(ItemStack, ToolAction)}：字节码只有 {@code iconst_0/ireturn}，即默认不支持工具动作。 */
    default boolean canPerformAction(class_1799 stack, net.minecraftforge.common.ToolAction toolAction) {
        return false;
    }

    /**
     * 上游 {@code IForgeItem#isEnderMask(ItemStack, Player, EnderMan)}：字节码
     * {@code stack.getItem() == Blocks.CARVED_PUMPKIN.asItem()}（本意：南瓜面具才免疫末影人）。
     * 映射：{@code class_1799.method_7909} = getItem，{@code class_2246.field_10147} = CARVED_PUMPKIN，
     * {@code class_2248.method_8389} = Block.asItem。
     */
    default boolean isEnderMask(class_1799 stack, net.minecraft.class_1657 player, net.minecraft.class_1560 enderman) {
        return stack.method_7909() == net.minecraft.class_2246.field_10147.method_8389();
    }

    /**
     * 上游 {@code IForgeItem#canEquip(ItemStack, EquipmentSlot, Entity)}：字节码
     * {@code armorType == Mob.getEquipmentSlotForItem(stack)}（static）。
     * 映射：{@code class_1309.method_32326(class_1799)class_1304}（declaring class = LivingEntity）。
     */
    default boolean canEquip(class_1799 stack, net.minecraft.class_1304 armorType, net.minecraft.class_1297 entity) {
        return armorType == net.minecraft.class_1309.method_32326(stack);
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    default boolean canApplyAtEnchantingTable(net.minecraft.class_1799 a0, net.minecraft.class_1887 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#canApplyAtEnchantingTable(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/enchantment/Enchantment;)Z");
    }
    default boolean canContinueUsing(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#canContinueUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean canElytraFly(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#canElytraFly(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Z");
    }
    default boolean canGrindstoneRepair(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#canGrindstoneRepair(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean canWalkOnPowderedSnow(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#canWalkOnPowderedSnow(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Z");
    }
    default net.minecraft.class_1297 createEntity(net.minecraft.class_1937 a0, net.minecraft.class_1297 a1, net.minecraft.class_1799 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#createEntity(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/Entity;");
    }
    default int damageItem(net.minecraft.class_1799 a0, int a1, net.minecraft.class_1309 a2, java.util.function.Consumer a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#damageItem(Lnet/minecraft/world/item/ItemStack;ILnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)I");
    }
    default boolean doesSneakBypassUse(net.minecraft.class_1799 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#doesSneakBypassUse(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z");
    }
    default boolean elytraFlightTick(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#elytraFlightTick(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;I)Z");
    }
    default java.util.Map getAllEnchantments(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getAllEnchantments(Lnet/minecraft/world/item/ItemStack;)Ljava/util/Map;");
    }
    default java.lang.String getArmorTexture(net.minecraft.class_1799 a0, net.minecraft.class_1297 a1, net.minecraft.class_1304 a2, java.lang.String a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getArmorTexture(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EquipmentSlot;Ljava/lang/String;)Ljava/lang/String;");
    }
    default com.google.common.collect.Multimap getAttributeModifiers(net.minecraft.class_1304 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getAttributeModifiers(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)Lcom/google/common/collect/Multimap;");
    }
    default net.minecraft.class_1799 getCraftingRemainingItem(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getCraftingRemainingItem(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;");
    }
    default java.lang.String getCreatorModId(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getCreatorModId(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;");
    }
    default int getDamage(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getDamage(Lnet/minecraft/world/item/ItemStack;)I");
    }
    default int getDefaultTooltipHideFlags(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getDefaultTooltipHideFlags(Lnet/minecraft/world/item/ItemStack;)I");
    }
    default int getEnchantmentValue(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getEnchantmentValue(Lnet/minecraft/world/item/ItemStack;)I");
    }
    default int getEntityLifespan(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getEntityLifespan(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;)I");
    }
    default net.minecraft.class_1304 getEquipmentSlot(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getEquipmentSlot(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/EquipmentSlot;");
    }
    default net.minecraft.class_4174 getFoodProperties(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getFoodProperties(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/food/FoodProperties;");
    }
    default net.minecraft.class_2561 getHighlightTip(net.minecraft.class_1799 a0, net.minecraft.class_2561 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getHighlightTip(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/Component;");
    }
    default int getMaxDamage(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getMaxDamage(Lnet/minecraft/world/item/ItemStack;)I");
    }
    default int getMaxStackSize(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getMaxStackSize(Lnet/minecraft/world/item/ItemStack;)I");
    }
    default net.minecraft.class_238 getSweepHitBox(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getSweepHitBox(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;");
    }
    default float getXpRepairRatio(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getXpRepairRatio(Lnet/minecraft/world/item/ItemStack;)F");
    }
    default boolean hasCraftingRemainingItem(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#hasCraftingRemainingItem(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean hasCustomEntity(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#hasCustomEntity(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean isBookEnchantable(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#isBookEnchantable(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean isDamageable(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#isDamageable(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean isDamaged(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#isDamaged(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean isNotReplaceableByPickAction(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#isNotReplaceableByPickAction(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;I)Z");
    }
    default boolean isPiglinCurrency(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#isPiglinCurrency(Lnet/minecraft/world/item/ItemStack;)Z");
    }
    boolean isRepairable(net.minecraft.class_1799 a0);
    default boolean makesPiglinsNeutral(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#makesPiglinsNeutral(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Z");
    }
    default void onArmorTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1657 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onArmorTick(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;)V");
    }
    default boolean onBlockStartBreak(net.minecraft.class_1799 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onBlockStartBreak(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z");
    }
    default void onDestroyed(net.minecraft.class_1542 a0, net.minecraft.class_1282 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onDestroyed(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/damagesource/DamageSource;)V");
    }
    default boolean onDroppedByPlayer(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onDroppedByPlayer(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z");
    }
    default boolean onEntityItemUpdate(net.minecraft.class_1799 a0, net.minecraft.class_1542 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onEntityItemUpdate(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/item/ItemEntity;)Z");
    }
    default boolean onEntitySwing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onEntitySwing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)Z");
    }
    default void onHorseArmorTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1308 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onHorseArmorTick(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Mob;)V");
    }
    default void onInventoryTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1657 a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onInventoryTick(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;II)V");
    }
    default net.minecraft.class_1269 onItemUseFirst(net.minecraft.class_1799 a0, net.minecraft.class_1838 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onItemUseFirst(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;");
    }
    default boolean onLeftClickEntity(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onLeftClickEntity(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Z");
    }
    default void onStopUsing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#onStopUsing(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;I)V");
    }
    default void readShareTag(net.minecraft.class_1799 a0, net.minecraft.class_2487 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#readShareTag(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)V");
    }
    default void setDamage(net.minecraft.class_1799 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#setDamage(Lnet/minecraft/world/item/ItemStack;I)V");
    }
    default boolean shouldCauseBlockBreakReset(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#shouldCauseBlockBreakReset(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z");
    }
    default boolean shouldCauseReequipAnimation(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#shouldCauseReequipAnimation(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Z");
    }
    // endregion generated by tools/shim-gen
}
