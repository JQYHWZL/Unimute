package net.minecraftforge.fml.loading.progress;

import com.google.common.base.Ascii;
import com.google.common.base.CharMatcher;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 上游 fmlloader 47.4.28 的 {@code StartupNotificationManager}：启动画面上的进度条与滚动消息。
 * 进度条在 {@code progressMeters} 栈上，消息按类型分桶并保留最近若干条。
 */
public class StartupNotificationManager {

    private static volatile EnumMap<Message.MessageType, List<Message>> messages =
            new EnumMap<>(Message.MessageType.class);
    private static final Deque<ProgressMeter> progressMeters = new ArrayDeque<>();

    public static List<ProgressMeter> getCurrentProgress() {
        synchronized (progressMeters) {
            return progressMeters.stream().toList();
        }
    }

    public static ProgressMeter prependProgressBar(String barName, int count) {
        ProgressMeter pm = new ProgressMeter(barName, count, 0, new Message(barName, Message.MessageType.ML));
        synchronized (progressMeters) {
            progressMeters.addLast(pm);
        }
        return pm;
    }

    public static ProgressMeter addProgressBar(String barName, int count) {
        ProgressMeter pm = new ProgressMeter(barName, count, 0, new Message(barName, Message.MessageType.ML));
        synchronized (progressMeters) {
            progressMeters.push(pm);
        }
        return pm;
    }

    public static void popBar(ProgressMeter progressMeter) {
        synchronized (progressMeters) {
            progressMeters.remove(progressMeter);
        }
    }

    public static List<AgeMessage> getMessages() {
        long ts = System.nanoTime();
        return messages.values().stream()
                .flatMap(Collection::stream)
                .sorted(Comparator.comparingLong(Message::timestamp).thenComparing(Message::getText).reversed())
                .map(m -> new AgeMessage((int) ((ts - m.timestamp()) / 1000000L), m))
                .limit(2L)
                .toList();
    }

    private static synchronized void addMessage(Message.MessageType type, String message, int maxSize) {
        EnumMap<Message.MessageType, List<Message>> newMessages = new EnumMap<>(messages);
        newMessages.compute(type, (key, existingList) -> {
            ArrayList<Message> newList = new ArrayList<>();
            if (existingList != null) {
                if (maxSize < 0) {
                    newList.addAll(existingList);
                } else {
                    newList.addAll(existingList.subList(0, Math.min(existingList.size(), maxSize)));
                }
            }
            newList.add(new Message(message, type));
            return newList;
        });
        messages = newMessages;
    }

    public static void addModMessage(String message) {
        String safeMessage = Ascii.truncate(CharMatcher.ascii().retainFrom(message), 80, "~");
        addMessage(Message.MessageType.MOD, safeMessage, 20);
    }

    public static Optional<Consumer<String>> modLoaderConsumer() {
        return Optional.of(s -> addMessage(Message.MessageType.ML, s, -1));
    }

    public static Optional<Consumer<String>> locatorConsumer() {
        return Optional.of(s -> addMessage(Message.MessageType.LOC, s, -1));
    }

    public static Optional<Consumer<String>> mcLoaderConsumer() {
        return Optional.of(s -> addMessage(Message.MessageType.MC, s, -1));
    }

    public record AgeMessage(int age, Message message) {
    }
}
