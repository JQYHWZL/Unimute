package net.minecraftforge.common;

/**
 * 上游 net.minecraftforge:forge:1.20.1-47.4.28:universal（sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class TierSortingRegistry {
    private static final com.google.common.collect.BiMap<net.minecraft.class_2960, net.minecraft.class_1832> tiers =
            com.google.common.collect.HashBiMap.create();

    /** 上游 {@code byName}：按名字取等级（未登记返回 null）。 */
    public static net.minecraft.class_1832 byName(net.minecraft.class_2960 a0) {
        return tiers.get(a0);
    }

    /** 上游 {@code getName}：按等级取它登记的名字（未登记返回 null）。 */
    public static net.minecraft.class_2960 getName(net.minecraft.class_1832 tier) {
        return tiers.inverse().get(tier);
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

    /** 上游 {@code isTierSorted}：这个名字登记过就算排过序（{@code getName(tier) != null}）。 */
    public static boolean isTierSorted(net.minecraft.class_1832 a0) {
        return getName(a0) != null;
    }

    /** 上游 {@code registerTier} 的登记部分：同名的重复登记直接抛（一个名字只对应一个等级）。 */
    public static net.minecraft.class_1832 registerTier(net.minecraft.class_1832 tier, net.minecraft.class_2960 name,
            java.util.List a2, java.util.List a3) {
        if (tiers.containsKey(name)) {
            throw new IllegalArgumentException("Tier " + name + " is already registered");
        }
        tiers.put(name, tier);
        return tier;
    }
    public TierSortingRegistry() {
        super();
    }

    /**
     * 上游 {@code TierSortingRegistry.ClientEvents}：客户端登入时重算等级顺序。
     * 本宿主的等级排序图（{@code edges}/{@code sortedTiers} 与重算链）还没有承载，注册一个监听器只会指到
     * 不存在的重算入口，所以按既定口径带码拒绝。
     */
    public static class ClientEvents {
        private ClientEvents() {
        }

        public static void init() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " TierSortingRegistry.ClientEvents.init：等级排序图与 recalculateItemTiers 重算链未承载");
        }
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
