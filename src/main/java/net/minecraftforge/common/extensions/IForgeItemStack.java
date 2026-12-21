package net.minecraftforge.common.extensions;

import java.util.Map;
import net.minecraft.class_1269;
import net.minecraft.class_1282;
import net.minecraft.class_1297;
import net.minecraft.class_1304;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1542;
import net.minecraft.class_1560;
import net.minecraft.class_1657;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1838;
import net.minecraft.class_1887;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_238;
import net.minecraft.class_2487;
import net.minecraft.class_2561;
import net.minecraft.class_3956;
import net.minecraft.class_4174;
import net.minecraft.class_4538;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;

/**
 * Forge 给 {@code ItemStack} 加的扩展接口（对标 Forge 47.4.28
 * {@code net.minecraftforge.common.extensions.IForgeItemStack}）。
 *
 * <p>模组的 {@code stack.getBurnTime(type)} 就是打在这个接口的 {@code default} 上——请求类是
 * {@code ItemStack}，方法来自这里。所以「原版类没有那个方法」不等于「模组会链接失败」：
 * 只要接口在、且 L5 在加载期把接口补进 {@code ItemStack} 的 {@code interfaces} 表，调用就能解析。
 *
 * <p><b>已实现（{@code javap -p -c} 原文）</b>：{@link #getBurnTime(class_3956)} =
 * {@code self().getItem().getBurnTime(self(), recipeType)}——**转调物品自己的实现**，不在这里算燃料。
 * 物品那一侧的默认值见 {@link IForgeItem#getBurnTime}（−1 = 没有自定义值）。
 *
 * <p><b>未声明</b>：上游还有 {@code onItemUseFirst}、{@code getCapability}（经由
 * {@code CapabilityProvider} 超类）等成员。{@code getCapability} 属于 capabilities 整链，
 * 按计划单独一批做：**在没有真实状态容器之前返回 {@code LazyOptional.empty()} 会让模组以为
 * 「这个物品没有该能力」然后静默少功能**，所以那一批要么给出真容器，要么带码抛。
 */
public interface IForgeItemStack extends ICapabilitySerializable<class_2487> {

    /** 上游 {@code default ItemStack self()}。 */
    @SuppressWarnings("unchecked")
    default class_1799 self() {
        return (class_1799) (Object) this;
    }

    /**
     * 这个物品栈的燃烧时间，转调物品自己的 {@link IForgeItem#getBurnTime}。
     *
     * <p>{@code getItem()} 返回的是 {@code class_1792}，在 Forge 世界里它实现了 {@link IForgeItem}。
     * 我们这边不往原版类里塞成员，所以这里先按接口收窄再调——**收窄失败会抛
     * {@code ClassCastException}（响亮），而不是被默认值悄悄吞掉**。
     */
    default int getBurnTime(class_3956<?> recipeType) {
        class_1799 stack = self();
        class_1792 item = stack.method_7909();
        return ((IForgeItem) (Object) item).getBurnTime(stack, recipeType);
    }

    /**
     * 手上这个物品栈能不能破掉 {@code shield} 那一面盾。
     *
     * <p>上游 47.4.28 字节码：{@code self().getItem().canDisableShield(self(), shield, entity, attacker)}
     * ——**转调物品自己的实现**，与 {@link #getBurnTime} 同一个形状（先按接口收窄再调，
     * 收窄失败抛 {@code ClassCastException}，不会被默认值吞掉）。
     */
    default boolean canDisableShield(class_1799 shield, class_1309 entity, class_1309 attacker) {
        class_1799 stack = self();
        class_1792 item = stack.method_7909();
        return ((IForgeItem) (Object) item).canDisableShield(stack, shield, entity, attacker);
    }

    /**
     * 把整个物品栈写成 NBT（上游 {@code javap -p -c} 原文：{@code new CompoundTag()} →
     * {@code self().save(tag)} → {@code return tag}，{@code method_7953} 就是 {@code ItemStack#save(CompoundTag)}（SRG 名 {@code m_41739_}，intermediary 是 {@code method_7953}））。
     *
     * <p><b>这是 {@code default}，不是抽象声明</b>：上游写成默认方法，所有实现类（运行期是原版
     * {@code ItemStack}）都不必自己实现它；写成抽象会让每个实现类编译不过。
     *
     * <p>返回类型是 {@code CompoundTag}：父接口 {@code INBTSerializable<T>} 的 {@code T serializeNBT()}
     * 擦除后是 {@code Tag}，javac 会为本方法生成一条 {@code ()Lclass_2520;} 的桥接方法，
     * 所以模组按哪一种描述符调用都能解析。
     */
    default class_2487 serializeNBT() {
        class_2487 tag = new class_2487();
        self().method_7953(tag);
        return tag;
    }

