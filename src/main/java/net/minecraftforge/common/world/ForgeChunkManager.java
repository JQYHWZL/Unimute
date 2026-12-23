package net.minecraftforge.common.world;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.class_1297;
import net.minecraft.class_1932;
import net.minecraft.class_2338;
import net.minecraft.class_2487;
import net.minecraft.class_3218;

/**
 * 强制加载区块的账本（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 逐条对齐）。
 *
 * <h2>哪些是真实现，哪些是带码拒绝</h2>
 *
 * <p><b>真实现</b>：
 * <ul>
 *   <li>{@link TicketOwner}：比较键「先模组 id、再持有者」，相等按 {@code Objects.equals} 逐字段，
 *       哈希按 {@code Objects.hash(modId, owner)}——与上游第 0～62 字节码一致。</li>
 *   <li>{@link TicketTracker} 的构造器：什么都不做。它不假装追踪任何票据。</li>
 * </ul>
 *
 * <p><b>带码拒绝（本类没有实现上游语义，调用即抛 {@link UnsupportedOperationException}，
 * 码 {@code SHIM_MEMBER_UNIMPLEMENTED}，消息里带上游描述符）</b>：8 个静态入口
 * （三个 {@code forceChunk} 重载、{@code hasForcedChunks}、{@code read/writeForgeForcedChunks}、
 * {@code reinstatePersistentChunks}、{@code setForcedChunkLoadingCallback}），
 * {@link TicketHelper} 的六个读写成员，
 * {@link TicketTracker#getChunks}/{@link TicketTracker#getTickingChunks}/{@link TicketTracker#isEmpty}。
 *
 * <p><b>为什么不返回 {@code false} / 空表</b>：{@code forceChunk} 返回 {@code false} 在模组眼里是
 * 「这块区块没被强加载」，{@code hasForcedChunks} 返回 {@code false} 是「这里没人强加载」——
 * 两者都会让模组悄悄少功能、日志里也没有痕迹。抛带码异常至少能被玩家的崩溃报告和我们的启动摘要抓到。
 *
 * <p>这些成员属于<b>能力债</b>，不是「已实现」。登记在 {@code handoffs/UNIM-392/needs-hand.tsv}。
 */
public class ForgeChunkManager {

    /** 上游的公开构造器（无人写状态，真实现）。 */
    public ForgeChunkManager() {
    }

    /**
     * 申请强加载一块区块。
     *
     * <p>上游语义：把 {@code (chunkX, chunkZ)} 记到 {@code modId} 名下的持有者 {@code owner} 账上，
     * 已强加载则返回 {@code false}，新申请返回 {@code true}；{@code add} 决定「记账」还是「注销」。
     * <b>本实现未实现，调用即抛。</b>
     */
    public static boolean forceChunk(class_3218 level, String modId, UUID owner, int chunkX, int chunkZ,
            boolean add, boolean ticking) {
        throw unimplemented("forceChunk(Lnet/minecraft/server/level/ServerLevel;Ljava/lang/String;Ljava/util/UUID;IIZZ)Z");
    }

    /**
     * 同上，持有者是一个方块位置。
     *
     * <p><b>本实现未实现，调用即抛。</b>
     */
    public static boolean forceChunk(class_3218 level, String modId, class_2338 owner, int chunkX, int chunkZ,
            boolean add, boolean ticking) {
        throw unimplemented("forceChunk(Lnet/minecraft/server/level/ServerLevel;Ljava/lang/String;Lnet/minecraft/core/BlockPos;IIZZ)Z");
    }

    /**
     * 同上，持有者是一个实体。
     *
     * <p><b>本实现未实现，调用即抛。</b>
     */
    public static boolean forceChunk(class_3218 level, String modId, class_1297 owner, int chunkX, int chunkZ,
            boolean add, boolean ticking) {
        throw unimplemented("forceChunk(Lnet/minecraft/server/level/ServerLevel;Ljava/lang/String;Lnet/minecraft/world/entity/Entity;IIZZ)Z");
    }

