package net.minecraftforge.common;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.class_1923;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_238;
import net.minecraft.class_243;
import net.minecraft.class_2818;
import net.minecraft.class_4538;
import net.minecraftforge.common.ticket.AABBTicket;
import net.minecraftforge.common.ticket.ChunkTicketManager;
import net.minecraftforge.common.ticket.ITicketManager;
import net.minecraftforge.common.ticket.SimpleTicket;

/**
 * 耕地保水票据（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.FarmlandWaterManager}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…FarmlandWaterManager'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>公开面按上游字节逐条对齐：{@code addCustomTicket}、{@code addAABBTicket}、{@code hasBlockWaterTicket}，
 *       以及包内 {@code removeTickets(ChunkAccess)}。<b>全部实现</b>。</li>
 *   <li>{@link #hasBlockWaterTicket} 的判据照字节码还原：区块坐标用 {@code x >> 4} 与 {@code z >> 4}；
 *       查询点取方块**中心**（各轴 {@code + 0.5}，三个 {@code ldc2_w 0.5} 在字节码里）；逐个票据 {@code matches}。
 *       方块坐标成员名走 SRG→intermediary 两跳：{@code m_123341_}→{@code method_10263}（x）、
 *       {@code m_123342_}→{@code method_10264}（y）、{@code m_123343_}→{@code method_10260}（z）——
 *       注意 z 的映射名不是顺序的 {@code method_10265}，按映射表取。</li>
 *   <li><b>没有实现的两个私有成员</b>：上游还有 {@code private static final boolean DEBUG}、
 *       {@code private static final Logger LOGGER} 与 {@code private static double getDistanceSq(ChunkPos, Vec3)}。
 *       它们都是 {@code private}，模组按名引用不到；而 {@code DEBUG}/{@code LOGGER} 只在 {@code getTicketManager}
 *       里打一行 debug 日志、{@code getDistanceSq} 在上游给定的调用链里没有被 {@link #hasBlockWaterTicket} 使用。
 *       补上它们只会得到「已定义、仓内无人消费、模组也引用不到」的死字段，所以这里<b>有意不写</b>，
 *       与仓库「已定义但无人消费是缺陷」的口径一致。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class FarmlandWaterManager {

    private static final Map<class_4538, Map<class_1923, ChunkTicketManager<class_243>>> customWaterHandler =
            new HashMap<>();

    public static <T extends SimpleTicket<class_243>> T addCustomTicket(
            class_1937 level, T ticket, class_1923 master, class_1923... additional) {
        ChunkTicketManager<class_243> masterManager = getTicketManager(master, level);
        ITicketManager<class_243>[] dummyManagers = new ITicketManager[additional.length];
        for (int index = 0; index < additional.length; index++) {
            dummyManagers[index] = getTicketManager(additional[index], level);
        }
        ticket.setManager(masterManager, dummyManagers);
        ticket.validate();
        return ticket;
    }

    public static AABBTicket addAABBTicket(class_1937 level, class_238 ball) {
        AABBTicket ticket = new AABBTicket(ball);
        java.util.List<class_1923> chunks = chunksCovering(ball);
        class_1923 first = chunks.remove(0);
        return addCustomTicket(level, ticket, first, chunks.toArray(new class_1923[0]));
    }

    /**
     * 一只 AABB 覆盖到的**区块**列表（按 x 再 z 顺序，首个元素是主管理者）。
     *
     * <p><b>两个坐标都要换算</b>：AABB 给的是**方块坐标**，区块坐标是 {@code floor(方块坐标) >> 4}。
     * 此前这里直接把方块坐标当区块坐标用（缺 {@code >>4}），而且第二维取的是 {@code minY}
     * （{@code field_1322}）而不是 {@code minZ}（{@code field_1324}）——后果是「农田保湿范围全错」：
     * 一个 15 格见方的水池会被当成 15×15 个**区块**去申请票证，Z 方向还落在 Y 值上。
     *
     * <p>取 {@code floor} 而不是直接截断：小数为负时截断向零取整，会把 {@code -0.5} 算成区块 0
     * （真实区块是 -1）。上游同样用 {@code Mth.floor}。
     */
    static java.util.List<class_1923> chunksCovering(class_238 ball) {
        int minChunkX = chunkCoordinate(ball.field_1323);
        int minChunkZ = chunkCoordinate(ball.field_1324);
        int maxChunkX = chunkCoordinate(ball.field_1320);
        int maxChunkZ = chunkCoordinate(ball.field_1325);
        java.util.List<class_1923> chunks = new java.util.ArrayList<>();
        for (int x = minChunkX; x <= maxChunkX; x++) {
            for (int z = minChunkZ; z <= maxChunkZ; z++) {
                chunks.add(new class_1923(x, z));
            }
        }
        if (chunks.isEmpty()) {
            throw new IllegalStateException("AABB 一个区块都没覆盖到（min>max？）：" + ball);
        }
        return chunks;
    }

    /** 方块坐标 → 区块坐标：{@code floor(v) >> 4}（负数按 floor 取整，不向零截断）。 */
    static int chunkCoordinate(double blockCoordinate) {
        return (int) Math.floor(blockCoordinate) >> 4;
    }

    public static boolean hasBlockWaterTicket(class_4538 level, class_2338 pos) {
        // getTicketManager 走 computeIfAbsent，**不会返回 null**，所以这里没有 null 守卫：
        // 上游那条 `if (manager == null) return false;` 在它的实现下是防御性的，在我们的实现下是死分支。
        ChunkTicketManager<class_243> manager = getTicketManager(
                new class_1923(pos.method_10263() >> 4, pos.method_10260() >> 4), level);
        class_243 point = new class_243(
                pos.method_10263() + 0.5D, pos.method_10264() + 0.5D, pos.method_10260() + 0.5D);
        Collection<SimpleTicket<class_243>> tickets = manager.getTickets();
        for (SimpleTicket<class_243> ticket : tickets) {
            if (ticket.matches(point)) {
                return true;
            }
        }
        return false;
    }

    static void removeTickets(class_2818 chunk) {
        Map<class_1923, ChunkTicketManager<class_243>> map = customWaterHandler.get(chunk.method_12200());
        if (map != null) {
            map.remove(chunk.method_12004());
        }
    }

    private static ChunkTicketManager<class_243> getTicketManager(class_1923 pos, class_4538 level) {
        return customWaterHandler
                .computeIfAbsent(level, key -> new HashMap<>())
                .computeIfAbsent(pos, ChunkTicketManager::new);
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public FarmlandWaterManager() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.FarmlandWaterManager#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
