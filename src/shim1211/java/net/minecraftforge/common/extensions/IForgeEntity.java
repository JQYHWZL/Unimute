package net.minecraftforge.common.extensions;

import dev.unimute.failure.HostCodes;
import java.util.function.BiPredicate;
import net.minecraft.class_1297;
import net.minecraft.class_1799;
import net.minecraft.class_1826;
import net.minecraft.class_1935;
import net.minecraft.class_2487;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.fluids.FluidType;

/**
 * Forge 给 {@code Entity} 加的扩展接口（对标 Forge 1.20.1-47.4.28
 * {@code net.minecraftforge.common.extensions.IForgeEntity}）。
 *
 * <p><b>为什么它是接口而不是原版类上的补丁成员</b>：模组字节里对 {@code Mob#getStepHeight()}、
 * {@code Entity#shouldRiderSit()}、{@code Mob#canSwimInFluidType(FluidType)} 的调用，owner 写的是接收者的
 * <b>静态类型</b>（{@code Mob}/{@code Entity}），解析会沿父类链找到真正声明处。Forge 的做法就是让
 * {@code Entity} 实现本接口——接口注入表里已有 {@code class_1297 → IForgeEntity} 这一行，所以这里的
 * {@code default} 一旦存在，那些调用就能解析，不需要往原版类里补任何成员。
 *
 * <p><b>语义来源：47.4.28 universal jar 的字节码原文</b>（不是仓库分支源码；两者在 {@code getStepHeight}
 * 一处已经确认过一致）。逐条：
 * <ul>
 *   <li>{@link #shouldRiderSit()}：{@code iconst_1 / ireturn}，恒 {@code true}；</li>
 *   <li>{@link #canSwimInFluidType(FluidType)}：{@code type.canSwim(self())}；</li>
 *   <li>{@link #getStepHeight()}：{@code float vanillaStep = self().maxUpStep();} 之后若 {@code self()} 是
 *       {@code LivingEntity} 且拿得到 {@code ForgeMod.STEP_HEIGHT_ADDITION} 属性实例，返回
 *       {@code Math.max(0, vanillaStep + value)}，否则返回 {@code vanillaStep}；</li>
 *   <li>{@link #isInFluidType(FluidType)}：{@code getFluidTypeHeight(type) > 0.0D}；</li>
 *   <li>{@link #isInFluidType(BiPredicate)}：转调两参版，{@code forAllTypes = false}；</li>
 *   <li>两参版 {@code isInFluidType}：对实体记的「流体类型 → 高度」表做 {@code allMatch}/{@code anyMatch}。</li>
 * </ul>
 *
 * <p><b>两处如实说明的边界（不是编造，是把上游的空状态算出来）</b>：
 * <ol>
 *   <li>{@code getStepHeight()}：我们没有注册 Forge 的属性族（{@code ForgeMod.STEP_HEIGHT_ADDITION} 不存在），
 *       而上游在「属性实例取不到」时自己就返回 {@code vanillaStep}——所以这里直接返回
 *       {@code self().maxUpStep()}，与上游在该状态下的取值逐位相同。**属性加成这一档是能力缺口**，
 *       走廊高度不会因为模组调高属性而变化；这一点记在这里，不装成实现过。</li>
 *   <li>{@code getFluidTypeHeight()}：上游是抽象方法，由补丁面的 {@code Entity} 用
 *       {@code forgeFluidTypeHeight} 表实现；我们还没承载流体高度追踪，所以这张表恒空——空表上
 *       {@code > 0} 的答案就是 {@code false}，{@code allMatch} 是 {@code true}、{@code anyMatch} 是
 *       {@code false}。三种结果都是**上游公式在空表上的取值**，不是随手给的默认值。</li>
 * </ol>
 *
 * <p><b>没声明的成员</b>（{@code getEyeInFluidType}、{@code getMaxHeightFluidType}、{@code isPushedByFluid}、
 * {@code getFluidMotionScale} 等）需要流体高度表或流体物理循环，这一批不写：缺成员得到的是
 * {@code NoSuchMethodError}（指向我们没做），比返回假值诚实。
 */
public interface IForgeEntity extends ICapabilitySerializable<class_2487> {

    /** 上游 {@code default Entity self()}：把 {@code this} 收回具体类型。 */
    @SuppressWarnings("unchecked")
    default class_1297 self() {
        return (class_1297) (Object) this;
    }

    /** 乘客是不是坐着的（上游恒 {@code true}，由 {@code LivingEntity} 等子类覆写）。 */
    default boolean shouldRiderSit() {
        return true;
    }

