package net.neoforged.bus.api;

/**
 * NeoForge 事件基类（{@code net.neoforged.bus.api.Event}）。
 *
 * <p><b>版本线</b>：{@code net.neoforged} 是 <b>1.21.1 线</b>的包名，<b>1.20.1 线不存在这个命名空间</b>——1.20.1 的 NeoForge 是 Forge 的软分叉，包名仍是 {@code net.minecraftforge}。真实源码树复算：{@code NeoForge@1.20.1} 826 个 java 里 {@code net/neoforged} 0 个、{@code FancyModLoader@1.20.1} 173 个里 0 个；对照 1.21.1 线同一仓库 1311/221 个全在该包下。判定与原文见 {@code tools/classgate/shims/neoforged/DECISIONS.tsv} 与同目录 {@code README.md}。
 *
 * <p>NeoForge 把 bus 从 {@code net.minecraftforge.eventbus} 搬到 {@code net.neoforged.bus}，语义相同。
 * 已实现：{@link #getResult()}、{@link #setResult(Result)}、{@link #hasResult()}、
 * {@link #isCancelable()}、{@link #isCanceled()}、{@link #setCanceled(boolean)}；
 * 未实现：{@link #setPhase(EventPriority)}（我们没有阶段机，抛而不是假装成功）。
 */
public class Event {

    /** 事件结果；与上游同名同序。 */
    public enum Result {
        /** 否决。 */
        DENY,
        /** 默认。 */
        DEFAULT,
        /** 允许。 */
        ALLOW
    }

    private final boolean cancelable;
    private boolean canceled;
    private Result result = Result.DEFAULT;

    public Event() {
        this(false);
    }

    public Event(boolean cancelable) {
        this.cancelable = cancelable;
    }

    public Result getResult() {
        return result;
    }

    public void setResult(Result value) {
        if (!cancelable) {
            throw new UnsupportedOperationException(
                    "不可取消的事件不能设置结果，这是 NeoForge 1.20.1 的语义: " + getClass().getName());
        }
        this.result = value;
    }

    public boolean hasResult() {
        return result != Result.DEFAULT;
    }

    public boolean isCancelable() {
        return cancelable;
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean value) {
        if (!cancelable && value) {
            throw new UnsupportedOperationException(
                    "不可取消的事件不能被取消，这是 NeoForge 1.20.1 的语义: " + getClass().getName());
        }
        this.canceled = value;
    }

    public void setPhase(EventPriority priority) {
        throw new UnsupportedOperationException(
                "本加载器尚未实现 NeoForge 事件阶段机（setPhase），不接受该调用: " + priority);
    }
}
