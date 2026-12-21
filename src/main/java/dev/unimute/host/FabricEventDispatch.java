package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Fabric 事件的派发：**反射读事件容器上的静态字段，调那个事件对象的 {@code invoker()}**，
 * 由 fabric-api 自己去调它数组里的 listener。
 *
 * <p>为什么不自己调 listener：listener 注册进的是 fabric-api 的 {@code ArrayBackedEvent} 数组，
 * 派发语义（顺序、异常传播、包装）都在它的 {@code invoker()} 里。我们只负责「在该发火的时刻把那一个
 * 事件对象点着」，不重实现 {@code net/fabricmc/fabric/**}（用户口径：交集即两份定义）。
 *
 * <p>失败只有**一处消化**：每个失败点在 {@code fireOne} 里转成 {@link EventDispatchException}
 * （带码 + 主体 + 原文），由 {@link #fire} 那一个 catch 统一记记录表并跳过——一个坏事件对象不该拦住其余登记。
 */
final class FabricEventDispatch {

    /**
     * 一条待派发的订阅。**归属与容器是两个字段**：
     *
     * @param eventType   规范化事件键（{@code player:join} 这类）
     * @param modClass    写这段字节的模组类（二进制名）——**归属用它，报表按它记到模组头上**
     * @param holderClass 事件容器类（二进制名，例如 {@code net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents}）
     *                    ——派发时反射读它的静态字段；它属于 fabric-api，**不是**模组的
     * @param field       事件容器上的静态字段名
     */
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

    /** 一次派发失败：带码 + 主体 + 原文。只有 {@link #fire} 一处 catch 它。 */
    static final class EventDispatchException extends Exception {

        private static final long serialVersionUID = 1L;

        private final String code;
        private final String subject;
        private final String detail;

        EventDispatchException(String code, String subject, String detail, Throwable cause) {
            super(detail, cause);
            this.code = code;
            this.subject = subject;
            this.detail = detail;
        }

        String code() {
            return code;
        }

        String subject() {
            return subject;
        }

        String detail() {
            return detail;
        }
    }

    private static final String GAP_CODE = CapabilityGapCodes.Code.EVENT_UNMAPPED.code();

    private FabricEventDispatch() {}

    /**
     * 把与 {@code eventKindKey} 对应的订阅全部点着。
     *
     * @param registrations 全部订阅（其它事件类型的会被跳过）
     * @param eventKindKey  规范化事件键，例如 {@code player:join}
     * @param classResolver 事件容器类名 → 已加载的 {@code Class}
     */
    static Outcome fire(
            List<Registration> registrations, String eventKindKey, Function<String, Class<?>> classResolver) {
        List<String> fired = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (Registration registration : registrations) {
            if (!registration.eventType().equals(eventKindKey)) {
                continue;
            }
            String key = registration.modClass() + " -> " + registration.holderClass() + "." + registration.field();
            if (seen.containsKey(key)) {
                continue;
            }
            seen.put(key, Boolean.TRUE);
            try {
                fireOne(registration, classResolver);
                fired.add(key);
            } catch (EventDispatchException failed) {
                // 唯一一处消化：refuseDispatchFailure 记记录表，返回进 skipped 的一行。
                skipped.add(key + " reason=" + refuseDispatchFailure(failed));
            }
        }
        return new Outcome(fired, skipped);
    }

    /** 拒绝汇（名字以 refuse 开头是闸门认的「提出路」）：记一条记录表，返回人话原因。 */
    private static String refuseDispatchFailure(EventDispatchException failed) {
        HostBridge.recordGap(failed.code(), failed.subject(), failed.detail());
        return failed.detail();
    }

    /** 点着一处；任何失败都转成 {@link EventDispatchException}（原文保留，不吞）。 */
    private static void fireOne(Registration registration, Function<String, Class<?>> classResolver)
            throws EventDispatchException {
        Class<?> holderClass;
        try {
            holderClass = classResolver.apply(registration.holderClass());
        } catch (RuntimeException unresolved) {
            throw new EventDispatchException(
                    GAP_CODE, registration.holderClass(), "事件容器类解析不了：" + unresolved, unresolved);
        }
        if (holderClass == null) {
            throw new EventDispatchException(
                    GAP_CODE, registration.holderClass(), "事件容器类不在当前类加载器里", null);
        }
        Object event;
        try {
            Field field = holderClass.getDeclaredField(registration.field());
            field.setAccessible(true);
            event = field.get(null);
        } catch (NoSuchFieldException absent) {
            throw new EventDispatchException(
                    GAP_CODE, registration.holderClass() + "." + registration.field(), "事件字段不存在：" + absent, absent);
        } catch (IllegalAccessException blocked) {
            throw new EventDispatchException(
                    GAP_CODE, registration.holderClass() + "." + registration.field(), "事件字段读不到：" + blocked, blocked);
        }
        if (event == null) {
            throw new EventDispatchException(
                    GAP_CODE, registration.holderClass() + "." + registration.field(), "事件字段是 null", null);
        }
        Method invoker;
        try {
            invoker = event.getClass().getMethod("invoker");
        } catch (NoSuchMethodException absent) {
            throw new EventDispatchException(
                    GAP_CODE, event.getClass().getName(), "事件对象没有 invoker()", absent);
        }
        try {
            invoker.invoke(event);
        } catch (IllegalAccessException blocked) {
            throw new EventDispatchException(GAP_CODE, event.getClass().getName(), "invoker() 调不动：" + blocked, blocked);
        } catch (InvocationTargetException thrown) {
            throw new EventDispatchException(
                    GAP_CODE, event.getClass().getName(), "listener 抛了：" + thrown.getCause(), thrown);
        }
    }
}