    /**
     * 上游 {@code IForgeItemStack#areShareTagsEqual(ItemStack)} 的共享标签比较。
     * 加载器垫片未实现标签承载与比较语义；返回 {@code false} 会让模组误判两个物品栈标签一致并静默合堆。
     */
    default boolean areShareTagsEqual(class_1799 other) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#areShareTagsEqual：共享标签比较依赖未落地的标签承载与比较语义，返回 false 会让模组误判两栈标签一致并静默合堆");
    }

    /**
     * 上游 {@code IForgeItemStack#canApplyAtEnchantingTable(Enchantment)} 的附魔台适用性判定。
     * 加载器垫片未实现物品侧附魔判定与附魔注册表对接；返回 {@code false} 会让模组静默禁用本可附魔的物品。
     */
    default boolean canApplyAtEnchantingTable(class_1887 enchantment) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canApplyAtEnchantingTable：附魔台适用性依赖物品侧实现与附魔注册表，返回 false 会让模组静默禁用本可附魔的物品");
    }

    /**
     * 上游 {@code IForgeItemStack#canElytraFly(LivingEntity)} 的鞘翅飞行判定。
     * 加载器垫片未实现物品侧飞行判定；返回 {@code false} 会让模组静默剥夺本可飞行的能力。
     */
    default boolean canElytraFly(class_1309 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canElytraFly：鞘翅飞行判定依赖物品侧实现，返回 false 会让模组静默剥夺本可飞行的能力");
    }

    /**
     * 上游 {@code IForgeItemStack#canEquip(EquipmentSlot, Entity)} 的装备判定。
     * 加载器垫片未实现物品侧装备判定与装备槽语义；返回 {@code false} 会让模组静默拒绝本可装备的物品。
     */
    default boolean canEquip(class_1304 slot, class_1297 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canEquip：装备判定依赖物品侧实现与装备槽语义，返回 false 会让模组静默拒绝本可装备的物品");
    }

    /**
     * 上游 {@code IForgeItemStack#canGrindstoneRepair()} 的砂轮修复判定。
     * 加载器垫片未实现物品侧修复判定；返回 {@code false} 会让模组静默禁止本可修复的物品。
     */
    default boolean canGrindstoneRepair() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canGrindstoneRepair：砂轮修复判定依赖物品侧实现，返回 false 会让模组静默禁止本可修复的物品");
    }

    /**
     * 上游 {@code IForgeItemStack#canPerformAction(ToolAction)} 的工具动作判定。
     * 加载器垫片未实现物品侧工具动作判定；返回 {@code false} 会让模组静默禁用本可执行的工具行为。
     */
    default boolean canPerformAction(ToolAction action) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canPerformAction：工具动作判定依赖 ToolAction 与物品侧实现，返回 false 会让模组静默禁用本可执行的工具行为");
    }

    /**
     * 上游 {@code IForgeItemStack#canWalkOnPowderedSnow(LivingEntity)} 的粉雪行走判定。
     * 加载器垫片未实现物品侧行走判定；返回 {@code false} 会让模组静默剥夺本可在粉雪上行走的能力。
     */
    default boolean canWalkOnPowderedSnow(class_1309 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#canWalkOnPowderedSnow：粉雪行走判定依赖物品侧实现，返回 false 会让模组静默剥夺本可在粉雪上行走的能力");
    }

    /**
     * 上游 {@code IForgeItemStack#doesSneakBypassUse(LevelAccessor, BlockPos, Player)} 的潜行绕过使用判定。
     * 加载器垫片未实现方块与物品交互语义；返回 {@code false} 会让模组静默改变潜行交互行为。
     */
    default boolean doesSneakBypassUse(class_4538 world, class_2338 pos, class_1657 player) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#doesSneakBypassUse：潜行绕过使用判定依赖方块与物品交互语义，返回 false 会让模组静默改变潜行交互行为");
    }

    /**
     * 上游 {@code IForgeItemStack#elytraFlightTick(LivingEntity, int)} 的鞘翅飞行 tick 判定。
     * 加载器垫片未实现物品侧飞行判定与飞行计时状态；返回 {@code false} 会让模组静默中断飞行。
     */
    default boolean elytraFlightTick(class_1309 entity, int flightTicks) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#elytraFlightTick：鞘翅飞行 tick 依赖物品侧实现与飞行计时状态，返回 false 会让模组静默中断飞行");
    }

    /**
     * 上游 {@code IForgeItemStack#equals(ItemStack, boolean)} 的带 NBT 选项相等比较。
     * 加载器垫片未实现完整的 NBT 比较语义；返回 {@code false} 会让模组静默判定两个物品栈不相等。
     */
    default boolean equals(class_1799 other, boolean compareNBT) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#equals：带 NBT 选项的相等比较依赖完整 NBT 语义，返回 false 会让模组静默判定两栈不等");
    }

    /**
     * 上游 {@code IForgeItemStack#getAllEnchantments()} 的全附魔表查询。
     * 加载器垫片未实现附魔存储与注册表对接；返回空 Map 会让模组静默丢失物品栈上的全部附魔信息。
     */
    @SuppressWarnings("rawtypes")
    default Map getAllEnchantments() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getAllEnchantments：全附魔表依赖附魔存储与注册表，返回空 Map 会让模组静默丢失全部附魔信息");
    }

    /**
     * 上游 {@code IForgeItemStack#getCraftingRemainingItem()} 的合成剩余物查询。
     * 加载器垫片未实现物品侧剩余物判定；返回 {@code null} 会让模组静默丢失合成返还物。
     */
    default class_1799 getCraftingRemainingItem() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getCraftingRemainingItem：合成剩余物依赖物品侧实现，返回 null 会让模组静默丢失合成返还物");
    }

    /**
     * 上游 {@code IForgeItemStack#getEnchantmentLevel(Enchantment)} 的附魔等级查询。
     * 加载器垫片未实现附魔存储；返回 {@code 0} 会让模组静默判定该附魔不存在。
     */
    default int getEnchantmentLevel(class_1887 enchantment) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getEnchantmentLevel：附魔等级依赖附魔存储，返回 0 会让模组静默判定该附魔不存在");
    }

    /**
     * 上游 {@code IForgeItemStack#getEnchantmentValue()} 的附魔能力值查询。
     * 加载器垫片未实现物品侧附魔能力判定；返回 {@code 0} 会让模组静默判定物品不可附魔。
     */
    default int getEnchantmentValue() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getEnchantmentValue：附魔能力值依赖物品侧实现，返回 0 会让模组静默判定物品不可附魔");
    }

    /**
     * 上游 {@code IForgeItemStack#getEntityLifespan(Level)} 的物品实体存在时间查询。
     * 加载器垫片未实现物品侧寿命判定与实体语义；返回 {@code 0} 会让模组静默让物品实体立即消失。
     */
    default int getEntityLifespan(class_1937 level) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getEntityLifespan：实体存在时间依赖物品侧实现与实体语义，返回 0 会让模组静默让物品实体立即消失");
    }

    /**
     * 上游 {@code IForgeItemStack#getEquipmentSlot()} 的装备槽查询。
     * 加载器垫片未实现物品侧装备槽判定；返回 {@code null} 会让模组静默丢失装备槽信息。
     */
    default class_1304 getEquipmentSlot() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getEquipmentSlot：装备槽依赖物品侧实现，返回 null 会让模组静默丢失装备槽信息");
    }

    /**
     * 上游 {@code IForgeItemStack#getFoodProperties(LivingEntity)} 的食物属性查询。
     * 加载器垫片未实现物品侧食物属性与营养系统对接；返回 {@code null} 会让模组静默判定物品不可食用。
     */
    default class_4174 getFoodProperties(class_1309 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getFoodProperties：食物属性依赖物品侧实现与营养系统，返回 null 会让模组静默判定物品不可食用");
    }

    /**
     * 上游 {@code IForgeItemStack#getHighlightTip(Component)} 的高亮提示查询。
     * 加载器垫片未实现物品侧文本组件判定；直接返回原文本会让模组静默丢失自定义提示。
     */
    default class_2561 getHighlightTip(class_2561 displayName) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getHighlightTip：高亮提示依赖物品侧实现与文本组件，返回原文本会让模组静默丢失自定义提示");
    }

    /**
     * 上游 {@code IForgeItemStack#getShareTag()} 的共享标签查询。
     * 加载器垫片未实现 NBT 承载；返回 {@code null} 会让模组静默认为物品没有共享数据。
     */
    default class_2487 getShareTag() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getShareTag：共享标签依赖 NBT 承载，返回 null 会让模组静默认为物品无共享数据");
    }

    /**
     * 上游 {@code IForgeItemStack#getSweepHitBox(Player, Entity)} 的横扫碰撞箱查询。
     * 加载器垫片未实现物品侧横扫判定与实体语义；返回 {@code null} 会让模组静默丢失横扫范围。
     */
    default class_238 getSweepHitBox(class_1657 player, class_1297 target) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getSweepHitBox：横扫碰撞箱依赖物品侧实现与实体语义，返回 null 会让模组静默丢失横扫范围");
    }

    /**
     * 上游 {@code IForgeItemStack#getXpRepairRatio()} 的经验修复比率查询。
     * 加载器垫片未实现物品侧修复判定；返回 {@code 0} 会让模组静默判定修复不消耗经验。
     */
    default float getXpRepairRatio() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#getXpRepairRatio：经验修复比率依赖物品侧实现，返回 0 会让模组静默判定修复不消耗经验");
    }

    /**
     * 上游 {@code IForgeItemStack#hasCraftingRemainingItem()} 的合成剩余物存在性判定。
     * 加载器垫片未实现物品侧剩余物判定；返回 {@code false} 会让模组静默判定没有返还物。
     */
    default boolean hasCraftingRemainingItem() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#hasCraftingRemainingItem：剩余物存在性依赖物品侧实现，返回 false 会让模组静默判定无返还物");
    }

    /**
     * 上游 {@code IForgeItemStack#isBookEnchantable(ItemStack, ItemStack)} 的附魔书可附魔判定。
     * 加载器垫片未实现附魔语义；返回 {@code false} 会让模组静默拒绝本可进行的附魔。
     */
    default boolean isBookEnchantable(class_1799 other) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#isBookEnchantable：附魔书可附魔判定依赖附魔语义，返回 false 会让模组静默拒绝本可进行的附魔");
    }

    /**
     * 上游 {@code IForgeItemStack#isEnderMask(Player, EnderMan)} 的末影人面具判定。
     * 加载器垫片未实现物品侧面具判定；返回 {@code false} 会让模组静默激怒末影人。
     */
    default boolean isEnderMask(class_1657 player, class_1560 enderman) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#isEnderMask：末影人面具判定依赖物品侧实现，返回 false 会让模组静默激怒末影人");
    }

    /**
     * 上游 {@code IForgeItemStack#isNotReplaceableByPickAction(Player, int)} 的选取替换判定。
     * 加载器垫片未实现物品侧选取判定；返回 {@code false} 会让模组静默改变选取行为。
     */
    default boolean isNotReplaceableByPickAction(class_1657 player, int slot) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#isNotReplaceableByPickAction：选取替换判定依赖物品侧实现，返回 false 会让模组静默改变选取行为");
    }

    /**
     * 上游 {@code IForgeItemStack#isPiglinCurrency()} 的猪灵货币判定。
     * 加载器垫片未实现物品侧货币判定；返回 {@code false} 会让模组静默拒绝本可交易的货币。
     */
    default boolean isPiglinCurrency() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#isPiglinCurrency：猪灵货币判定依赖物品侧实现，返回 false 会让模组静默拒绝本可交易的货币");
    }

    /**
     * 上游 {@code IForgeItemStack#isRepairable()} 的可修复判定。
     * 加载器垫片未实现物品侧修复判定；返回 {@code false} 会让模组静默禁止本可修复的物品。
     */
    default boolean isRepairable() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#isRepairable：可修复判定依赖物品侧实现，返回 false 会让模组静默禁止本可修复的物品");
    }

    /**
     * 上游 {@code IForgeItemStack#makesPiglinsNeutral(LivingEntity)} 的猪灵中立判定。
     * 加载器垫片未实现物品侧中立判定；返回 {@code false} 会让模组静默激怒猪灵。
     */
    default boolean makesPiglinsNeutral(class_1309 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#makesPiglinsNeutral：猪灵中立判定依赖物品侧实现，返回 false 会让模组静默激怒猪灵");
    }

    /**
     * 上游 {@code IForgeItemStack#onArmorTick(Level, Player)} 的盔甲持续 tick 回调。
     * 加载器垫片未实现宿主生命周期与物品侧 tick 语义；直接返回会让模组静默丢失持续效果。
     */
    default void onArmorTick(class_1937 level, class_1657 player) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onArmorTick：盔甲 tick 依赖宿主生命周期与物品侧实现，直接返回会让模组静默丢失持续效果");
    }

    /**
     * 上游 {@code IForgeItemStack#onBlockStartBreak(BlockPos, Player)} 的方块开始破坏回调。
     * 加载器垫片未实现方块交互语义；返回 {@code false} 会让模组静默改变破坏流程。
     */
    default boolean onBlockStartBreak(class_2338 pos, class_1657 player) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onBlockStartBreak：方块破坏回调依赖方块交互语义，返回 false 会让模组静默改变破坏流程");
    }

    /**
     * 上游 {@code IForgeItemStack#onDestroyed(ItemEntity, DamageSource)} 的物品实体销毁回调。
     * 加载器垫片未实现实体语义；直接返回会让模组静默丢失销毁时行为。
     */
    default void onDestroyed(class_1542 entityItem, class_1282 damageSource) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onDestroyed：物品实体销毁回调依赖实体语义，直接返回会让模组静默丢失销毁时行为");
    }

    /**
     * 上游 {@code IForgeItemStack#onDroppedByPlayer(Player)} 的玩家丢弃回调。
     * 加载器垫片未实现玩家交互语义；返回 {@code false} 会让模组静默改变丢弃流程。
     */
    default boolean onDroppedByPlayer(class_1657 player) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onDroppedByPlayer：玩家丢弃回调依赖玩家交互语义，返回 false 会让模组静默改变丢弃流程");
    }

    /**
     * 上游 {@code IForgeItemStack#onEntityItemUpdate(ItemEntity)} 的物品实体更新回调。
     * 加载器垫片未实现实体语义；返回 {@code false} 会让模组静默丢失每帧更新行为。
     */
    default boolean onEntityItemUpdate(class_1542 entityItem) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onEntityItemUpdate：物品实体更新回调依赖实体语义，返回 false 会让模组静默丢失每帧更新行为");
    }

    /**
     * 上游 {@code IForgeItemStack#onEntitySwing(LivingEntity)} 的实体挥动回调。
     * 加载器垫片未实现实体语义；返回 {@code false} 会让模组静默改变挥动流程。
     */
    default boolean onEntitySwing(class_1309 entity) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onEntitySwing：实体挥动回调依赖实体语义，返回 false 会让模组静默改变挥动流程");
    }

    /**
     * 上游 {@code IForgeItemStack#onHorseArmorTick(Level, Mob)} 的马甲持续 tick 回调。
     * 加载器垫片未实现宿主生命周期与实体语义；直接返回会让模组静默丢失持续效果。
     */
    default void onHorseArmorTick(class_1937 level, class_1308 horse) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onHorseArmorTick：马甲 tick 依赖宿主生命周期与实体语义，直接返回会让模组静默丢失持续效果");
    }

    /**
     * 上游 {@code IForgeItemStack#onInventoryTick(Level, Player, int, int)} 的背包持续 tick 回调。
     * 加载器垫片未实现宿主生命周期与槽位状态；直接返回会让模组静默丢失背包内行为。
     */
    default void onInventoryTick(class_1937 level, class_1657 player, int slot, int selectedSlot) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onInventoryTick：背包 tick 依赖宿主生命周期与槽位状态，直接返回会让模组静默丢失背包内行为");
    }

    /**
     * 上游 {@code IForgeItemStack#onItemUseFirst(UseOnContext)} 的优先使用回调。
     * 加载器垫片未实现方块交互语义；返回 {@code null} 会让模组静默丢失优先处理结果。
     */
    default class_1269 onItemUseFirst(class_1838 context) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onItemUseFirst：优先使用回调依赖方块交互语义，返回 null 会让模组静默丢失优先处理结果");
    }

    /**
     * 上游 {@code IForgeItemStack#onStopUsing(LivingEntity, int)} 的停止使用回调。
     * 加载器垫片未实现物品侧实现与使用计时状态；直接返回会让模组静默丢失收尾行为。
     */
    default void onStopUsing(class_1309 entity, int duration) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#onStopUsing：停止使用回调依赖物品侧实现与计时状态，直接返回会让模组静默丢失收尾行为");
    }

    /**
     * 上游 {@code IForgeItemStack#readShareTag(CompoundTag)} 的共享标签读取。
     * 加载器垫片未实现 NBT 承载；直接返回会让模组静默丢失共享数据。
     */
    default void readShareTag(class_2487 tag) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#readShareTag：共享标签读取依赖 NBT 承载，直接返回会让模组静默丢失共享数据");
    }

    /**
     * 上游 {@code IForgeItemStack#shouldCauseBlockBreakReset(ItemStack)} 的破坏重置判定。
     * 加载器垫片未实现物品侧判定；返回 {@code false} 会让模组静默改变破坏重置行为。
     */
    default boolean shouldCauseBlockBreakReset(class_1799 oldStack) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " + "unimute 垫片未实现 IForgeItemStack#shouldCauseBlockBreakReset：破坏重置判定依赖物品侧实现，返回 false 会让模组静默改变破坏重置行为");
    }
}
