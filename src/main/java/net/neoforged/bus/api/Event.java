package net.neoforged.bus.api;

import java.util.Objects;

/**
 * NeoForge 1.21.1 事件基类（{@code net.neoforged.bus} 8.0.x 的 {@code Event}）。
 *
 * <p>已实现的成员：
 * <ul>
 *   <li>{@link #isCancelable()}：按「是否实现 {@link ICancellableEvent}」回答（1.21.1 的语义，
 *       与 Forge 1.20.1 用 {@code @Cancelable} 注解回答不同）；</li>
 *   <li>{@link #isCanceled()} / {@link #setCanceled(boolean)}：取消状态；不可取消的事件上调用
 *       {@code setCanceled} 抛 {@link UnsupportedOperationException}；进入 {@code MONITOR} 阶段之后
 *       再改取消状态抛 {@link IllegalStateException}（上游 {@code seenPhase} 的同一条规则）；</li>
 *   <li>{@link #getPhase()} / {@link #setPhase(EventPriority)}：派发阶段，只许往后走。</li>
 * </ul>
 *
 * <p>未实现（上游有、此处无，按「宁可没有也不返回假值」处理）：{@code HasResult} 那一族的
 * {@code getResult()/setResult(...)}——它是按注解泛型参数提供的事件级结果；用到它的模组会得到
 * {@code NoSuchMethodError}，而不是一个编造的结果。
 */
public abstract class Event {

    private boolean canceled;
    private EventPriority phase;

    public Event() {
    }

    /** 1.21.1 语义：事件类 {@code implements ICancellableEvent} 即可取消。 */
    public boolean isCancelable() {
        return this instanceof ICancellableEvent;
    }

    public boolean isCanceled() {
        return isCancelable() && canceled;
    }

    public void setCanceled(boolean canceled) {
        if (!isCancelable()) {
            throw new UnsupportedOperationException("Attempted to set the cancelation state on "
                    + getClass().getCanonicalName() + " which is not cancelable!");
        }
        if (getPhase() == EventPriority.MONITOR) {
            throw new IllegalStateException(
                    "Attempted to call Event#setCanceled() after the MONITOR phase");
        }
        this.canceled = canceled;
    }

    /** 当前派发阶段；尚未进入派发时为 {@code null}。 */
    public EventPriority getPhase() {
        return phase;
    }

    public void setPhase(EventPriority priority) {
        Objects.requireNonNull(priority, "priority");
        if (this.phase != null && this.phase.ordinal() > priority.ordinal()) {
            throw new IllegalArgumentException("Tried to set phase to " + priority + ", which is before "
                    + this.phase);
        }
        this.phase = priority;
    }
}