    /**
     * 这个世界有没有任何被强加载的区块。上游读存档里的票据表。<b>本实现未实现，调用即抛</b>
     * （返回 {@code false} 会被模组读成「这里没人强加载」）。
     */
    public static boolean hasForcedChunks(class_3218 level) {
        throw unimplemented("hasForcedChunks(Lnet/minecraft/server/level/ServerLevel;)Z");
    }

    /**
     * 从存档标签里读出强加载票据，分给方块持有者与实体持有者两张表。上游用
     * {@code TicketTracker} 做「同名票据合并」的中间层。<b>本实现未实现，调用即抛。</b>
     */
    public static void readForgeForcedChunks(class_2487 tag, TicketTracker<?> blockTickets,
            TicketTracker<?> entityTickets) {
        throw unimplemented("readForgeForcedChunks(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraftforge/common/world/ForgeChunkManager$TicketTracker;Lnet/minecraftforge/common/world/ForgeChunkManager$TicketTracker;)V");
    }

    /**
     * 把存档里的票据写回。上游同样经 {@code TicketTracker} 归并。{@code RuntimeException} 之外的失败形态
     * 由上游自己决定，这里只负责说明「我们没实现」：<b>本实现未实现，调用即抛。</b>
     */
    public static void writeForgeForcedChunks(class_2487 tag, TicketTracker<?> blockTickets,
            TicketTracker<?> entityTickets) {
        throw unimplemented("writeForgeForcedChunks(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraftforge/common/world/ForgeChunkManager$TicketTracker;Lnet/minecraftforge/common/world/ForgeChunkManager$TicketTracker;)V");
    }

    /**
     * 世界加载时把持久化的强加载区块重新挂上。上游从 {@code ForcedChunksSavedData} 取票据。
     * <b>本实现未实现，调用即抛。</b>
     */
    public static void reinstatePersistentChunks(class_3218 level, class_1932 savedData) {
        throw unimplemented("reinstatePersistentChunks(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/ForcedChunksSavedData;)V");
    }

    /**
     * 注册「这个模组的票据还有效吗」的校验回调（世界加载时逐个确认，失效的票据丢掉）。
     * <b>本实现未实现，调用即抛。</b>
     */
    public static void setForcedChunkLoadingCallback(String modId, LoadingValidationCallback callback) {
        throw unimplemented("setForcedChunkLoadingCallback(Ljava/lang/String;Lnet/minecraftforge/common/world/ForgeChunkManager$LoadingValidationCallback;)V");
    }

