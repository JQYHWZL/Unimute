package net.minecraftforge.fml;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraftforge.fml.loading.progress.ProgressMeter;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.StartupMessageManager}：启动期那几行文字与进度条
 * （早期窗口还没起来时先记账，起来后一次画出来）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/fml/StartupMessageManager.java}。行为是**两层账**：
 * 一条「模组消息」列表与一条「进度条」列表，各带一个消费者；消费者没装上时先记账、装上后回放。
 *
 * <p><b>实现了</b>：上表全部六个成员。语义按上游：
 * <ul>
 *   <li>{@link #addModMessage} 追加一行并通知消费者（没消费者就只记账）；</li>
 *   <li>{@link #addProgressBar}/{@link #prependProgressBar} 造一个 {@link ProgressMeter} 并放进队尾/队首；</li>
 *   <li>{@link #mcLoaderConsumer()}/{@link #modLoaderConsumer()} 在**没有消费者**时答
 *       {@link Optional#empty()}——那是「早期窗口还没起来」的真实状态，不是缺省值；</li>
 *   <li>装上消费者时**回放已有记录**（上游同样回放，否则窗口起来之前的话会消失）。</li>
 * </ul>
 *
 * <p><b>没实现</b>：把这两条账画到早期窗口上——那是 L6 引导链的窗口实现，本层没有消费点。
 */
public class StartupMessageManager {

    private static final List<String> MESSAGES = new ArrayList<>();

    private static final List<ProgressMeter> PROGRESS_BARS = new ArrayList<>();

    private static Consumer<String> messageConsumer;

    private static Consumer<ProgressMeter> progressConsumer;

    public StartupMessageManager() {
    }

    /** 上游：追加一行模组消息（消费者在场就立刻画）。 */
    public static void addModMessage(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("启动消息不得为空：空行在启动界面上等于什么都没说");
        }
        synchronized (MESSAGES) {
            MESSAGES.add(message);
        }
        Consumer<String> consumer = messageConsumer;
        if (consumer != null) {
            consumer.accept(message);
        }
    }

    /** 上游：在队尾加一个进度条。 */
    public static ProgressMeter addProgressBar(String name, int steps) {
        ProgressMeter meter = new ProgressMeter(name, steps, 0, null);
        synchronized (PROGRESS_BARS) {
            PROGRESS_BARS.add(meter);
        }
        Consumer<ProgressMeter> consumer = progressConsumer;
        if (consumer != null) {
            consumer.accept(meter);
        }
        return meter;
    }

    /** 上游：在队首插一个进度条（它在视觉上最先出现）。 */
    public static ProgressMeter prependProgressBar(String name, int steps) {
        ProgressMeter meter = new ProgressMeter(name, steps, 0, null);
        synchronized (PROGRESS_BARS) {
            PROGRESS_BARS.add(0, meter);
        }
        Consumer<ProgressMeter> consumer = progressConsumer;
        if (consumer != null) {
            consumer.accept(meter);
        }
        return meter;
    }

    /** 上游：当前已记录的消息（不可变快照；顺序即追加顺序）。 */
    public static List<String> modMessages() {
        synchronized (MESSAGES) {
            return List.copyOf(MESSAGES);
        }
    }

    /** 上游：当前已记录的进度条（不可变快照；队首在前）。 */
    public static List<ProgressMeter> progressBars() {
        synchronized (PROGRESS_BARS) {
            return List.copyOf(PROGRESS_BARS);
        }
    }

    /** 装上消息消费者，并**回放**已有的行（上游同样回放）。 */
    public static void mcLoaderConsumer(Consumer<String> consumer) {
        if (consumer == null) {
            throw new IllegalArgumentException("消费者不得为空：空消费者会让「装上了」与「没装上」长得一样");
        }
        messageConsumer = consumer;
        for (String message : modMessages()) {
            consumer.accept(message);
        }
    }

    /** 装上进度条消费者，并**回放**已有的进度条。 */
    public static void modLoaderConsumer(Consumer<ProgressMeter> consumer) {
        if (consumer == null) {
            throw new IllegalArgumentException("消费者不得为空：空消费者会让「装上了」与「没装上」长得一样");
        }
        progressConsumer = consumer;
        for (ProgressMeter meter : progressBars()) {
            consumer.accept(meter);
        }
    }

    /** 上游语义：没有消费者时答空——「早期窗口还没起来」是事实，不是缺省值。 */
    public static Optional<Consumer<String>> mcLoaderConsumer() {
        return Optional.ofNullable(messageConsumer);
    }

    /** 上游语义：同上。 */
    public static Optional<Consumer<ProgressMeter>> modLoaderConsumer() {
        return Optional.ofNullable(progressConsumer);
    }
}
