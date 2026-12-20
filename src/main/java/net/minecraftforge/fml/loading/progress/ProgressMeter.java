package net.minecraftforge.fml.loading.progress;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.loading.progress.ProgressMeter}：
 * 加载界面上的一条进度（名字 + 步数 + 当前 + 标签）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（modernfix 推进加载进度）；形状按基线 MEMBER 行（10 个成员）。
 *
 * <p><b>实现了</b>：上表全部——步数/当前/标签都是真字段，{@link #increment()} 推进、
 * {@link #complete()} 把当前置为步数、{@link #progress()} 给出 0..1 的比例（步数为 0 时答 0，
 * 上游同样不会除零）。**线程安全**：所有读写都在本对象上同步（加载期由不同线程推进）。
 *
 * <p><b>没实现</b>：把进度画到早期窗口上——那属 L6 引导链的窗口实现，本层没有那个消费点。
 */
public class ProgressMeter {

    private final String name;

    private final int steps;

    private int current;

    private Message label;

    public ProgressMeter(String name, int steps, int current, Message label) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("进度条名字不得为空：空名在加载界面上无法被读懂");
        }
        if (steps < 0 || current < 0) {
            throw new IllegalArgumentException("步数与当前值不能为负：负值会让比例算反");
        }
        this.name = name;
        this.steps = steps;
        this.current = Math.min(current, steps);
        this.label = label;
    }

    public String name() {
        return name;
    }

    public int steps() {
        return steps;
    }

    public synchronized int current() {
        return current;
    }

    public synchronized Message label() {
        return label;
    }

    public synchronized void label(String text) {
        this.label = new Message(text, Message.MessageType.MC);
    }

    public synchronized void increment() {
        if (current < steps) {
            current++;
        }
    }

    public synchronized void setAbsolute(int value) {
        if (value < 0) {
            throw new IllegalArgumentException("当前值不能为负：" + value);
        }
        this.current = Math.min(value, steps);
    }

    public synchronized void complete() {
        this.current = steps;
    }

    /** 0..1 的比例；步数为 0 时答 0（不除零，上游同样如此）。 */
    public synchronized float progress() {
        return steps == 0 ? 0f : (float) current / (float) steps;
    }

    @Override
    public String toString() {
        return name + "[" + current + "/" + steps + "]";
    }
}