    private static UnsupportedOperationException unimplemented(String descriptor) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ForgeChunkManager#" + descriptor + " —— 上游语义未实现，调用即抛（返回 false 会被读成"
                + "「这块区块没被强加载」，那是无声少功能）");
    }

    /**
     * 模组可以注册的「票据有效性」回调（上游 {@code ForgeChunkManager$LoadingValidationCallback}）。
     */
    public interface LoadingValidationCallback {

        /**
         * 世界加载时对每个模组的票据跑一次；上游把 {@link TicketHelper} 递进来让模组自己删掉失效票据。
         *
         * <p>这是模组要实现的回调，本类**没有**替它做任何决定；而 {@code setForcedChunkLoadingCallback}
         * 未实现，所以我们从不触发它——注册即抛（见该方法的说明）。
         */
        void validateTickets(class_3218 level, TicketHelper helper);
    }

    /**
     * 递给 {@link LoadingValidationCallback} 的票据视图（上游 {@code ForgeChunkManager$TicketHelper}）。
     *
     * <p>六个公开成员在上游都是「改这张表」，它们的语义是<b>删掉模组认为失效的票据</b>。
     * <b>本实现一律抛，不返回空表</b>：空表等于告诉模组「你没有任何票据」，模组会把仍然有效的
     * 强制加载主动注销掉。
     */
    public static class TicketHelper {

        private TicketHelper() {
        }

        /** 方块持有者名下的票据表（键是方块位置）。<b>本实现未实现，调用即抛。</b> */
        public Map getBlockTickets() {
            throw unimplemented("TicketHelper#getBlockTickets()Ljava/util/Map;");
        }

        /** 实体持有者名下的票据表（键是实体 UUID）。<b>本实现未实现，调用即抛。</b> */
        public Map getEntityTickets() {
            throw unimplemented("TicketHelper#getEntityTickets()Ljava/util/Map;");
        }

        /** 注销某个实体持有者的全部票据。<b>本实现未实现，调用即抛。</b> */
        public void removeAllTickets(UUID owner) {
            throw unimplemented("TicketHelper#removeAllTickets(Ljava/util/UUID;)V");
        }

        /** 注销某个方块位置持有者的全部票据。<b>本实现未实现，调用即抛。</b> */
        public void removeAllTickets(class_2338 owner) {
            throw unimplemented("TicketHelper#removeAllTickets(Lnet/minecraft/core/BlockPos;)V");
        }

        /** 注销某实体持有者的单张票据。<b>本实现未实现，调用即抛。</b> */
        public void removeTicket(UUID owner, long chunk, boolean ticking) {
            throw unimplemented("TicketHelper#removeTicket(Ljava/util/UUID;JZ)V");
        }

        /** 注销某方块位置持有者的单张票据。<b>本实现未实现，调用即抛。</b> */
        public void removeTicket(class_2338 owner, long chunk, boolean ticking) {
            throw unimplemented("TicketHelper#removeTicket(Lnet/minecraft/core/BlockPos;JZ)V");
        }
    }

    /**
     * 「同名票据合并」的中间表（上游 {@code ForgeChunkManager$TicketTracker}）。
     *
     * <p>上游构造器造两张空表，读存档时按持有者累积、写回时展开。我们不追踪票据，所以构造器是空的
     * ——不声明那两张表，也就没有「声明了却永远空着」的字段可言；三个查询成员一律抛，
     * 避免模组把「空」当成「没有强加载」。
     */
    public static class TicketTracker<T extends Comparable<? super T>> {

        public TicketTracker() {
        }

        /** 非 ticking 的票据表。<b>本实现未实现，调用即抛。</b> */
        public Map getChunks() {
            throw unimplemented("TicketTracker#getChunks()Ljava/util/Map;");
        }

        /** ticking 的票据表。<b>本实现未实现，调用即抛。</b> */
        public Map getTickingChunks() {
            throw unimplemented("TicketTracker#getTickingChunks()Ljava/util/Map;");
        }

        /** 两张表都空。上游用它决定「要不要写存档」。<b>本实现未实现，调用即抛。</b> */
        public boolean isEmpty() {
            throw unimplemented("TicketTracker#isEmpty()Z");
        }
    }

    /**
     * 一次强制加载的持有者标识（上游 {@code ForgeChunkManager$TicketOwner}）。
     *
     * <p>比较次序就是上游的「先模组、后持有者」：{@code modId.compareTo} 非零直接返回，
     * 否则 {@code owner.compareTo}。这个次序决定同一模组内票据的稳定顺序与跨模组的去重边界，
     * 不能简化成单一字段比较。
     */
    public static class TicketOwner<T extends Comparable<? super T>> implements Comparable<TicketOwner<T>> {

        private final String modId;

        private final T owner;

        private TicketOwner(String modId, T owner) {
            this.modId = modId;
            this.owner = owner;
        }

        @Override
        public int compareTo(TicketOwner<T> other) {
            int ret = this.modId.compareTo(other.modId);
            return ret != 0 ? ret : this.owner.compareTo(other.owner);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other != null && getClass() == other.getClass()) {
                TicketOwner<?> that = (TicketOwner<?>) other;
                return Objects.equals(this.modId, that.modId) && Objects.equals(this.owner, that.owner);
            }
            return false;
        }

        @Override
        public int hashCode() {
            return Objects.hash(modId, owner);
        }
    }
}
