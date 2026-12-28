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
import net.minecraft.class_3619;
import net.minecraft.class_3620;
import net.minecraft.class_4538;
import net.minecraft.class_4643;
import net.minecraft.class_5819;
import net.minecraft.class_7;
import net.minecraft.class_8235;
import net.minecraft.class_9168;

public interface IForgeBlock {

    default float getFriction(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getFriction，语义未实现");
    }
    default int getLightEmission(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getLightEmission，语义未实现");
    }
    default boolean isLadder(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1309 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isLadder，语义未实现");
    }
    default boolean makesOpenTrapdoorAboveClimbable(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_2680 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#makesOpenTrapdoorAboveClimbable，语义未实现");
    }
    default boolean isBurning(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isBurning，语义未实现");
    }
    default boolean canHarvestBlock(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canHarvestBlock，语义未实现");
    }
    default boolean onDestroyedByPlayer(net.minecraft.class_2680 a0, net.minecraft.class_1937 a1, net.minecraft.class_2338 a2, net.minecraft.class_1657 a3, boolean a4, net.minecraft.class_3610 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onDestroyedByPlayer，语义未实现");
    }
    default boolean isBed(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isBed，语义未实现");
    }
    default java.util.Optional<net.minecraft.class_243> getRespawnPosition(net.minecraft.class_2680 a0, net.minecraft.class_1299<?> a1, net.minecraft.class_4538 a2, net.minecraft.class_2338 a3, float a4, net.minecraft.class_1309 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getRespawnPosition，语义未实现");
    }
    default boolean isValidSpawn(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_9168 a3, net.minecraft.class_1299<?> a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isValidSpawn，语义未实现");
    }
    default void setBedOccupied(net.minecraft.class_2680 a0, net.minecraft.class_1937 a1, net.minecraft.class_2338 a2, net.minecraft.class_1309 a3, boolean a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#setBedOccupied，语义未实现");
    }
    default net.minecraft.class_2350 getBedDirection(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getBedDirection，语义未实现");
    }
    default float getExplosionResistance(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1927 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getExplosionResistance，语义未实现");
    }
    default net.minecraft.class_1799 getCloneItemStack(net.minecraft.class_2680 a0, net.minecraft.class_239 a1, net.minecraft.class_4538 a2, net.minecraft.class_2338 a3, net.minecraft.class_1657 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getCloneItemStack，语义未实现");
    }
    default boolean addLandingEffects(net.minecraft.class_2680 a0, net.minecraft.class_3218 a1, net.minecraft.class_2338 a2, net.minecraft.class_2680 a3, net.minecraft.class_1309 a4, int a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#addLandingEffects，语义未实现");
    }
    default boolean addRunningEffects(net.minecraft.class_2680 a0, net.minecraft.class_1937 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#addRunningEffects，语义未实现");
    }
    boolean canSustainPlant(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3, net.minecraftforge.common.IPlantable a4);
    default boolean onTreeGrow(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, java.util.function.BiConsumer<net.minecraft.class_2338, net.minecraft.class_2680> a2, net.minecraft.class_5819 a3, net.minecraft.class_2338 a4, net.minecraft.class_4643 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onTreeGrow，语义未实现");
    }
    default boolean isFertile(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isFertile，语义未实现");
    }
    default boolean isConduitFrame(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_2338 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isConduitFrame，语义未实现");
    }
    default boolean isPortalFrame(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isPortalFrame，语义未实现");
    }
    default int getExpDrop(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_5819 a2, net.minecraft.class_2338 a3, int a4, int a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getExpDrop，语义未实现");
    }
    default net.minecraft.class_2680 rotate(net.minecraft.class_2680 a0, net.minecraft.class_1936 a1, net.minecraft.class_2338 a2, net.minecraft.class_2470 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#rotate，语义未实现");
    }
    default float getEnchantPowerBonus(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getEnchantPowerBonus，语义未实现");
    }
    default void onNeighborChange(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_2338 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onNeighborChange，语义未实现");
    }
    default boolean shouldCheckWeakPower(net.minecraft.class_2680 a0, net.minecraft.class_8235 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#shouldCheckWeakPower，语义未实现");
    }
    default boolean getWeakChanges(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getWeakChanges，语义未实现");
    }
    net.minecraft.class_2498 getSoundType(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3);
    default int getBeaconColorMultiplier(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_2338 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getBeaconColorMultiplier，语义未实现");
    }
    default net.minecraft.class_2680 getStateAtViewpoint(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_243 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getStateAtViewpoint，语义未实现");
    }
    default net.minecraft.class_7 getBlockPathType(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1308 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getBlockPathType，语义未实现");
    }
    default net.minecraft.class_7 getAdjacentBlockPathType(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1308 a3, net.minecraft.class_7 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getAdjacentBlockPathType，语义未实现");
    }
    default boolean isSlimeBlock(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isSlimeBlock，语义未实现");
    }
    default boolean isStickyBlock(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isStickyBlock，语义未实现");
    }
    default boolean canStickTo(net.minecraft.class_2680 a0, net.minecraft.class_2680 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canStickTo，语义未实现");
    }
    default int getFlammability(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getFlammability，语义未实现");
    }
    default boolean isFlammable(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isFlammable，语义未实现");
    }
    default void onCaughtFire(net.minecraft.class_2680 a0, net.minecraft.class_1937 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3, net.minecraft.class_1309 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onCaughtFire，语义未实现");
    }
    default int getFireSpreadSpeed(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getFireSpreadSpeed，语义未实现");
    }
    default boolean isFireSource(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isFireSource，语义未实现");
    }
    default boolean canEntityDestroy(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canEntityDestroy，语义未实现");
    }
    default boolean canDropFromExplosion(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1927 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canDropFromExplosion，语义未实现");
    }
    default void onBlockExploded(net.minecraft.class_2680 a0, net.minecraft.class_1937 a1, net.minecraft.class_2338 a2, net.minecraft.class_1927 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onBlockExploded，语义未实现");
    }
    default boolean collisionExtendsVertically(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_1297 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#collisionExtendsVertically，语义未实现");
    }
    default boolean shouldDisplayFluidOverlay(net.minecraft.class_2680 a0, net.minecraft.class_1920 a1, net.minecraft.class_2338 a2, net.minecraft.class_3610 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#shouldDisplayFluidOverlay，语义未实现");
    }
    default net.minecraft.class_2680 getToolModifiedState(net.minecraft.class_2680 a0, net.minecraft.class_1838 a1, net.minecraftforge.common.ToolAction a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getToolModifiedState，语义未实现");
    }
    default boolean isScaffolding(net.minecraft.class_2680 a0, net.minecraft.class_4538 a1, net.minecraft.class_2338 a2, net.minecraft.class_1309 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#isScaffolding，语义未实现");
    }
    default boolean canConnectRedstone(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canConnectRedstone，语义未实现");
    }
    default boolean hidesNeighborFace(net.minecraft.class_1922 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, net.minecraft.class_2680 a3, net.minecraft.class_2350 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#hidesNeighborFace，语义未实现");
    }
    default boolean supportsExternalFaceHiding(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#supportsExternalFaceHiding，语义未实现");
    }
    default void onBlockStateChange(net.minecraft.class_4538 a0, net.minecraft.class_2338 a1, net.minecraft.class_2680 a2, net.minecraft.class_2680 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#onBlockStateChange，语义未实现");
    }
    default boolean canBeHydrated(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_3610 a3, net.minecraft.class_2338 a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#canBeHydrated，语义未实现");
    }
    default net.minecraft.class_3620 getMapColor(net.minecraft.class_2680 a0, net.minecraft.class_1922 a1, net.minecraft.class_2338 a2, net.minecraft.class_3620 a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getMapColor，语义未实现");
    }
    default net.minecraft.class_2680 getAppearance(net.minecraft.class_2680 a0, net.minecraft.class_1920 a1, net.minecraft.class_2338 a2, net.minecraft.class_2350 a3, net.minecraft.class_2680 a4, net.minecraft.class_2338 a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getAppearance，语义未实现");
    }
    default net.minecraft.class_3619 getPistonPushReaction(net.minecraft.class_2680 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.common.extensions.IForgeBlock#getPistonPushReaction，语义未实现");
    }
}
