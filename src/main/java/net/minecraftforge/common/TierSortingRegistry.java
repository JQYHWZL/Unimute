package net.minecraftforge.common;

/**
 * 上游 net.minecraftforge:forge:1.20.1-47.4.28:universal（sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class TierSortingRegistry {
    public static net.minecraft.class_1832 byName(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#byName(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/world/item/Tier;");
    }
    public static java.util.List getSortedTiers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#getSortedTiers()Ljava/util/List;");
    }
    public static java.util.List getTiersLowerThan(net.minecraft.class_1832 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#getTiersLowerThan(Lnet/minecraft/world/item/Tier;)Ljava/util/List;");
    }
    public static boolean isCorrectTierForDrops(net.minecraft.class_1832 a0, net.minecraft.class_2680 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#isCorrectTierForDrops(Lnet/minecraft/world/item/Tier;Lnet/minecraft/world/level/block/state/BlockState;)Z");
    }
    public static boolean isTierSorted(net.minecraft.class_1832 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#isTierSorted(Lnet/minecraft/world/item/Tier;)Z");
    }
    public static net.minecraft.class_1832 registerTier(net.minecraft.class_1832 a0, net.minecraft.class_2960 a1, java.util.List a2, java.util.List a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#registerTier(Lnet/minecraft/world/item/Tier;Lnet/minecraft/resources/ResourceLocation;Ljava/util/List;Ljava/util/List;)Lnet/minecraft/world/item/Tier;");
    }
    public TierSortingRegistry() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.TierSortingRegistry#<init>()V");
    }

    /**
     * 上游包内 record {@code TierSortingRegistry.SyncPacket}：把等级表同步给客户端。
     * 实现了 {@code encode}（先写个数，再逐个写 {@code ResourceLocation}），与上游字节逐条一致。
     */
    record SyncPacket(java.util.List<net.minecraft.class_2960> tiers) {
        private void encode(net.minecraft.class_2540 buffer) {
            buffer.method_10804(tiers.size());
            for (net.minecraft.class_2960 tier : tiers) {
                buffer.method_10812(tier);
            }
        }
    }
}
