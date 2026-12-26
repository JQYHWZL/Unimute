package net.neoforged.bus.api;

/**
 * 可取消事件的标记接口（NeoForge 1.21.1 {@code net.neoforged.bus.api.ICancellableEvent}）。
 *
 * <p>NeoForge 自 1.21 起把「可取消」从注解改成了接口：事件类 {@code implements ICancellableEvent}，
 * 取消状态存放在基类 {@link Event} 上，{@link Event} 提供这两个成员的具体实现。
 *
 * <p>为什么接口里要再声明一次：模组字节码里是 {@code invokeinterface ICancellableEvent.isCanceled()}，
 * 接口上不声明这个方法，链接期就是 {@code NoSuchMethodError}。
 */
public interface ICancellableEvent {

    void setCanceled(boolean canceled);

    boolean isCanceled();
}
