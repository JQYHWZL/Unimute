package net.minecraftforge.common.ticket;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.class_1923;

/**
 * 一个区块位置上的票据集合（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.common.ticket.ChunkTicketManager}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…ChunkTicketManager'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>成员面按上游字节对齐：{@code private final Set<SimpleTicket<T>> tickets}、
 *       {@code public final ChunkPos pos}、构造器 {@code (ChunkPos)}、{@code add}/{@code remove}/{@code getTickets}。
 *       <b>全部实现</b>，没有抛异常的成员。</li>
 *   <li>用 {@code LinkedHashSet}：上游是 {@code Set}，而 {@code getTickets()} 是<b>直接返回内部集合</b>的引用
 *       （上游字节里没有 {@code copyOf}/{@code unmodifiable} 调用）。用有序集合只是让「同一输入两次输出一致」
 *       这件事与仓库的确定性规则同向，不改变语义。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ChunkTicketManager<T> implements ITicketGetter<T> {

    private final Set<SimpleTicket<T>> tickets = new LinkedHashSet<>();

    public final class_1923 pos;

    public ChunkTicketManager(class_1923 pos) {
        this.pos = pos;
    }

    @Override
    public void add(SimpleTicket<T> ticket) {
        this.tickets.add(ticket);
    }

    @Override
    public void remove(SimpleTicket<T> ticket) {
        this.tickets.remove(ticket);
    }

    @Override
    public Collection<SimpleTicket<T>> getTickets() {
        return this.tickets;
    }
}
