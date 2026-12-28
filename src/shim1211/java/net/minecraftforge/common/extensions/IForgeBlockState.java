// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.common.extensions;

import net.minecraft.class_1297;
import net.minecraft.class_1299;
import net.minecraft.class_1308;
import net.minecraft.class_1309;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraft.class_1838;
import net.minecraft.class_1920;
import net.minecraft.class_1922;
import net.minecraft.class_1927;
import net.minecraft.class_1936;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_239;
import net.minecraft.class_243;
import net.minecraft.class_2470;
import net.minecraft.class_2498;
import net.minecraft.class_2680;
import net.minecraft.class_3218;
import net.minecraft.class_3610;
import net.minecraft.class_4538;
import net.minecraft.class_4643;
import net.minecraft.class_5819;
import net.minecraft.class_7;
import net.minecraft.class_8235;
import net.minecraft.class_9168;

public interface IForgeBlockState {

    default float getFriction(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getFriction，语义未实现");
    }
    default int getLightEmission(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getLightEmission，语义未实现");
    }
    default boolean isLadder(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_1309 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isLadder，语义未实现");
    }
    default boolean canHarvestBlock(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canHarvestBlock，语义未实现");
    }
    default boolean onDestroyedByPlayer(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_1657 a2, boolean a3, net.minecraft.class_3610 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onDestroyedByPlayer，语义未实现");
    }
    default boolean isBed(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1309 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isBed，语义未实现");
    }
    default boolean isValidSpawn(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_9168 a2, net.minecraft.class_1299<?> a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isValidSpawn，语义未实现");
    }
    default java.util.Optional<net.minecraft.class_243> getRespawnPosition(net.minecraft.class_1299<?> a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, float a3, net.minecraft.class_1309 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getRespawnPosition，语义未实现");
    }
    default void setBedOccupied(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_1309 a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#setBedOccupied，语义未实现");
    }
    default net.minecraft.class_2350 getBedDirection(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getBedDirection，语义未实现");
    }
    default float getExplosionResistance(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1927 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getExplosionResistance，语义未实现");
    }
    default net.minecraft.class_1799 getCloneItemStack(net.minecraft.class_239 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getCloneItemStack，语义未实现");
    }
    default boolean addLandingEffects(net.minecraft.class_3218 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, net.minecraft.class_1309 a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#addLandingEffects，语义未实现");
    }
    default boolean addRunningEffects(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#addRunningEffects，语义未实现");
    }
    default boolean canSustainPlant(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2, net.minecraftforge.common.IPlantable a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canSustainPlant，语义未实现");
    }
    default boolean onTreeGrow(net.minecraft.class_4538 a0, java.util.function.BiConsumer<net.minecraft.class_2338, net.minecraft.class_2680> a1, net.minecraft.class_5819 a2, net.minecraft.class_2338 a3, net.minecraft.class_4643 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onTreeGrow，语义未实现");
    }
    default boolean isFertile(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isFertile，语义未实现");
    }
    default boolean isConduitFrame(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isConduitFrame，语义未实现");
    }
    default boolean isPortalFrame(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isPortalFrame，语义未实现");
    }
    default int getExpDrop(net.minecraft.class_4538 a0, net.minecraft.class_5819 a1, net.minecraft.class_2338 a2, int a3, int a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getExpDrop，语义未实现");
    }
    default net.minecraft.class_2680 rotate(net.minecraft.class_1936 a0, net.minecraft.class_2338 a1, net.minecraft.class_2470 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#rotate，语义未实现");
    }
    default float getEnchantPowerBonus(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getEnchantPowerBonus，语义未实现");
    }
    default void onNeighborChange(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onNeighborChange，语义未实现");
    }
    default boolean shouldCheckWeakPower(net.minecraft.class_8235 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#shouldCheckWeakPower，语义未实现");
    }
    default boolean getWeakChanges(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getWeakChanges，语义未实现");
    }
    default net.minecraft.class_2498 getSoundType(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getSoundType，语义未实现");
    }
    default int getBeaconColorMultiplier(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getBeaconColorMultiplier，语义未实现");
    }
    default net.minecraft.class_2680 getStateAtViewpoint(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_243 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getStateAtViewpoint，语义未实现");
    }
    default boolean isSlimeBlock() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isSlimeBlock，语义未实现");
    }
    default boolean isStickyBlock() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isStickyBlock，语义未实现");
    }
    default boolean canStickTo(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canStickTo，语义未实现");
    }
    default int getFlammability(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getFlammability，语义未实现");
    }
    default boolean isFlammable(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isFlammable，语义未实现");
    }
    default void onCaughtFire(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2, net.minecraft.class_1309 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onCaughtFire，语义未实现");
    }
    default int getFireSpreadSpeed(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getFireSpreadSpeed，语义未实现");
    }
    default boolean isFireSource(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isFireSource，语义未实现");
    }
    default boolean canEntityDestroy(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canEntityDestroy，语义未实现");
    }
    default boolean isBurning(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isBurning，语义未实现");
    }
    default net.minecraft.class_7 getBlockPathType(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1308 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getBlockPathType，语义未实现");
    }
    default net.minecraft.class_7 getAdjacentBlockPathType(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1308 a2, net.minecraft.class_7 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getAdjacentBlockPathType，语义未实现");
    }
    default boolean canDropFromExplosion(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1927 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canDropFromExplosion，语义未实现");
    }
    default void onBlockExploded(net.minecraft.class_1937 a0, net.minecraft.class_2338 a1, net.minecraft.class_1927 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onBlockExploded，语义未实现");
    }
    default boolean collisionExtendsVertically(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_1297 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#collisionExtendsVertically，语义未实现");
    }
    default boolean shouldDisplayFluidOverlay(net.minecraft.class_1920 a0, net.minecraft.class_2338 a1, net.minecraft.class_3610 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#shouldDisplayFluidOverlay，语义未实现");
    }
    default net.minecraft.class_2680 getToolModifiedState(net.minecraft.class_1838 a0, net.minecraftforge.common.ToolAction a1, boolean a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getToolModifiedState，语义未实现");
    }
    default boolean isScaffolding(net.minecraft.class_1309 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#isScaffolding，语义未实现");
    }
    default boolean canRedstoneConnectTo(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canRedstoneConnectTo，语义未实现");
    }
    default boolean hidesNeighborFace(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#hidesNeighborFace，语义未实现");
    }
    default boolean supportsExternalFaceHiding() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#supportsExternalFaceHiding，语义未实现");
    }
    default void onBlockStateChange(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#onBlockStateChange，语义未实现");
    }
    default boolean canBeHydrated(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_3610 a2, net.minecraft.class_2338 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#canBeHydrated，语义未实现");
    }
    default net.minecraft.class_2680 getAppearance(net.minecraft.class_1920 a0, net.minecraft.class_2338 a1, net.minecraft.class_2350 a2, net.minecraft.class_2680 a3, net.minecraft.class_2338 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlockState#getAppearance，语义未实现");
    }
}
