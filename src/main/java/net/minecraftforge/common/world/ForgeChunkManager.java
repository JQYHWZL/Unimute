package net.minecraftforge.common.world;

import java.util.Objects;

/**
 * 强制加载区块的账本（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 逐条对齐）。
 *
 * <h2>本文件只落了一部分</h2>
 *
 * <p><b>已实现</b>：嵌套 {@link TicketOwner}——比较键是「模组 id 先比、再比持有者」，
 * 相等按 {@code Objects.equals} 逐字段、哈希按 {@code Objects.hash(modId, owner)}，
 * 三者都与上游逐条一致（{@code javap -p -c} 的第 0～62 字节码对上）。
 *
 * <p><b>未实现</b>：本类的 21 个公开静态入口（{@code forceChunk} 三个重载、{@code hasForcedChunks}、
 * {@code readForgeForcedChunks}/{@code writeForgeForcedChunks}、{@code reinstatePersistentChunks}、
 * {@code setForcedChunkLoadingCallback}）以及嵌套 {@code TicketTracker}、{@code TicketHelper}、
 * {@code LoadingValidationCallback}。它们在缺口表里各自是一条，登记在
 * {@code handoffs/UNIM-392/needs-hand.tsv}。
 *
 * <p><b>为什么宁可缺成员也不给桩</b>：{@code forceChunk} 返回 {@code false} 在模组眼里是
 * 「这块区块没被强加载」，于是模组会重复申请、或者干脆放弃自己的区块加载；那是一种不报错、
 * 不崩、只是悄悄少功能的失败。缺成员会立刻 {@code NoSuchMethodError}，可查、可归因。
 */
public class ForgeChunkManager {

    /**
     * 一次强制加载的持有者标识（上游 {@code ForgeChunkManager$TicketOwner}）。
     *
     * <p>比较次序就是上游的「先模组、后持有者」：{@code modId.compareTo} 非零直接返回，
     * 否则 {@code owner.compareTo}。这个次序决定了同一模组内票据的稳定顺序，
     * 也决定了跨模组的去重边界，所以不能简化成单一字段比较。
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
