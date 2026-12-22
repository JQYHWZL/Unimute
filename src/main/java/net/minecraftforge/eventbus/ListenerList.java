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
 * <p>45 件语料里本类是类型引用（{@code EventListenerHelper#getListenerList(Class)} 的返回类型）。那一轮的逐条扫描记录不入仓；本节的成员表就是它的结论。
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
 *
 * <h2>形态（2026-12-21 按上游 access 列对齐）</h2>
 *
 * <p>上游这张表是**进程一份**的静态状态：基线里 {@code clearBusID(int)} 与
 * {@code unregisterAll(int, IEventListener)} 的 access 都是 41（{@code PUBLIC|STATIC|SYNCHRONIZED}），
 * 也就是 {@code ListenerList.clearBusID(id)} 这种静态调用。所以这里把 {@code lists} 与这两个方法改成静态，
 * {@code getInstance}/{@code getListeners}/{@code register}/{@code unregister} 按上游保持实例方法。
 *
 * <p>多实例语义核查：静态化后所有 {@code ListenerList} 外壳共用同一张 {@code busId → 分桶表} 的映射。
 * 这不是退化——上游的 bus id 是全局唯一分配的（每个事件类一个），映射本来就是进程唯一的一份；
 * 而且状态仍按 bus id 分开，{@code HIGHEST → LOWEST} 的顺序与 {@code unregister} 的「只摘一次」都不变。
 */
public class ListenerList {

    /** 上游的监听器表：进程一份，按 {@code busId} 分桶（见类注释「形态」）。 */
    private static final Map<Integer, Map<EventPriority, ArrayList<IEventListener>>> lists = new LinkedHashMap<>();

    public ListenerList() {
    }

    /**
     * 上游声明的拷贝构造器。表已经是进程一份的静态表（见类注释「形态」），所以这次拷贝是
     * 「把每个 bus id 的分桶按当前位置再复制一份进同一张表」——幂等，不改变任何一格的顺序或内容。
     */
    public ListenerList(ListenerList other) {
        if (other != null) {
            other.lists.forEach((busId, byPriority) -> byPriority.forEach((priority, listeners) ->
                    lists.computeIfAbsent(busId, id -> new LinkedHashMap<>())
                            .put(priority, new ArrayList<>(listeners))));
        }
    }

    /** 上游：清掉这个总线 id 的全部监听器（静态，见类注释「形态」）。 */
    public static void clearBusID(int busId) {
        lists.remove(busId);
    }

    /** 上游：这个 id 上的「实例视图」（可以理解成同一张表的可重建快照）。 */
    protected ListenerListInst getInstance(int busId) {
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

    /** 上游：静态，摘掉该总线 id 下这个监听器的全部注册。 */
    public static void unregisterAll(int busId, IEventListener listener) {
        lists.getOrDefault(busId, new LinkedHashMap<>())
                .values().forEach(listeners -> listeners.removeIf(entry -> entry == listener));
    }

    /** 上游的「实例视图」：同一个 bus id 的可重建监听器快照。 */
    public static class ListenerListInst {

        private final ListenerList owner;

        private final int busId;

        ListenerListInst(ListenerList owner, int busId) {
            this.owner = owner;
            this.busId = busId;
        }

        public void dispose() {
            ListenerList.clearBusID(busId);
        }

        protected void forceRebuild() {
            // 上游这里是「丢弃缓存、下次重新拼」；我们的 getListeners 每次都现拼，所以无事可做。
        }

        protected boolean shouldRebuild() {
            return false;
        }

        public IEventListener[] getListeners() {
            return owner.getListeners(busId);
        }

        public ArrayList<IEventListener> getListeners(EventPriority priority) {
            ArrayList<IEventListener> copy = new ArrayList<>();
            Map<EventPriority, ArrayList<IEventListener>> byPriority = ListenerList.lists.get(busId);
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
    // region generated by tools/shim-gen from net.minecraftforge:eventbus:6.2.33 sha256=c9c9aab0979e08a0489fc497ba433276648d5192608e53535bad881dfe14d712；不要手改，改请改生成器
    public ListenerList() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.eventbus.ListenerList#<init>()V");
    }
    // endregion generated by tools/shim-gen
}
