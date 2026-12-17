package net.minecraftforge.eventbus.api;

/**
 * 泛型事件基类（对标 eventbus 6.0.5 的 {@code GenericEvent<T>}，{@code javap -p} 原文：
 * {@code public class GenericEvent<T> extends Event implements IGenericEvent<T>}，两个构造器
 * {@code GenericEvent()} 与 {@code protected GenericEvent(Class<T>)}，{@code getGenericType()}）。
 *
 * <p>为什么要有它：{@code IEventBus#addGenericListener} 的形参类型里带着它，模组字节码会直接引用这个类；
 * 缺它等于把整族泛型监听器挡在链接期之外。
 *
 * <p><b>与模组的优先级</b>：本类是我们<b>主路径上的实现</b>——我们自己的宿主代码会直接调用它；
 * 模组若自带同名类，那一份仍可覆盖（一个名字一个定义者），但本类不是兜底。
 */
public class GenericEvent<T> extends Event implements IGenericEvent<T> {

    private Class<T> type;

    public GenericEvent() {}

    protected GenericEvent(Class<T> type) {
        this.type = type;
    }

    /** 泛型实参的类型（上游返回 {@code java.lang.reflect.Type}）。 */
    @Override
    public java.lang.reflect.Type getGenericType() {
        return type;
    }
}