    /**
     * 实体能直接迈上去的高度（格）。
     *
     * <p>上游 = {@code max(0, 原版 maxUpStep + STEP_HEIGHT_ADDITION 属性值)}；我们没有属性族，
     * 上游在取不到属性实例时的回落值就是原版那一份，见类注释第 1 条边界的说明。
     */
    default float getStepHeight() {
        return self().method_49476();
    }

    /** 这种流体里能不能游泳：转调流体自己的判定（上游同一调用）。 */
    default boolean canSwimInFluidType(FluidType type) {
        return type.canSwim(self());
    }

    /**
     * 实体浸在某类流体里的高度；{@code 0} 表示不在里面。
     *
     * <p>上游由补丁面的 {@code Entity} 实现（读 {@code forgeFluidTypeHeight}）；我们的流体高度追踪还没落地。
     * 2026-12-17 按主导者裁定把原来的 {@code return 0.0D} 改成**带码抛**：表恒空时 {@code 0} 在数学上「成立」，
     * 但对模组来说它和「我们没追踪」不可区分——那正是静默错。补上 P1 成员通道后本方法改回 {@code abstract}。
     */
    default double getFluidTypeHeight(FluidType type) {
        throw new UnsupportedOperationException(
                HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeEntity#getFluidTypeHeight —— 上游声明为抽象、"
                        + "实现位于补丁后的 Entity（读 forgeFluidTypeHeight 表），本宿主没有那张表；"
                        + "返回 0.0 会让模组把「我们没追踪」读成「这实体确实不在流体里」");
    }

    /** 是否浸在这类流体里（上游：高度 {@code > 0}）。 */
    default boolean isInFluidType(FluidType type) {
        return getFluidTypeHeight(type) > 0.0D;
    }

    /** 是否有任一（两参版语义下的任一）流体满足条件。 */
    default boolean isInFluidType(BiPredicate<FluidType, Double> predicate) {
        return isInFluidType(predicate, false);
    }

