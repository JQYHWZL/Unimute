package dev.unimute.host;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Fabric 事件的派发：**反射读模组类上的事件静态字段，调那个事件对象的 {@code invoker()}**，
 * 由 fabric-api 自己去调它数组里的 listener。
 *
 * <p>为什么不自己调 listener：listener 注册进的是 fabric-api 的 {@code ArrayBackedEvent} 数组，
 * 派发语义（顺序、异常传播、包装）都在它的 {@code invoker()} 里。我们只负责「在该发火的时刻把那一个
 * 事件对象点着」，不重实现 {@code net/fabricmc/fabric/**}（用户口径：交集即两份定义）。
 *
 * <p>能走到这里的只有扫描器静态命名出来的订阅：{@code GETSTATIC <Holder>.<FIELD>} 已经告诉了我们
 * **哪一个类、哪一个字段**。字段读不到 / 没有 {@code invoker()} 都不许静默：各自产一行
 * {@link Outcome}，由调用方进台账。
 */
final class FabricEventDispatch {

    /** 一条待派发的订阅：在哪个类上读哪个字段，字段属于哪个事件容器。 */
    record Registration(String eventType, String modClass, String holderClass, String field) {}

    /** 派发结果：真的点着的、以及没点着的（每条带原因，不静默）。 */
    record Outcome(List<String> fired, List<String> skipped) {
        Outcome {
            fired = List.copyOf(fired);
            skipped = List.copyOf(skipped);
        }

        boolean firedAny() {
            return !fired.isEmpty();
        }
    }

    private FabricEventDispatch() {}

    /**
     * 把与 {@code eventKindKey} 对应的订阅全部点着。
     *
     * @param registrations 全部订阅（其它事件类型的会被跳过）
     * @param eventKindKey  规范化事件键，例如 {@code server_lifecycle:server_started}
     * @param classResolver 模组类名 → 已加载的 {@code Class}（由调用方给，通常是宿主的类加载器）
     */
    static Outcome fire(
            List<Registration> registrations, String eventKindKey, Function<String, Class<?>> classResolver) {
        List<String> fired = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        Map<String, Boolean> firedFields = new LinkedHashMap<>();
        for (Registration registration : registrations) {
            if (!registration.eventType().equals(eventKindKey)) {
                continue;
            }
            String key = registration.modClass() + "#" + registration.holderClass() + "." + registration.field();
            if (firedFields.containsKey(key)) {
                continue;
            }
            firedFields.put(key, Boolean.TRUE);
            String problem = fireOne(registration, classResolver);
            if (problem == null) {
                fired.add(key);
            } else {
                skipped.add(key + " reason=" + problem);
            }
        }
        return new Outcome(fired, skipped);
    }

    /** 点着一处；成功返回 {@code null}，否则返回人话原因（调用方原样进台账）。 */
    private static String fireOne(Registration registration, Function<String, Class<?>> classResolver) {
        Class<?> modClass;
        try {
            modClass = classResolver.apply(registration.modClass());
        } catch (RuntimeException unresolved) {
            return "模组类解析不了（" + registration.modClass() + "）：" + unresolved;
        }
        if (modClass == null) {
            return "模组类不在当前类加载器里（" + registration.modClass() + "）";
        }
        Object event;
        try {
            Field field = modClass.getDeclaredField(registration.field());
            field.setAccessible(true);
            event = field.get(null);
        } catch (NoSuchFieldException | IllegalAccessException unreadable) {
            return "事件字段读不到（" + registration.field() + "）：" + unreadable;
        } catch (RuntimeException broken) {
            return "事件字段读的时候抛了（" + registration.field() + "）：" + broken;
        }
        if (event == null) {
            return "事件字段是 null（" + registration.field() + "）";
        }
        Method invoker;
        try {
            invoker = event.getClass().getMethod("invoker");
        } catch (NoSuchMethodException absent) {
            return "事件对象没有 invoker()（" + event.getClass().getName() + "）";
        }
        try {
            invoker.invoke(event);
        } catch (IllegalAccessException blocked) {
            return "invoker() 调不动（" + blocked + "）";
        } catch (InvocationTargetException thrown) {
            return "listener 抛了（" + thrown.getCause() + "）";
        }
        return null;
    }
}
