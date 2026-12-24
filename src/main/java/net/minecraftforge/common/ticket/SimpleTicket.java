package net.minecraftforge.common.ticket;

import com.google.common.base.Preconditions;
import java.util.function.Consumer;

/**
 * 票据：一块会被某个维度持续关注的空间请求
 * （对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.ticket.SimpleTicket}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…SimpleTicket'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li><b>全部实现</b>，没有抛异常的成员。{@code matches(T)} 是唯一的抽象成员，由子类给。</li>
 *   <li>{@code isValid} 的<b>初值是 {@code false}</b>（构造器字节码 {@code iconst_0; putfield isValid}），
 *       不是 {@code true}——票据必须先被 {@code validate()} 才算生效。</li>
 *   <li>{@link #setManager} 的前置校验照上游：{@code Preconditions.checkState(masterManager == null,
 *       "Ticket is already registered to a managing system")}。**重复登记是硬错误**，不静默换主。</li>
 *   <li>{@link #unload} 的语义照上游：只有当传进来的管理器**就是** master 时才真正卸下
 *       （逐个 {@code dummy.remove(this)}、{@code isValid = false}、返回 {@code true}），
 *       否则返回 {@code false} 且什么都不动。这条不对称是上游的行为，不是我们的取舍。</li>
 *   <li>{@link #validate()} / {@link #invalidate()} 都是「先判状态再动」：未生效才登记、已生效才注销。
 *       幂等性来自这里。</li>
 * </ul>
 */
public abstract class SimpleTicket<T> {

    private ITicketManager<T> masterManager;

    private ITicketManager<T>[] dummyManagers;

    protected boolean isValid = false;

    public SimpleTicket() {}

    public final void setManager(ITicketManager<T> master, ITicketManager<T>... dummy) {
        Preconditions.checkState(masterManager == null, "Ticket is already registered to a managing system");
        this.masterManager = master;
        this.dummyManagers = dummy;
    }

    public boolean isValid() {
        return isValid;
    }

    public void invalidate() {
        if (isValid()) {
            forEachManager(manager -> manager.remove(this));
        }
        this.isValid = false;
    }

    public boolean unload(ITicketManager<T> manager) {
        if (manager == this.masterManager) {
            for (ITicketManager<T> dummy : this.dummyManagers) {
                dummy.remove(this);
            }
            this.isValid = false;
            return true;
        }
        return false;
    }

    public void validate() {
        if (!isValid()) {
            forEachManager(manager -> manager.add(this));
        }
        this.isValid = true;
    }

    public abstract boolean matches(T value);

    protected final void forEachManager(Consumer<ITicketManager<T>> action) {
        action.accept(this.masterManager);
        for (ITicketManager<T> dummy : this.dummyManagers) {
            action.accept(dummy);
        }
    }

    protected final ITicketManager<T> getMasterManager() {
        return this.masterManager;
    }

    protected final ITicketManager<T>[] getDummyManagers() {
        return this.dummyManagers;
    }
}
