package dev.unimute.host.patch;

import com.google.common.collect.MapMaker;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 接口 {@code default} 方法用的每实例状态槽。
 *
 * <p>上游把这类状态放在补丁后的原版类字段上（例如 {@code Entity.persistentData}、
 * {@code KeyMapping.keyConflictContext}）。本宿主不做成员注入，原版字节里没有那些字段，
 * 所以状态按<b>实例身份</b>（弱键）挂在这里：同一个实例永远读回自己写的那份，实例被 GC 后自动回收。
 *
 * <p><b>为什么用身份弱表而不是 {@code WeakHashMap}</b>：{@code Entity} 覆写了
 * {@code equals}/{@code hashCode}（按实体 id），按 {@code equals} 分桶会让同 id 的两份实例串状态。
 * {@link MapMaker#weakKeys()} 用 {@code ==} 比较键，与 {@link CapabilityMemberState} 同一形态。
 */
public final class ForgeInterfaceState {

    /** 实例 → (槽名 → 值)。槽名由各接口写成常量字符串，避免跨接口串用。 */
    private static final Map<Object, Map<String, Object>> STATE =
            Collections.synchronizedMap(new MapMaker().weakKeys().makeMap());

    private static final Map<Class<?>, Map<String, Field>> FIELDS = new ConcurrentHashMap<>();

    private static final Map<Class<?>, Map<String, Method>> METHODS = new ConcurrentHashMap<>();

    private ForgeInterfaceState() {}

    private static Map<String, Object> slots(Object owner, boolean create) {
        if (create) {
            return STATE.computeIfAbsent(owner, ignored -> new ConcurrentHashMap<>());
        }
        return STATE.get(owner);
    }

    /** 读一个槽；没有写过时给 {@code fallback}（上游字段的构造期初值）。 */
    @SuppressWarnings("unchecked")
    public static <T> T get(Object owner, String slot, T fallback) {
        Map<String, Object> map = slots(owner, false);
        Object value = map == null ? null : map.get(slot);
        return value == null ? fallback : (T) value;
    }

    public static boolean getBoolean(Object owner, String slot, boolean fallback) {
        return get(owner, slot, Boolean.valueOf(fallback));
    }

    public static double getDouble(Object owner, String slot, double fallback) {
        return get(owner, slot, Double.valueOf(fallback));
    }

    public static float getFloat(Object owner, String slot, float fallback) {
        return get(owner, slot, Float.valueOf(fallback));
    }

    /** 写一个槽。 */
    public static void set(Object owner, String slot, Object value) {
        slots(owner, true).put(slot, value);
    }

    /** 读不到就建一份并记住（{@code getPersistentData} 这类懒建字段的语义）。 */
    public static <T> T computeIfAbsent(Object owner, String slot, Supplier<T> factory) {
        Map<String, Object> map = slots(owner, true);
        Object value = map.get(slot);
        if (value == null) {
            value = factory.get();
            map.put(slot, value);
        }
        @SuppressWarnings("unchecked")
        T typed = (T) value;
        return typed;
    }

    /**
     * 读一个私有字段（上游补丁加在原版类上的字段，本宿主没有字节改动时仍能读到它现有的那份）。
     *
     * <p>反射直接失败必须响亮：静默回落成默认值等于替调用方编一个它没拿到的答案。
     */
    public static Object fieldValue(Object owner, String fieldName) {
        Field field = FIELDS
                .computeIfAbsent(owner.getClass(), ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(fieldName, name -> findField(owner.getClass(), name));
        try {
            return field.get(owner);
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(
                    "ForgeInterfaceState: 读不到 " + owner.getClass().getName() + "#" + fieldName, failed);
        }
    }

    /**
     * 调用一个无参方法（上游把某些实现放在 {@code protected} 成员上，本宿主不做访问放宽时用它）。
     *
     * <p>找不到方法或调用抛错一律响亮：返回 null 会被调用方当成「返回了 null」。
     */
    public static Object callMethod(Object owner, String methodName) {
        Method method = METHODS
                .computeIfAbsent(owner.getClass(), ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(methodName, name -> findMethod(owner.getClass(), name));
        try {
            return method.invoke(owner);
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(
                    "ForgeInterfaceState: 调不到 " + owner.getClass().getName() + "#" + methodName, failed);
        } catch (InvocationTargetException failed) {
            throw new IllegalStateException(
                    "ForgeInterfaceState: " + owner.getClass().getName() + "#" + methodName + " 抛出",
                    failed.getCause());
        }
    }

    private static Method findMethod(Class<?> type, String methodName) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method candidate : current.getDeclaredMethods()) {
                if (candidate.getName().equals(methodName) && candidate.getParameterCount() == 0) {
                    candidate.setAccessible(true);
                    return candidate;
                }
            }
        }
        throw new IllegalStateException(
                "ForgeInterfaceState: " + type.getName() + " 的类链上没有无参方法 " + methodName);
    }

    private static Field findField(Class<?> type, String fieldName) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Field candidate : current.getDeclaredFields()) {
                if (candidate.getName().equals(fieldName)) {
                    candidate.setAccessible(true);
                    return candidate;
                }
            }
        }
        throw new IllegalStateException(
                "ForgeInterfaceState: " + type.getName() + " 的类链上没有字段 " + fieldName);
    }
}
