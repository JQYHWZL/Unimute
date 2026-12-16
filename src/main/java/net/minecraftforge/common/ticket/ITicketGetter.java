package net.minecraftforge.common.ticket;

import java.util.Collection;

/**
 * 可读出票据集合的票据管理器
 * （对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ticket.ITicketGetter}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…ITicketGetter'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：一个抽象成员 {@link #getTickets()}，<b>全部声明</b>。
 * {@link ChunkTicketManager} 是上游唯一的实现者。
 */
public interface ITicketGetter<T> extends ITicketManager<T> {

    Collection<SimpleTicket<T>> getTickets();
}
