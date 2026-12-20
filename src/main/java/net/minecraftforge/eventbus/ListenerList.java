package net.minecraftforge.eventbus;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.eventbus.ListenerList}：按「总线 id」分桶的监听器表。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是类型引用（{@code EventListenerHelper#getListenerList(Class)} 的返回类型）；证据在
 * {@code handoffs/UNIM-279/gap-ledger.tsv} 的 forge 段。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M ListenerList()  M ListenerList(ListenerList)  M clearBusID(int)
 * M getInstance(int)ListenerListInst  M getListeners(int)IEventListener[]
 * M register(int, EventBus, EventPriority, IEventListener)  M register(int, EventPriority, IEventListener)
 * M unregister(int, IEventListener)  M unregisterAll(int, IEventListener)
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。语义按上游：同一总线 id 的监听器按 {@link EventPriority} 分桶保存，
 * {@code getListeners(id)} 按优先级顺序拼成一维数组（{@code HIGHEST → LOWEST}，与上游的派发顺序一致）；
 * {@code unregister} 只摘掉一次，{@code unregisterAll} 摘掉该 id 下的全部。
 *
 * <p><b>没实现</b>：无（本类是纯数据，不碰事件派发）。
 */
public class ListenerList {

    private final Map<Integer, Map<EventPriority, ArrayList<IEventListener>>> lists = new LinkedHashMap<>();

    public ListenerList() {
    }

    public ListenerList(ListenerList other) {
        if (other != null) {
            other.lists.forEach((busId, byPriority) -> byPriority.forEach((priority, listeners) ->
                    this.lists.computeIfAbsent(busId, id -> new LinkedHashMap<>())
                            .put(priority, new ArrayList<>(listeners))));
        }
    }

    public void clearBusID(int busId) {
        lists.remove(busId);
    }

    /** 上游：这个 id 上的「实例视图」（可以理解成同一张表的可重建快照）。 */
    public ListenerListInst getInstance(int busId) {
        return new ListenerListInst(this, busId);
    }

    /** 上游语义：按优先级从高到低拼一维数组；没有监听器时返回空数组（上游同样如此）。 */
    public IEventListener[] getListeners(int busId) {
        ArrayList<IEventListener> flat = new ArrayList<>();
        Map<EventPriority, ArrayList<IEventListener>> byPriority = lists.get(busId);
        if (byPriority != null) {
            for (EventPriority priority : EventPriority.values()) {
                ArrayList<IEventListener> listeners = byPriority.get(priority);
                if (listeners != null) {
                    flat.addAll(listeners);
                }
            }
        }
        return flat.toArray(new IEventListener[0]);
    }

    public void register(int busId, EventBus bus, EventPriority priority, IEventListener listener) {
        register(busId, priority, listener);
    }

    public void register(int busId, EventPriority priority, IEventListener listener) {
        if (priority == null || listener == null) {
            throw new IllegalArgumentException("注册监听器必须给出优先级与监听器本身：缺一件就无法派发");
        }
        lists.computeIfAbsent(busId, id -> new LinkedHashMap<>())
                .computeIfAbsent(priority, key -> new ArrayList<>()).add(listener);
    }

    public void unregister(int busId, IEventListener listener) {
        Map<EventPriority, ArrayList<IEventListener>> byPriority = lists.getOrDefault(busId, new LinkedHashMap<>());
        for (ArrayList<IEventListener> listeners : byPriority.values()) {
            if (listeners.remove(listener)) {
                return;
            }
        }
    }

    public void unregisterAll(int busId, IEventListener listener) {
        lists.getOrDefault(busId, new LinkedHashMap<>())
                .values().forEach(listeners -> listeners.removeIf(entry -> entry == listener));
    }

    /** 上游的「实例视图」：同一个 bus id 的可重建监听器快照。 */
    public static final class ListenerListInst {

        private final ListenerList owner;

        private final int busId;

        ListenerListInst(ListenerList owner, int busId) {
            this.owner = owner;
            this.busId = busId;
        }

        public void dispose() {
            owner.clearBusID(busId);
        }

        public void forceRebuild() {
            // 上游这里是「丢弃缓存、下次重新拼」；我们的 getListeners 每次都现拼，所以无事可做。
        }

        public boolean shouldRebuild() {
            return false;
        }

        public IEventListener[] getListeners() {
            return owner.getListeners(busId);
        }

        public ArrayList<IEventListener> getListeners(EventPriority priority) {
            ArrayList<IEventListener> copy = new ArrayList<>();
            Map<EventPriority, ArrayList<IEventListener>> byPriority = owner.lists.get(busId);
            if (byPriority != null && byPriority.get(priority) != null) {
                copy.addAll(byPriority.get(priority));
            }
            return copy;
        }

        public void register(EventPriority priority, IEventListener listener) {
            owner.register(busId, priority, listener);
        }

        public void unregister(IEventListener listener) {
            owner.unregister(busId, listener);
        }
    }
}
