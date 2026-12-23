package net.minecraftforge.eventbus.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraftforge.eventbus.ListenerList;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.eventbus.api.EventListenerHelper}：
 * 「按事件类取它自己的监听器表 / 判它是否可取消」的静态助手。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M EventListenerHelper()  M getListenerList(Class)ListenerList  M isCancelable(Class)Z
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。{@code getListenerList} 按事件类**同实例**返回一张表（上游同样按类缓存，
 * 每个事件类一张）；{@code isCancelable} 读该类上的 {@link Cancelable} 注解——这与上游一致
 * （上游也是读注解，而不是读基类的某个字段）。
 *
 * <p><b>没实现</b>：无。
 */
public class EventListenerHelper {

    private static final Map<Class<?>, ListenerList> LISTS = new ConcurrentHashMap<>();

    /**
     * 上游的这两个方法是静态助手（基线 access=9）：模组写的是
     * {@code EventListenerHelper.getListenerList(SomeEvent.class)}，不是先 new 一个助手。
     */
    public static ListenerList getListenerList(Class<?> eventClass) {
        if (eventClass == null) {
            throw new IllegalArgumentException("事件类不得为空：没有类就无从取它自己的监听器表");
        }
        return LISTS.computeIfAbsent(eventClass, key -> new ListenerList());
    }

    /** 上游语义：类上有 {@code @Cancelable} 才可取消（继承来的注解同样算）。 */
    public static boolean isCancelable(Class<?> eventClass) {
        if (eventClass == null) {
            throw new IllegalArgumentException("事件类不得为空：空类的「可取消」不是 false，是没问对对象");
        }
        return eventClass.isAnnotationPresent(Cancelable.class);
    }
}
