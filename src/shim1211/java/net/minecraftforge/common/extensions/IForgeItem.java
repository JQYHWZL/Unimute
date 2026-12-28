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
import net.minecraft.class_1741.class_9196;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1838;
import net.minecraft.class_1887;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_238;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3956;
import net.minecraft.class_4538;
import net.minecraft.class_9285;

public interface IForgeItem {

    default net.minecraft.class_9285 getAttributeModifiers(net.minecraft.class_1304 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getAttributeModifiers，语义未实现");
    }
    default net.minecraft.class_9285 getDefaultAttributeModifiers(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getDefaultAttributeModifiers，语义未实现");
    }
    default boolean onDroppedByPlayer(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onDroppedByPlayer，语义未实现");
    }
    default net.minecraft.class_2561 getHighlightTip(net.minecraft.class_1799 a0, net.minecraft.class_2561 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getHighlightTip，语义未实现");
    }
    default net.minecraft.class_1269 onItemUseFirst(net.minecraft.class_1799 a0, net.minecraft.class_1838 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onItemUseFirst，语义未实现");
    }
    default boolean isPiglinCurrency(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#isPiglinCurrency，语义未实现");
    }
    default boolean makesPiglinsNeutral(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#makesPiglinsNeutral，语义未实现");
    }
    default boolean onBlockStartBreak(net.minecraft.class_1799 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onBlockStartBreak，语义未实现");
    }
    default void onStopUsing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onStopUsing，语义未实现");
    }
    default boolean onLeftClickEntity(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onLeftClickEntity，语义未实现");
    }
    default net.minecraft.class_1799 getCraftingRemainingItem(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getCraftingRemainingItem，语义未实现");
    }
    default boolean hasCraftingRemainingItem(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#hasCraftingRemainingItem，语义未实现");
    }
    default int getEntityLifespan(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getEntityLifespan，语义未实现");
    }
    default boolean hasCustomEntity(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#hasCustomEntity，语义未实现");
    }
    default net.minecraft.class_1297 createEntity(net.minecraft.class_1937 a0, net.minecraft.class_1297 a1, net.minecraft.class_1799 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#createEntity，语义未实现");
    }
    default boolean onEntityItemUpdate(net.minecraft.class_1799 a0, net.minecraft.class_1542 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onEntityItemUpdate，语义未实现");
    }
    default boolean doesSneakBypassUse(net.minecraft.class_1799 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#doesSneakBypassUse，语义未实现");
    }
    default void onInventoryTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1657 a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onInventoryTick，语义未实现");
    }
    default boolean canEquip(net.minecraft.class_1799 a0, net.minecraft.class_1304 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canEquip，语义未实现");
    }
    default net.minecraft.class_1304 getEquipmentSlot(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getEquipmentSlot，语义未实现");
    }
    default boolean isBookEnchantable(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#isBookEnchantable，语义未实现");
    }
    default net.minecraft.class_2960 getArmorTexture(net.minecraft.class_1799 a0, net.minecraft.class_1297 a1, net.minecraft.class_1304 a2, net.minecraft.class_1741.class_9196 a3, boolean a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getArmorTexture，语义未实现");
    }
    default boolean onEntitySwing(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onEntitySwing，语义未实现");
    }
    default boolean canPerformAction(net.minecraft.class_1799 a0, net.minecraftforge.common.ToolAction a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canPerformAction，语义未实现");
    }
    default int getEnchantmentValue(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getEnchantmentValue，语义未实现");
    }
    default boolean canApplyAtEnchantingTable(net.minecraft.class_1799 a0, net.minecraft.class_1887 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canApplyAtEnchantingTable，语义未实现");
    }
    default boolean shouldCauseReequipAnimation(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#shouldCauseReequipAnimation，语义未实现");
    }
    default boolean shouldCauseBlockBreakReset(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#shouldCauseBlockBreakReset，语义未实现");
    }
    default boolean canContinueUsing(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canContinueUsing，语义未实现");
    }
    default java.lang.String getCreatorModId(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getCreatorModId，语义未实现");
    }
    default boolean canDisableShield(net.minecraft.class_1799 a0, net.minecraft.class_1799 a1, net.minecraft.class_1309 a2, net.minecraft.class_1309 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canDisableShield，语义未实现");
    }
    default int getBurnTime(net.minecraft.class_1799 a0, net.minecraft.class_3956<?> a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getBurnTime，语义未实现");
    }
    default void onHorseArmorTick(net.minecraft.class_1799 a0, net.minecraft.class_1937 a1, net.minecraft.class_1308 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onHorseArmorTick，语义未实现");
    }
    default int damageItem(net.minecraft.class_1799 a0, int a1, net.minecraft.class_3218 a2, net.minecraft.class_3222 a3, java.util.function.Consumer<net.minecraft.class_1792> a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#damageItem，语义未实现");
    }
    default void onDestroyed(net.minecraft.class_1542 a0, net.minecraft.class_1282 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#onDestroyed，语义未实现");
    }
    default boolean isEnderMask(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1560 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#isEnderMask，语义未实现");
    }
    default boolean canElytraFly(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canElytraFly，语义未实现");
    }
    default boolean elytraFlightTick(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#elytraFlightTick，语义未实现");
    }
    default boolean canWalkOnPowderedSnow(net.minecraft.class_1799 a0, net.minecraft.class_1309 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canWalkOnPowderedSnow，语义未实现");
    }
    default net.minecraft.class_238 getSweepHitBox(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getSweepHitBox，语义未实现");
    }
    default int getDefaultTooltipHideFlags(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getDefaultTooltipHideFlags，语义未实现");
    }
    default boolean isNotReplaceableByPickAction(net.minecraft.class_1799 a0, net.minecraft.class_1657 a1, int a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#isNotReplaceableByPickAction，语义未实现");
    }
    default boolean canGrindstoneRepair(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#canGrindstoneRepair，语义未实现");
    }
    default net.minecraftforge.common.capabilities.ICapabilityProvider getCapabilityProvider(net.minecraft.class_1799 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeItem#getCapabilityProvider，语义未实现");
    }
}
