package dev.unimute.host.patch;

import dev.unimute.host.HostJournal;

import dev.unimute.cache.CacheKey;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * 诊断开关：{@code -Dunimute.dumpHostPatches=<目录>} 时把**每个被改写类**的 before/after 字节落盘，
 * 并按类打一行指纹。
 *
 * <p><b>为什么需要它</b>：{@code static-member-patch installed classes=N} 只答得出「装了几个」，
 * 答不出「装进去的那些对原版字节改了什么」。§3.2 的零模组对照要求「原版类字节与游戏 jar 逐字节相同」，
 * 而没有 before/after 就等于在断言一件没人量过的事——2026-12-17 那次 {@code ClassFormatError}
 * 正是「装进去了、改坏了、日志里只有 classes=11」这一种。
 *
 * <p><b>开关关着时零开销零输出</b>：只做一次属性读（每个被补的类一次，一次启动 ≤ 类数），
 * 不哈希、不落盘、不打日志。打开时每个类一行：
 * <pre>
 * host-patch class=net/minecraft/class_1297 before=1a2b3c4d5e6f after=0f1e2d3c4b5a changed=true
 * </pre>
 * 本次一个类都没补（零模组，或分发没带 donor）时打一行 {@code host-patch none}——
 * 「开关开了、确实没有补丁」与「忘了开开关」在日志里是两个形态，不是同一个空白。
 *
 * <p>{@code changed=false} 是**可达**的（不是只在没装时才对）：判据是字节内容比较，不是引用比较；
 * 一份「重写成同样内容」的补丁会打出 {@code changed=false} 并把两侧字节都落盘，`cmp` 当场可验。
 *
 * <p>落盘失败<b>不吞</b>（与 {@code -Dunimute.dumpProjection} 同口径）：打开开关的人要的是字节，
 * 悄悄失败会让他拿着一份空目录当证据，那是把诊断工具变成假证据。
 */
public final class HostPatchDump {

    /** 诊断开关的属性名：给了目录就把每个被改写类的 before/after 落盘（缺省关闭）。 */
    static final String PROPERTY = "unimute.dumpHostPatches";

    /** 指纹前缀长度：12 个十六进制字符足够在同一发的几十个类里对齐，又不用把 64 位刷进日志。 */
    private static final int PREFIX = 12;

    private HostPatchDump() {}

    /**
     * 记一条补丁取证。
     *
     * @param internalName 被补类的内部名（{@code net/minecraft/class_1297}）
     * @param before 定义前的字节（AT 加宽之后、补丁之前 —— 也就是原版那一份）
     * @param after 补丁之后的字节
     */
    public static void record(String internalName, byte[] before, byte[] after) {
        if (!enabled()) {
            return;
        }
        String directory = System.getProperty(PROPERTY);
        String beforeSha = CacheKey.sha256Hex(before);
        String afterSha = CacheKey.sha256Hex(after);
        // 内容比较，不是引用比较：一份「重写成同样内容」的补丁必须打得出 changed=false。
        boolean changed = !Arrays.equals(before, after);
        write(directory, internalName, "before", before);
        write(directory, internalName, "after", after);
        HostJournal.out().println("host-patch class=" + internalName
                + " before=" + beforeSha.substring(0, PREFIX)
                + " after=" + afterSha.substring(0, PREFIX)
                + " changed=" + changed);
    }

    /**
     * 记一条**注入输出**的取证：注入（含接口采纳、合入成员、conform 副本）写出来的那份宿主字节。
     *
     * <p>为什么单独一个方法、单独一个行前缀：{@code host-patch} 这一族是**静态成员补丁**的语法，零模组闸按它
     * 数「有没有原版类被改写」（{@code host-patch none targets=0}）。注入输出混进同一族前缀，那道闸的分母会跟着变，
     * 于是「零模组没有补丁」这句话要靠额外的过滤才成立——两条观测各走各的前缀，读的人不需要记得区分。
     *
     * <p>{@code before} 取宿主 jar 里那份原始字节；注入期**新生成**的类（conform 副本）在 jar 里没有对应物，
     * 传空字节，行里会写 {@code before=none}，落盘只有 after 一侧——那正是「这个类是我们生成的」的证据。
     */
    public static void recordInjection(String internalName, byte[] before, byte[] after) {
        if (!enabled()) {
            return;
        }
        String directory = System.getProperty(PROPERTY);
        String beforeSha = before.length == 0 ? "none" : CacheKey.sha256Hex(before).substring(0, PREFIX);
        String afterSha = CacheKey.sha256Hex(after).substring(0, PREFIX);
        boolean changed = !Arrays.equals(before, after);
        if (before.length > 0) {
            write(directory, internalName, "injection-before", before);
        }
        write(directory, internalName, "injection-after", after);
        HostJournal.out().println("host-patch-injection class=" + internalName
                + " before=" + beforeSha
                + " after=" + afterSha
                + " changed=" + changed);
    }

    /** 开关打开、本次却一个类都没被补：一行点名，别让读者把「没有行」当成「证据齐全」。 */
    public static void recordNone() {
        if (!enabled()) {
            return;
        }
        HostJournal.out().println("host-patch none targets=0"
                + " note=本次没有任何原版类被补丁改写，交出去的字节与原字节相同");
    }

    /** 开关是否打开：关着时调用方只付这一次属性读。 */
    private static boolean enabled() {
        String configured = System.getProperty(PROPERTY);
        return configured != null && !configured.isBlank();
    }

    private static void write(String directory, String internalName, String side, byte[] bytes) {
        Path target = Path.of(directory).resolve(internalName.replace('/', '.') + "-" + side + ".class");
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException failed) {
            throw new UncheckedIOException("HOST_PATCH_DUMP_FAILED: 宿主补丁 dump 写不下去（class="
                    + internalName + " side=" + side + " target=" + target
                    + "）：这是诊断开关自己写不下去，不是补丁失败", failed);
        }
    }
}
