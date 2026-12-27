package net.minecraftforge.common.extensions;

import dev.unimute.failure.CapabilityGapCodes;
import java.util.HashSet;
import java.util.Objects;
import net.minecraft.class_1269;
import net.minecraft.class_1297;
import net.minecraft.class_1309;
import net.minecraft.class_1661;
import net.minecraft.class_1738;
import net.minecraft.class_1740;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraft.class_1890;
import net.minecraft.class_1935;
import net.minecraft.class_2487;
import net.minecraft.class_2499;
import net.minecraft.class_2680;
import net.minecraft.class_3956;
import net.minecraft.class_4838;
import net.minecraftforge.common.ForgeHooks;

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
    return a1.field_9083.method_8177(a0.method_7909());
    }
    default boolean canContinueUsing(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
    if (a0 == a1) {
                return true;
            }
            return !a0.method_7960() && !a1.method_7960() && class_1799.method_7984((class_1799)a1, (class_1799)a0);
    }
    default boolean canElytraFly(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
    return false;
    }
    default boolean canGrindstoneRepair(net.minecraft.class_1799 a0) {
    return false;
    }
    default boolean canWalkOnPowderedSnow(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
    return a0.method_31574(class_1802.field_8370);
    }
    default net.minecraft.class_1297 createEntity(net.minecraft.class_1937 a0, net.minecraft.class_1297 a1, net.minecraft.class_1799 a2) {
    return null;
    }
    default int damageItem(net.minecraft.class_1799 a0, int a1, net.minecraft.class_1309 a2, java.util.function.Consumer a3) {
    return a1;
    }
    default boolean doesSneakBypassUse(net.minecraft.class_1799 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3) {
    return false;
    }
    default boolean elytraFlightTick(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
    return false;
    }
    default java.util.Map getAllEnchantments(net.minecraft.class_1799 a0) {
    return class_1890.method_22445((class_2499)a0.method_7921());
    }
    default java.lang.String getArmorTexture(net.minecraft.class_1799 a0, net.minecraft.class_1297 a1, net.minecraft.class_1304 a2, java.lang.String a3) {
    return null;
    }
    default com.google.common.collect.Multimap getAttributeModifiers(net.minecraft.class_1304 a0, net.minecraft.class_1799 a1) {
    return this.self().method_7844(a0);
    }
    default net.minecraft.class_1799 getCraftingRemainingItem(net.minecraft.class_1799 a0) {
    if (!this.hasCraftingRemainingItem(a0)) {
                return class_1799.field_8037;
            }
            return new class_1799((class_1935)this.self().method_7858());
    }
    default java.lang.String getCreatorModId(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getCreatorModId(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;");
    }
    default int getDamage(net.minecraft.class_1799 a0) {
    return !a0.method_7985() ? 0 : a0.method_7969().method_10550("Damage");
    }
    default int getDefaultTooltipHideFlags(net.minecraft.class_1799 a0) {
    return 0;
    }
    default int getEnchantmentValue(net.minecraft.class_1799 a0) {
    return this.self().method_7837();
    }
    default int getEntityLifespan(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1) {
    return 6000;
    }
    default net.minecraft.class_1304 getEquipmentSlot(net.minecraft.class_1799 a0) {
    return null;
    }
    default net.minecraft.class_4174 getFoodProperties(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
    return this.self().method_19264();
    }
    default net.minecraft.class_2561 getHighlightTip(net.minecraft.class_1799 a0, net.minecraft.class_2561 a1) {
    return a1;
    }
    default int getMaxDamage(net.minecraft.class_1799 a0) {
    return this.self().method_7841();
    }
    default int getMaxStackSize(net.minecraft.class_1799 a0) {
    return this.self().method_7882();
    }
    default net.minecraft.class_238 getSweepHitBox(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
    return a2.method_5829().method_1009(1.0, 0.25, 1.0);
    }
    default float getXpRepairRatio(net.minecraft.class_1799 a0) {
    return 2.0f;
    }
    default boolean hasCraftingRemainingItem(net.minecraft.class_1799 a0) {
    return this.self().method_7857();
    }
    default boolean hasCustomEntity(net.minecraft.class_1799 a0) {
    return false;
    }
    default boolean isBookEnchantable(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
    return true;
    }
    default boolean isDamageable(net.minecraft.class_1799 a0) {
    return this.self().method_7846();
    }
    default boolean isDamaged(net.minecraft.class_1799 a0) {
    return a0.method_7919() > 0;
    }
    default boolean isNotReplaceableByPickAction(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, int a2) {
    return a0.method_7942();
    }
    default boolean isPiglinCurrency(net.minecraft.class_1799 a0) {
    return a0.method_7909() == class_4838.field_23826;
    }
    /**
     * 上游 {@code IForgeItem#isRepairable(ItemStack)}：实现在补丁后的 {@code Item} 上（{@code javap -c} 原文是
     * {@code this.canRepair && this.isDamageable(stack)}，其中 {@code canRepair} 是 Forge 加到 Item 上的字段、
     * 默认 true、{@code Item.Properties#setNoRepair()} 会置 false）。
     *
     * <p>本宿主没有那个字段（{@code Item} 的补丁面只有 {@code getEntityLifespan} 一条），也拿不到
     * 「这个物品是否被 setNoRepair 过」——返回 {@code isDamageable(stack)} 会把 setNoRepair 的物品说成可修复，
     * 返回 {@code false} 会把所有可修物品说成不可修。按既定口径：带码拒绝，不返回猜值。
     */
    default boolean isRepairable(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(
                dev.unimute.failure.HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeItem#isRepairable —— "
                        + "上游读补丁加在 Item 上的字段 canRepair（setNoRepair 写入），本宿主没有该字段");
    }
    default boolean makesPiglinsNeutral(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
    return a0.method_7909() instanceof class_1738 && ((class_1738)a0.method_7909()).method_7686() == class_1740.field_7895;
    }
    default void onArmorTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1657 a2) {
    }
    default boolean onBlockStartBreak(net.minecraft.class_1799 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2) {
    return false;
    }
    default void onDestroyed(net.minecraft.class_1542 a0, net.minecraft.class_1282 a1) {
    this.self().method_33261(a0);
    }
    default boolean onDroppedByPlayer(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1) {
    return true;
    }
    default boolean onEntityItemUpdate(net.minecraft.class_1799 a0, net.minecraft.class_1542 a1) {
    return false;
    }
    default boolean onEntitySwing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
    return false;
    }
    default void onHorseArmorTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1308 a2) {
    }
    default void onInventoryTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1657 a2, int a3, int a4) {
    class_1661 inv = a2.method_31548();
            int vanillaIndex = a3;
            if (a3 >= inv.field_7547.size()) {
                if ((vanillaIndex -= inv.field_7547.size()) >= inv.field_7548.size()) {
                    vanillaIndex -= inv.field_7548.size();
                } else {
                    this.onArmorTick(a0, a1, a2);
                }
            }
            a0.method_7917(a1, (class_1297)a2, vanillaIndex, a4 == vanillaIndex);
    }
    default net.minecraft.class_1269 onItemUseFirst(net.minecraft.class_1799 a0, net.minecraft.class_1838 a1) {
    return class_1269.field_5811;
    }
    default boolean onLeftClickEntity(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
    return false;
    }
    default void onStopUsing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
    }
    default void readShareTag(net.minecraft.class_1799 a0, net.minecraft.class_2487 a1) {
    a0.method_7980(a1);
    }
    default void setDamage(net.minecraft.class_1799 a0, int a1) {
    a0.method_7948().method_10569("Damage", Math.max(0, a1));
    }
    default boolean shouldCauseBlockBreakReset(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
    if (!a1.method_31574(a0.method_7909())) {
                return true;
            }
            if (!a1.method_7963() || !a0.method_7963()) {
                return !class_1799.method_31577((class_1799)a1, (class_1799)a0);
            }
            class_2487 newTag = a1.method_7969();
            class_2487 oldTag = a0.method_7969();
            if (newTag == null || oldTag == null) {
                return newTag != null || oldTag != null;
            }
            HashSet<String> newKeys = new HashSet<>(newTag.method_10541());
            HashSet<String> oldKeys = new HashSet<>(oldTag.method_10541());
            newKeys.remove("Damage");
            oldKeys.remove("Damage");
            if (!newKeys.equals(oldKeys)) {
                return true;
            }
            return !newKeys.stream().allMatch(key -> Objects.equals(newTag.method_10580(key), oldTag.method_10580(key)));
    }
    default boolean shouldCauseReequipAnimation(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, boolean a2) {
    return !a0.equals(a1);
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/common/extensions/IForgeItem
    default net.minecraftforge.common.capabilities.ICapabilityProvider getCapabilityProvider(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#getCapabilityProvider(Lnet/minecraft/class_1799;)Lnet/minecraftforge/common/capabilities/ICapabilityProvider;");
    }
    // endregion forge1211gen
    // region forge1211gen2 net/minecraftforge/common/extensions/IForgeItem
    default int damageItem(net.minecraft.class_1799 a0, int a1, net.minecraft.class_3218 a2, net.minecraft.class_3222 a3, java.util.function.Consumer a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeItem#damageItem(Lnet/minecraft/class_1799;ILnet/minecraft/class_3218;Lnet/minecraft/class_3222;Ljava/util/function/Consumer;)I");
    }
    // endregion forge1211gen2
}
