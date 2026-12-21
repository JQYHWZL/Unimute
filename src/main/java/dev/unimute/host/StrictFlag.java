package dev.unimute.host;

import java.util.List;

/**
 * {@code --strict} 的**唯一**判据：开关拼写与「这一次命令行有没有它」。
 *
 * <h2>为什么要有这一个类</h2>
 *
 * <p>这个开关此前有两处解析：入口 {@code UnimuteEntry.StrictMode.of} 用 {@code arguments.contains("--strict")}，
 * 宿主 {@code LoaderMain} 用参数循环里的 {@code STRICT_FLAG.equals(argument)}。两处对同一批参数给出同一个答案，
 * 但**拼写各写一份、判断各写一份**——任何一侧开始接受 {@code --strict=false} 之类的新写法，
 * 另一侧就会静默不认，而症状是「加了 strict 却没拒」，日志里两边都写着 strict=true。
 *
 * <p>所以拼写与判断都在这里：入口与宿主各自只做一件事——把参数列表交给 {@link #present(List)}。
 */
public final class StrictFlag {

    /** 开关原文。入口、宿主、自测都引用这一处。 */
    public static final String FLAG = "--strict";

    private StrictFlag() {
    }

    /**
     * 这一次命令行有没有 {@code --strict}。
     *
     * <p>**只认原样**：不接受 {@code --strict=…}、{@code -strict} 等变体——那是另一条需求，
     * 要加就在这一处加，别在某个调用点先宽起来。
     */
    public static boolean present(List<String> arguments) {
        return arguments != null && arguments.contains(FLAG);
    }
}
