package dev.unimute.host;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 崩溃行 {@code source=} 的唯一判据：**看崩在哪个包，不看异常的类型**（审④ R4-A5）。
 *
 * <p>缺陷原形：入口的 {@code source=} 由码决定——{@code CrashDiagnostic.CODE} 一律写 {@code boot}，
 * 于是崩在 {@code dev.unimute.host.**} 里的一个 NPE 被记成「引导链崩了」。而真正抛出它的那一帧
 * （{@code Throwable#getStackTrace()[0]}）在入口手里一直都有：{@code CrashDiagnostic#of} 就是拿它做的首帧。
 * 归属的判据只有「崩在哪」，不是「异常叫什么」。
 *
 * <p>三个值各有排查入口，与 {@code BootJudgement.layerOf} 的词表一致：
 * {@code game-main}（游戏自己的代码）、{@code boot}（我们自己的引导链）、{@code host-loader}（宿主装配）。
 *
 * <p>取**根因**的首帧，而不是外层包装的首帧：{@code InvocationTargetException} 这一层是我们自己的反射
 * 执行器构造的，它自己的首帧永远是 {@code dev.unimute.host.*}——拿它判等于把所有游戏崩溃都认成我们的。
 * 这一点与 {@link HostBlame} 同一条理由，两处不各写一份判据：这里只多做一件事——按包把「我们的」
 * 再分成引导链与宿主装配。
 */
public final class CrashSource {

    /** 游戏主类一侧：崩在游戏自己的代码里（含它依赖的第三方库）。 */
    public static final String GAME_MAIN = "game-main";
    /** 我们自己的引导链：{@code dev.unimute.boot.**}。 */
    public static final String BOOT = "boot";
    /** 我们的宿主装配：{@code dev.unimute} 下除引导链之外的包，以及我们提供的上游前缀垫片。 */
    public static final String HOST_LOADER = "host-loader";

    private static final String BOOT_PACKAGE = "dev.unimute.boot.";

    private CrashSource() {}

    /**
     * 这条崩溃崩在哪一层。
     *
     * @param thrown 逃到进程边界的那条异常（可以为外层包装，本方法自己走到根因）
     * @return {@link #GAME_MAIN} / {@link #BOOT} / {@link #HOST_LOADER} 之一；没有帧可读时给 {@link #HOST_LOADER}
     *         ——「算不出来」按我们自己的装配算，不许因为读不出帧就把锅推给游戏（规则 3：证据不足归加载器）
     */
    public static String of(Throwable thrown) {
        StackTraceElement[] frames = rootCause(thrown).getStackTrace();
        if (frames.length == 0) {
            return HOST_LOADER;
        }
        return of(frames[0].getClassName());
    }

    /**
     * 同上，只按抛出点的类名判——{@code CrashDiagnostic} 的首帧就是这种形态，两边同一份判据。
     *
     * @param throwingClass 真正抛出它的那个类（内部名或点分名都行）
     */
    public static String of(String throwingClass) {
        String name = throwingClass.replace('/', '.');
        if (name.startsWith(BOOT_PACKAGE)) {
            return BOOT;
        }
        if (name.startsWith("dev.unimute.")) {
            return HOST_LOADER;
        }
        if (HostBlame.OUR_PACKAGES.stream().anyMatch(name::startsWith)) {
            // 上游包名前缀下的类是**我们写的垫片**（唯一主导原则：上游 jar 不进运行期）。
            // 崩在这里是我们的实现，不是游戏的。
            return HOST_LOADER;
        }
        return GAME_MAIN;
    }

    /** 根因：{@code getCause()} 链的末端，带环检测（自重异常链是合法形态）。 */
    private static Throwable rootCause(Throwable thrown) {
        if (thrown == null) {
            return new IllegalStateException("没有异常可归因（null）");
        }
        Throwable current = thrown;
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<>());
        while (current.getCause() != null && walked.add(current)) {
            current = current.getCause();
        }
        return current;
    }
}
