package net.minecraftforge.eventbus.internal;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * eventbus 6.2.33 的并发缓存（对标 {@code net.minecraftforge.eventbus.internal.CacheConcurrent}，
 * 成员按 {@code javap -p -c} 逐条对齐）。
 *
 * <p>上游是 {@code record CacheConcurrent<K, V>(ConcurrentHashMap<K, V> map, Object lock)
 * implements Cache}，另有一个无参包内构造器：建一张容量 32 的表的锁对象。
 * {@code get} 直接查表；{@code computeIfAbsent} 先在无锁路径查一次，未命中再在 {@code lock} 上二次检查并
 * 写入（上游是双重检查，这里照抄，语义逐条对上）。
 *
 * <p><b>实现了</b>：{@code get}、{@code computeIfAbsent}（含双重检查）。
 * <b>没实现</b>：无。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
record CacheConcurrent<K, V>(ConcurrentHashMap<K, V> map, Object lock) implements Cache {

    CacheConcurrent() {
        this(new ConcurrentHashMap<>(32), new Object());
    }

    @Override
    public Object get(Object key) {
        return map.get(key);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object computeIfAbsent(Object key, Function intermediate, Function factory) {
        Object value = map.get(key);
        if (value != null) {
            return value;
        }
        Object inter = intermediate.apply(key);
        synchronized (lock) {
            value = map.get(key);
            if (value == null) {
                value = factory.apply(inter);
                map.put((K) key, (V) value);
            }
            return value;
        }
    }
}
