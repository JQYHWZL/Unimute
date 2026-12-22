package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 「这枚码算不算崩溃」只许有一个答复：{@link FailureDisposition} 那张表。
 *
 * <p>缺陷形态（审③ L3-01-1 / 审④ A5）：同一枚码的退出档写在两处——{@link HostCodes} 的处置栏一个数、
 * {@code UnimuteEntry.FATAL_CODES} 另一份集合、实际出口由抛点决定。三者漂移的实例：
 * {@code INTERFACE_INJECTION_ABSENT} 抛在装配期（没进运行期）却写着 exit 3，实际给 1；
 * {@code ENTRYPOINT_PENDING_MISMATCH} 抛在 {@code main.run()} 返回之后却不在致命集合里，实际给 1。
 *
 * <p>三条判据：
 * <ol>
 *   <li>处置栏里写了 {@code exit N} 的码，表里必须登记为同一个 N；</li>
 *   <li>表里登记成 {@link FailureDisposition.Exit#IN_PROCESS}（不决定进程出口）的码，处置栏不许写出口码——</li>
 *   <li>表里登记成崩溃档的那一批，必须与 {@code UnimuteEntry.FATAL_CODES} 逐字相同（读源码文本，不反射）。</li>
 * </ol>
 *
 * <p>能红的读法：把 {@code INTERFACE_INJECTION_ABSENT} 的处置栏改回「exit 3」→ 第一条红；
 * 把它从 {@code FATAL_CODES} 里加上去而不改表 → 第三条红。
 */
class FailureDispositionTableTest {

    private static final Path MAIN = Path.of("src/main/java");
    private static final Pattern CLAIMED_EXIT = Pattern.compile("exit\\s+(\\d)");

    @Test
    void everyDeclaredExitNumberMatchesTheTable() {
        List<String> broken = new ArrayList<>();
        for (Map.Entry<String, FailureDisposition.Entry> each
                : FailureDisposition.registered().entrySet()) {
            String code = each.getKey();
            String disposition = HostCodes.attribution(code).orElse(null);
            if (disposition == null) {
                continue;
            }
            Matcher claimed = CLAIMED_EXIT.matcher(disposition);
            FailureDisposition.Exit real = each.getValue().exit();
            if (!claimed.find()) {
                if (real.decidesProcessExit()) {
                    broken.add(code + " 表里是 exit " + real.code() + "，处置栏却一个出口码都没写（"
                            + disposition + "）");
                }
                continue;
            }
            int declared = Integer.parseInt(claimed.group(1));
            if (!real.decidesProcessExit()) {
                broken.add(code + " 处置栏写 exit " + declared + "，但表里它是「不决定进程出口」："
                        + "崩在别处时崩溃行上的码是 INTERNAL_DEFECT，不是它");
                continue;
            }
            if (declared != real.code()) {
                broken.add(code + " 处置栏写 exit " + declared + "，表里是 exit " + real.code());
            }
        }
        assertEquals(List.of(), broken, "同一枚码的退出档只能有一个答复");
    }

    @Test
    void theCrashedEntriesAreExactlyTheEntryFatalSet() {
        Set<String> registered = new TreeSet<>(FailureDisposition.crashedCodes());

        assertEquals(
                registered,
                new TreeSet<>(fatalCodesOfTheEntry()),
                "崩溃档的判据不许有两份：入口的 FATAL_CODES 必须就是这张表派生出来的那一份，"
                        + "手写一份回去就在这里红");
        assertFalse(registered.isEmpty(), "一条都不登记说明这条判据没有作用域");
    }

    /** 入口那张集合**运行时**的内容（反射读私有字段）：判据的对象是实际生效的那一份，不是源码文本。 */
    @SuppressWarnings("unchecked")
    private static Set<String> fatalCodesOfTheEntry() {
        try {
            Class<?> entry = Class.forName("dev.unimute.boot.UnimuteEntry");
            java.lang.reflect.Field field = entry.getDeclaredField("FATAL_CODES");
            field.setAccessible(true);
            return new TreeSet<>((Set<String>) field.get(null));
        } catch (ReflectiveOperationException unresolvable) {
            throw new AssertionError("读不到 UnimuteEntry.FATAL_CODES：判据的对象变了，先确认它还在", unresolvable);
        }
    }

    @Test
    void theBootstrapFallbackCodesAreRegisteredAndAgreeWithTheirProducer() throws IOException {
        assertTrue(
                HostCodes.isRegistered(HostCodes.BOOTSTRAP_FALLBACK_UNRESOLVED),
                "兜底引导解析不到这枚码此前不在任何码表里：报表按码聚合时它算「未登记码」");
        assertTrue(HostCodes.isRegistered(HostCodes.BOOTSTRAP_FALLBACK_THREW), "兜底引导抛出同理");

        String launcher = Files.readString(
                MAIN.resolve("dev/unimute/host/HostLauncher.java"), StandardCharsets.UTF_8);
        // 两种合法写法都认：①字面量与码表逐字相同；②**别名**指向码表（331 收「唯一声明点」时改成的形态）。
        // 不许出现的是第三种——自己再写一份字面量，将来悄悄改掉其中一个字。
        assertAgreesWithTheTable(launcher, HostCodes.BOOTSTRAP_FALLBACK_UNRESOLVED);
        assertAgreesWithTheTable(launcher, HostCodes.BOOTSTRAP_FALLBACK_THREW);
    }

    /**
     * 决定进程出口的码，必须有一句玩家能读懂的话。
     *
     * <p>缺陷形态（审⑤ T5-01）：`reason=` 那一格由 {@link CodeLabels} 提供，而文案覆盖面的正向判据
     * 只扫「拒绝码 + 缺口码」两张表——{@code BootCode} 与 {@code HostCodes} 各自那半张从来不在作用域里。
     * 于是入口拒绝（玩家遇到得最早的一类失败）在启动失败页上只有码名与证据，没有一句「我少了什么」。
     *
     * <p>这条只要求「决定进程出口的那一批」——运行期自报的观测码不在此列，它们不进失败页。
     */
    @Test
    void everyCodeThatDecidesTheProcessExitSpeaksToThePlayer() {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, FailureDisposition.Entry> each
                : FailureDisposition.registered().entrySet()) {
            if (!each.getValue().exit().decidesProcessExit()) {
                continue;
            }
            if (CodeLabels.of(each.getKey()).isEmpty()) {
                missing.add(each.getKey());
            }
        }
        assertEquals(
                List.of(),
                missing,
                "这些码会决定进程出口、却没有玩家文案：启动失败页上只有码名，玩家读不懂该做什么");
    }

    @Test
    void theLayerOfACrashFollowsItsInnermostFrame() {
        assertEquals(
                FailureDisposition.Layer.BOOT,
                FailureDisposition.layerOfThrown(thrownIn("dev.unimute.boot.BootMain", "run")),
                "崩在引导链里的首帧要把 source 指到 boot");
        assertEquals(
                FailureDisposition.Layer.HOST_LOADER,
                FailureDisposition.layerOfThrown(thrownIn("dev.unimute.host.HostClassLoader", "findClass")),
                "崩在宿主装配里的首帧不许被写成 boot——那是 A5 那一条的具体后果");
        assertEquals(
                FailureDisposition.Layer.GAME_MAIN,
                FailureDisposition.layerOfThrown(thrownIn("net.minecraft.client.Minecraft", "tick")),
                "一帧都不在我们自己的包里，说明崩在游戏或模组代码里");
        assertEquals(
                FailureDisposition.Layer.UNDETERMINED,
                FailureDisposition.layerOf("INTERNAL_DEFECT"),
                "INTERNAL_DEFECT 自己答不出层：它由异常类型决定，不由崩在哪决定");
    }

    /** 造一个只有指定首帧的异常：栈是数据，不需要真的抛。 */
    private static Throwable thrownIn(String className, String methodName) {
        IllegalStateException thrown = new IllegalStateException("probe");
        thrown.setStackTrace(new StackTraceElement[] {
                new StackTraceElement(className, methodName, "Probe.java", 7),
                new StackTraceElement("java.lang.Thread", "run", "Thread.java", 1)});
        return thrown;
    }

    /** 码表里 {@code NAME = "VALUE";} 那一行的值。 */
    private static String declaredValueOf(String source, String name) {
        Matcher matcher = Pattern.compile("String\\s+" + name + "\\s*=\\s*([^;]+);").matcher(source);
        assertTrue(matcher.find(), "找不到常量 " + name + " 的声明（判据的对象变了）");
        return matcher.group(1).trim();
    }

    /** 产出点那份常量要么写着同一个字面量，要么指向码表里那一枚（别名）。 */
    private static void assertAgreesWithTheTable(String source, String code) {
        String declared = declaredValueOf(source, code);
        boolean sameLiteral = declared.equals("\"" + code + "\"");
        boolean alias = declared.endsWith("HostCodes." + code);
        assertTrue(
                sameLiteral || alias,
                "HostLauncher 里 " + code + " 的值既不是同一个字面量、也不是指向码表的别名: " + declared);
    }
}
