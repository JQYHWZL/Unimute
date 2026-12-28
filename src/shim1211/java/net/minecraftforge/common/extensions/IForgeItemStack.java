// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.common.extensions;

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
import net.minecraft.class_2561;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3956;
import net.minecraft.class_4538;
import net.minecraft.class_9285;

public interface IForgeItemStack {

    default net.minecraft.class_1799 getCraftingRemainingItem() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getCraftingRemainingItem，语义未实现");
    }
    default boolean hasCraftingRemainingItem() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#hasCraftingRemainingItem，语义未实现");
    }
    default int getBurnTime(net.minecraft.class_3956<?> a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getBurnTime，语义未实现");
    }
    default net.minecraft.class_1269 onItemUseFirst(net.minecraft.class_1838 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onItemUseFirst，语义未实现");
    }
    default boolean canPerformAction(net.minecraftforge.common.ToolAction a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canPerformAction，语义未实现");
    }
    default boolean onBlockStartBreak(net.minecraft.class_2338 a0, net.minecraft.class_1657 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onBlockStartBreak，语义未实现");
    }
    default boolean shouldCauseBlockBreakReset(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#shouldCauseBlockBreakReset，语义未实现");
    }
    default boolean canApplyAtEnchantingTable(net.minecraft.class_1887 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canApplyAtEnchantingTable，语义未实现");
    }
    default int getEnchantmentValue() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getEnchantmentValue，语义未实现");
    }
    default net.minecraft.class_1304 getEquipmentSlot() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getEquipmentSlot，语义未实现");
    }
    default boolean canDisableShield(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, net.minecraft.class_1309 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canDisableShield，语义未实现");
    }
    default boolean onEntitySwing(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onEntitySwing，语义未实现");
    }
    default void onStopUsing(net.minecraft.class_1309 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onStopUsing，语义未实现");
    }
    default int getEntityLifespan(net.minecraft.class_1937 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getEntityLifespan，语义未实现");
    }
    default boolean onEntityItemUpdate(net.minecraft.class_1542 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onEntityItemUpdate，语义未实现");
    }
    default void onInventoryTick(net.minecraft.class_1937 a0, net.minecraft.class_1657 a1, int a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onInventoryTick，语义未实现");
    }
    default void onHorseArmorTick(net.minecraft.class_1937 a0, net.minecraft.class_1308 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onHorseArmorTick，语义未实现");
    }
    default boolean canEquip(net.minecraft.class_1304 a0, net.minecraft.class_1297 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canEquip，语义未实现");
    }
    default boolean isBookEnchantable(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#isBookEnchantable，语义未实现");
    }
    default boolean onDroppedByPlayer(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onDroppedByPlayer，语义未实现");
    }
    default net.minecraft.class_2561 getHighlightTip(net.minecraft.class_2561 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getHighlightTip，语义未实现");
    }
    default boolean doesSneakBypassUse(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#doesSneakBypassUse，语义未实现");
    }
    default boolean isPiglinCurrency() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#isPiglinCurrency，语义未实现");
    }
    default boolean makesPiglinsNeutral(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#makesPiglinsNeutral，语义未实现");
    }
    default boolean isEnderMask(net.minecraft.class_1657 a0, net.minecraft.class_1560 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#isEnderMask，语义未实现");
    }
    default boolean canElytraFly(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canElytraFly，语义未实现");
    }
    default boolean elytraFlightTick(net.minecraft.class_1309 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#elytraFlightTick，语义未实现");
    }
    default boolean canWalkOnPowderedSnow(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canWalkOnPowderedSnow，语义未实现");
    }
    default net.minecraft.class_238 getSweepHitBox(net.minecraft.class_1657 a0, net.minecraft.class_1297 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getSweepHitBox，语义未实现");
    }
    default int damageItem(int a0, net.minecraft.class_3218 a1, net.minecraft.class_3222 a2, java.util.function.Consumer<net.minecraft.class_1792> a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#damageItem，语义未实现");
    }
    default void onDestroyed(net.minecraft.class_1542 a0, net.minecraft.class_1282 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#onDestroyed，语义未实现");
    }
    default boolean isNotReplaceableByPickAction(net.minecraft.class_1657 a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#isNotReplaceableByPickAction，语义未实现");
    }
    default boolean canGrindstoneRepair() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#canGrindstoneRepair，语义未实现");
    }
    default net.minecraft.class_9285 getDefaultAttributeModifiers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItemStack#getDefaultAttributeModifiers，语义未实现");
    }
}
