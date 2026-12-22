package dev.unimute.host;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.Set;

/**
 * 「异常链里有没有我们自己的帧」——归因只在这一处判。
 *
 * <p>为什么必须有它：模组的静态初始化器炸在<b>我们的垫片</b>上（{@code SHIM_MEMBER_UNIMPLEMENTED}）时，
 * 产出点只看见「模组的入口点抛了」，于是记成 {@code MOD_DEFECT}——最贵的一类误判，玩家会去找模组作者，
 * 而作者是对的。反向同理：真正写在模组里的缺陷不许被我们认领，否则报表把模组的事记成我们的债。
 *
 * <p>判据只有两条，且都只看<b>抛出的位置</b>：
 * <ol>
 *   <li>{@link #MARKERS} 里任一标记串出现在链上任一层的消息里（我们自己的垫片桩用的就是这种标记）；</li>
 *   <li>链上任一层的<b>最内层帧</b>（{@code getStackTrace()[0]}，也就是真正抛出它的那一行）落在
 *       {@link #OUR_PACKAGES} 里。</li>
 * </ol>
 *
 * <p><b>为什么用最内层帧，而不是「链里出现过我们的帧」</b>：整条调用链是我们起的——反射调用、执行器、
 * 类加载器全在 {@code dev.unimute.host} 里，任何一次模组失败都会「链里有我们的帧」。拿它判，等于把所有
 * 模组缺陷都认领成我们的债。真正说明问题的是<b>异常从哪里抛出</b>：抛在我们的垫片/宿主里 = 我们的问题，
 * 抛在模组类里 = 模组的问题。
 *
 * <p>链的走法包含 {@code getCause()} 与 {@code getSuppressed()}，并带环检测（自重异常链是合法形态）。
 * 只走 {@code getCause()} 会漏掉 {@link ExceptionInInitializerError} 这种「外层帧全在反射里」的形态。
 */
final class HostBlame {

    /**
     * 我们提供的包的根：宿主、垫片、以及上游包名前缀下的兼容面。
     *
     * <p>判据只有一份，在 {@link dev.unimute.failure.FailureDisposition#OUR_PACKAGES}：崩溃分层
     * （{@code source=} 与判决行 {@code subject=}）与这里的归属判定必须给出同一个答案。
     */
    static final java.util.List<String> OUR_PACKAGES = dev.unimute.failure.FailureDisposition.OUR_PACKAGES;

    /**
     * 我们自己在异常消息里留的标记串：命中即我方，不看帧。
     *
     * <p>两个码引用码表常量（{@code HostCodes}/{@code CapabilityGapCodes}），**不在这里重写一遍字面量**：
     * 同一个码串有两处定义，改一处就会漂移，而报表是按码聚合的。
     */
    static final java.util.List<String> MARKERS = java.util.List.of(
            dev.unimute.failure.HostCodes.SHIM_MEMBER_UNIMPLEMENTED,
            dev.unimute.failure.CapabilityGapCodes.Code.MOD_SHIM_MEMBER_ABSENT.code(),
            "capability=stub");

    private HostBlame() {}

    /**
     * 这条异常链是我们自己的问题吗？
     *
     * @return 非空表示「是我方」，值是一句可复述的证据（标记串，或抛出点 {@code 类.方法}）
     */
    static Optional<String> ourEvidence(Throwable thrown) {
        return Optional.ofNullable(thrown)
                .flatMap(present -> evidenceIn(present, Collections.newSetFromMap(new IdentityHashMap<>())));
    }

    private static Optional<String> evidenceIn(Throwable thrown, Set<Throwable> seen) {
        if (!seen.add(thrown)) {
            // 环：这条（或它的 cause 链）已经走过一遍，再走就是死循环，不是「查不到」。
            return Optional.empty();
        }
        // 标记串优先：它出现在链上任何一层的消息里都算我方，与帧落在哪里无关。
        // 用自己的环检测，不复用外层 seen（外层已经把 thrown 本身记进去了）。
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable level = thrown; level != null && walked.add(level); level = level.getCause()) {
            Optional<String> marker = markerIn(level.getMessage());
            if (marker.isPresent()) {
                return marker;
            }
        }
        // 再看抛出位置。**必须取根因**：ExceptionInInitializerError 这一层是在我们自己的执行器里构造的，
        // 它自己的 {@code getStackTrace()[0]} 永远是 {@code dev.unimute.host.*}——拿它判等于把所有
        // 静态初始化失败都认成我方。
        Throwable root = rootCause(thrown);
        StackTraceElement[] frames = root.getStackTrace();
        if (frames.length > 0 && startsWithOurs(frames[0].getClassName())) {
            return Optional.of("抛出点在 " + frames[0].getClassName() + "." + frames[0].getMethodName());
        }
        for (Throwable suppressed : thrown.getSuppressed()) {
            Optional<String> each = evidenceIn(suppressed, seen);
            if (each.isPresent()) {
                return each;
            }
        }
        for (Throwable level = thrown; level != null; level = level.getCause()) {
            for (Throwable suppressed : level.getSuppressed()) {
                Optional<String> each = evidenceIn(suppressed, seen);
                if (each.isPresent()) {
                    return each;
                }
            }
        }
        return Optional.empty();
    }

    private static Throwable rootCause(Throwable thrown) {
        Throwable current = thrown;
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<>());
        while (current.getCause() != null && walked.add(current)) {
            current = current.getCause();
        }
        return current;
    }

    private static Optional<String> markerIn(String message) {
        return Optional.ofNullable(message).flatMap(HostBlame::markerInText);
    }

    private static Optional<String> markerInText(String message) {
        for (String marker : MARKERS) {
            if (message.contains(marker)) {
                return Optional.of("消息里带加载器标记 " + marker);
            }
        }
        return Optional.empty();
    }

    private static boolean startsWithOurs(String className) {
        for (String prefix : OUR_PACKAGES) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
