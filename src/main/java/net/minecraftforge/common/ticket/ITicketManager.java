package net.minecraftforge.common.ticket;

/**
 * 票据管理器（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ticket.ITicketManager}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c 'net/minecraftforge/common/ticket/ITicketManager'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：两个抽象成员，<b>全部声明</b>，没有需要抛异常的默认实现。
 * 这是 {@code ITicketGetter} 的父接口，也是 {@code SimpleTicket} 用来「把自己登记到谁那里」的类型。
 * 9 条版本线上成员名集合一致（{@code ALL_LINES_SAME}），所以一份源码在每条线上都成立。
 */
public interface ITicketManager<T> {

    void add(SimpleTicket<T> ticket);

    void remove(SimpleTicket<T> ticket);
}