    /**
     * 实体所在流体是否满足条件。
     *
     * <p>上游对「流体类型 → 高度」表做 {@code allMatch}（{@code forAllTypes}）或 {@code anyMatch}。
     * 空表上这两个的取值分别是 {@code true} 与 {@code false}，所以这里直接返回 {@code forAllTypes}。
     */
    default boolean isInFluidType(BiPredicate<FluidType, Double> predicate, boolean forAllTypes) {
        throw new UnsupportedOperationException(
                HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeEntity#isInFluidType(BiPredicate, boolean) —— 同上，"
                        + "上游对补丁面的流体高度表做 allMatch/anyMatch；空表上的 true/false 不是「等同于上游」，"
                        + "而是「我们没追踪」，必须响亮");
    }
    /**
     * 上游 {@code public default CompoundTag serializeNBT()}（Forge 1.20.1-47.4.28 universal jar
     * {@code javap -c net.minecraftforge.common.extensions.IForgeEntity} 偏移 0–47 逐指令对应）：
     * {@code new class_2487} → {@code self().method_5653()}（getEncodeId）→ 非 null 则
     * {@code tag.method_10582("id", id)}（putString）→ {@code self().method_5647(tag)}（saveWithoutId）返回。
     *
     * <p>上游 jar 中另有一条 {@code Tag serializeNBT()} 桥接方法（javap 偏移 0–7）：那是指向本方法的编译器协变桥。
     * 本接口 {@code ICapabilitySerializable<class_2487>} 的父接口 {@code INBTSerializable<T>} 声明 {@code T serializeNBT()}，
     * 在 Java 源码里写返回 {@code class_2487} 的 default 方法时编译器会自动生成擦除桥接 {@code ()Lnet/minecraft/class_2520;}，
     * 因此模组按具体签名 {@code ()Lnet/minecraft/class_2487;} 或父接口擦除签名调用都能解析，不再抛 NoSuchMethodError。
     */
    default class_2487 serializeNBT() {
        class_2487 tag = new class_2487();
        String id = this.self().method_5653();
        if (id != null) {
            tag.method_10582("id", id);
        }
        return this.self().method_5647(tag);
    }

    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    default boolean canBeRiddenUnderFluidType(net.minecraftforge.fluids.FluidType a0, net.minecraft.class_1297 a1) {
    return a0.canRideVehicleUnder(this.self(), a1);
    }
    default boolean canFluidExtinguish(net.minecraftforge.fluids.FluidType a0) {
    return a0.canExtinguish(this.self());
    }
    default boolean canHydrateInFluidType(net.minecraftforge.fluids.FluidType a0) {
    return a0.canHydrate(this.self());
    }
    default boolean canRiderInteract() {
    return false;
    }
    default boolean canStartSwimming() {
    return !this.getEyeInFluidType().isAir() && this.canSwimInFluidType(this.getEyeInFluidType());
    }
    /**
     * 上游 {@code Entity#canTrample}（client jar 反汇编偏移 0–72 逐指令照抄）：
     * {@code random.nextFloat() < fallDistance - 0.5f} 且是活体、且（是玩家或 mobGriefing 允许）时，
     * 看 {@code bbWidth * bbWidth * bbHeight > 0.512f}。
     */
    default boolean canTrample(net.minecraft.class_2680 state, net.minecraft.class_2338 pos, float fallDistance) {
        net.minecraft.class_1297 self = self();
        net.minecraft.class_1937 level = self.method_37908();
        if (level.field_9229.method_43057() >= fallDistance - 0.5f) {
            return false;
        }
        if (!(self instanceof net.minecraft.class_1309)) {
            return false;
        }
        if (!(self instanceof net.minecraft.class_1657)
                && !net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, self)) {
            return false;
        }
        return self.method_17681() * self.method_17681() * self.method_17682() > 0.512f;
    }

    /** 上游 {@code Entity#canUpdate}：读补丁加到 Entity 上的字段（构造期初值 true）。 */
    default boolean canUpdate() {
        return dev.unimute.host.patch.ForgeInterfaceState.getBoolean(this, "entity.canUpdate", true);
    }

    /** 上游 {@code Entity#canUpdate(boolean)}：写同一个字段。 */
    default void canUpdate(boolean value) {
        dev.unimute.host.patch.ForgeInterfaceState.set(this, "entity.canUpdate", value);
    }

    /** 上游 {@code Entity#captureDrops()}：读补丁加到 Entity 上的字段（初值 null）。 */
    default java.util.Collection captureDrops() {
        return dev.unimute.host.patch.ForgeInterfaceState.<java.util.Collection>get(
                this, "entity.captureDrops", null);
    }

    /** 上游 {@code Entity#captureDrops(Collection)}：返回旧值并换上新的那份。 */
    default java.util.Collection captureDrops(java.util.Collection drops) {
        java.util.Collection previous = dev.unimute.host.patch.ForgeInterfaceState.<java.util.Collection>get(
                this, "entity.captureDrops", null);
        dev.unimute.host.patch.ForgeInterfaceState.set(this, "entity.captureDrops", drops);
        return previous;
    }
    default void deserializeNBT(net.minecraft.class_2487 a0) {
    this.self().method_5651(a0);
    }
    default net.minecraft.class_1311 getClassification(boolean a0) {
    return this.self().method_5864().method_5891();
    }
    default float getEyeHeightForge(net.minecraft.class_4050 a0, net.minecraft.class_4048 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeEntity#getEyeHeightForge(Lnet/minecraft/world/entity/EntityDimensions;Lnet/minecraft/world/entity/Pose;)F —— 上游转调 Forge 补丁加在原版 Entity 上的 getEyeHeightAccess，该补丁成员不在本仓视图里");
    }
    /**
     * 上游 {@code Entity#getEyeInFluidType}：读补丁加到 Entity 上的 {@code forgeFluidTypeOnEyes} 字段
     * （由每实例流体高度表算出）。本宿主没有那张表，带码拒绝，不返回 null 冒充「眼睛不在流体里」。
     */
    default net.minecraftforge.fluids.FluidType getEyeInFluidType() {
        throw new UnsupportedOperationException(
                HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeEntity#getEyeInFluidType —— 上游读补丁加到 Entity 上的"
                        + " forgeFluidTypeOnEyes 字段（由流体高度表算出），本宿主没有那张表");
    }
    default float getFluidFallDistanceModifier(net.minecraftforge.fluids.FluidType a0) {
    return a0.getFallDistanceModifier(this.self());
    }
    default double getFluidMotionScale(net.minecraftforge.fluids.FluidType a0) {
    return a0.motionScale(this.self());
    }
    /**
     * 上游 {@code Entity#getMaxHeightFluidType}：在补丁加到 Entity 上的 {@code forgeFluidTypeHeight} 表里找
     * 高度最大的流体类型（空表时回落 {@code ForgeMod.EMPTY_TYPE}）。本宿主没有那张表，带码拒绝。
     */
    default net.minecraftforge.fluids.FluidType getMaxHeightFluidType() {
        throw new UnsupportedOperationException(
                HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeEntity#getMaxHeightFluidType —— 上游在补丁加到 Entity 上的"
                        + " forgeFluidTypeHeight 表里取最高者，本宿主没有那张表");
    }
    default net.minecraftforge.entity.PartEntity[] getParts() {
    return null;
    }
    /**
     * 上游 {@code Entity#getPersistentData}（反汇编：字段为 null 时先 new CompoundTag 再 getfield）：
     * 每个实体一份、同一实例多次调用返回同一个对象（模组往里写的数据下一次读得到）。
     */
    default net.minecraft.class_2487 getPersistentData() {
        return dev.unimute.host.patch.ForgeInterfaceState.computeIfAbsent(
                this, "entity.persistentData", net.minecraft.class_2487::new);
    }
    default net.minecraft.class_1799 getPickedResult(net.minecraft.class_239 a0) {
    class_1799 result = this.self().method_31480();
            if (result == null) {
                class_1826 egg = ForgeSpawnEggItem.fromEntityType(this.self().method_5864());
                result = egg != null ? new class_1799((class_1935)egg) : class_1799.field_8037;
            }
            return result;
    }
    default net.minecraft.class_3414 getSoundFromFluidType(net.minecraftforge.fluids.FluidType a0, net.minecraftforge.common.SoundAction a1) {
    return a0.getSound(this.self(), a1);
    }
    default boolean hasCustomOutlineRendering(net.minecraft.class_1657 a0) {
    return false;
    }
    /** 上游 {@code Entity#isAddedToWorld}：读补丁加到 Entity 上的布尔字段（构造期初值 false）。 */
    default boolean isAddedToWorld() {
        return dev.unimute.host.patch.ForgeInterfaceState.getBoolean(this, "entity.addedToWorld", false);
    }
    default boolean isEyeInFluidType(net.minecraftforge.fluids.FluidType a0) {
    return a0 == this.getEyeInFluidType();
    }
    /**
     * 上游 {@code Entity#isInFluidType()}：{@code forgeFluidTypeHeight.size() > 0}。
     * 本宿主没有那张表，带码拒绝（与两参版的 {@link #getFluidTypeHeight(FluidType)} 同口径）。
     */
    default boolean isInFluidType() {
        throw new UnsupportedOperationException(
                HostCodes.FORGE_PATCH_MEMBER_ABSENT + ": IForgeEntity#isInFluidType() —— "
                        + "上游读补丁加到 Entity 上的 forgeFluidTypeHeight 表是否非空，本宿主没有那张表");
    }
    default boolean isInFluidType(net.minecraft.class_3610 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeEntity#isInFluidType(Lnet/minecraft/world/level/material/FluidState;)Z —— 上游读 Forge 补丁成员 FluidState#getFluidType，该补丁成员不在本仓视图里");
    }
    default boolean isMultipartEntity() {
    return false;
    }
    default boolean isPushedByFluid(net.minecraftforge.fluids.FluidType a0) {
    return this.self().method_5675() && a0.canPushEntity(this.self());
    }
    /** 上游 {@code Entity#onAddedToWorld}：把那个布尔字段置 true。 */
    default void onAddedToWorld() {
        dev.unimute.host.patch.ForgeInterfaceState.set(this, "entity.addedToWorld", true);
    }

    /** 上游 {@code Entity#onRemovedFromWorld}：把那个布尔字段置 false。 */
    default void onRemovedFromWorld() {
        dev.unimute.host.patch.ForgeInterfaceState.set(this, "entity.addedToWorld", false);
    }

    /** 上游 {@code Entity#revive}：先 {@code unsetRemoved()}，再 {@code reviveCaps()}。 */
    default void revive() {
        dev.unimute.host.patch.ForgeInterfaceState.callMethod(self(), "method_31482");
        if (this instanceof net.minecraftforge.common.capabilities.ICapabilityProviderImpl<?> caps) {
            caps.reviveCaps();
        }
    }
    default boolean shouldUpdateFluidWhileBoating(net.minecraft.class_3610 a0, net.minecraft.class_1690 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeEntity#shouldUpdateFluidWhileBoating(Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/world/entity/Entity;)Z —— 上游转调 Forge 补丁加在 Boat 上的 shouldUpdateFluidWhileRiding，该补丁成员不在本仓视图里");
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen2 net/minecraftforge/common/extensions/IForgeEntity
    default void deserializeNBT(net.minecraft.class_7225.class_7874 a0, net.minecraft.class_2487 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeEntity#deserializeNBT(Lnet/minecraft/class_7225.class_7874;Lnet/minecraft/class_2487;)V");
    }
    default net.minecraft.class_2487 serializeNBT(net.minecraft.class_7225.class_7874 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeEntity#serializeNBT(Lnet/minecraft/class_7225.class_7874;)Lnet/minecraft/class_2487;");
    }
    // endregion forge1211gen2
}
