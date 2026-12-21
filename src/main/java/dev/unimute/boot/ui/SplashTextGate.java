package dev.unimute.boot.ui;

import java.awt.Font;
import java.util.Optional;

/**
 * 「这一串字现在能不能画」的唯一判据，以及它对每次尝试的记录。
 *
 * <p>为什么要有这一处：早期界面拿 AWT 逻辑字体的 <b>fallback</b> 去画 CJK，资源就绪前画出来是方块字
 * （tofu），而「能变回来」只说明字库没问题、是时序问题。所以判据不是「有没有中文字体」，
 * 而是<b>此刻这个 {@link Font} 画不画得出这串字</b>——未就绪就一行都不画，并记录，
 * 免得「没画」与「画了空白」在日志和截图上同形。
 *
 * <p>{@link #canDrawText} 是<b>唯一</b>判据；{@link #textFor} 是对外唯一的取值口，
 * 标签、标题、统计、说明正文、状态行全部走它。
 *
 * <p><b>空值与「画不出」分属两条路</b>：空值由 {@link Optional} 链在 {@link #textFor} 里就消化掉、
 * 不记录（清空标签不是一次被拦下的绘制），{@link #gate} 只面对**非空**串。
 * 这样这里没有「判空就返回默认值」那种分支——那种形态在静态检查里与「静默吞掉一次失败」同形。
 */
final class SplashTextGate {

    private int draws;

    private int suppressed;

    private int transliterated;

    /**
     * 这个字体画不画得出这串字。
     *
     * @return 空串一律 {@code false}（空串不构成一次绘制）；{@code canDisplayUpTo} 返回 {@code -1} 才算画得出
     */
    static boolean canDrawText(Font font, String text) {
        return font != null && text != null && !text.isEmpty() && font.canDisplayUpTo(text) == -1;
    }

    /**
     * 标签该显示什么：空值清空且**不记录**，非空则过 {@link #gate}。
     *
     * <p>对外只暴露这一个取值口，是为了让「空值不算一次抑制」这条判据只有一处实现——
     * 分散到各个调用点，迟早会有一处把清空记成抑制，`suppressed` 就不再是「我们少画了几次」的记录。
     */
    String textFor(Font font, String text) {
        return Optional.ofNullable(text)
                .filter(candidate -> !candidate.isEmpty())
                .map(SplashTextGate::asciiOf)
                .map(ascii -> countTransliteration(ascii, text))
                // 过闸：画得出记一次 draws，画不出返回空串并记 suppressed。少了这一步，
                // `draws`/`suppressed` 恒 0——启动摘要里那栏 `splash-text suppressed=` 就成了恒定假证据。
                .map(ascii -> gate(font, ascii))
                .orElse("");
    }

    /** 改写过就记一次账；没改写就原样交出（这条差值只在「有内容的串」上算，空值不上来）。 */
    private String countTransliteration(String ascii, String original) {
        if (!ascii.equals(original)) {
            transliterated++;
        }
        return ascii;
    }

    /**
     * 只留 ASCII（英文 + 数字 + 标点），其余码位丢弃、空白折叠；整行只剩空白时用一个 {@code "?"} 占位。
     *
     * <p><b>为什么加载屏一律走 ASCII</b>：加载屏出现的时刻必然早于字体/资源包就绪，任何 CJK 都会变成方块。
     * 「检测这个字体画不画得出」只是止损——字体可能声称有字形而实际渲染为豆腐块（实测 `suppressed=0`
     * 而屏幕上仍是方块），所以根治是**根本不让 CJK 进这一层**。中文只出现在字体确实可用之后的界面
     * （Mods 屏、报错屏），那些仍走 {@link #canDrawText}。
     */
    static String asciiOf(String text) {
        StringBuilder kept = new StringBuilder(text.length());
        text.codePoints().filter(cp -> cp < 128).forEach(kept::appendCodePoint);
        // 连续空白折叠成单个空格：不用正则——这一层的字符串里出现反斜杠已经被吃掉过一次，
        // 用 replace 循环是不可被转义破坏的写法。
        String collapsed = kept.toString().strip();
        while (collapsed.contains("  ")) {
            collapsed = collapsed.replace("  ", " ");
        }
        return collapsed.isEmpty() ? "?" : collapsed;
    }

    /** 非空串的过闸：画得出就原样返回并记一次绘制，画不出返回空串并记一次抑制。 */
    private String gate(Font font, String text) {
        return canDrawText(font, text) ? drawn(text) : blocked();
    }

    private String drawn(String text) {
        draws++;
        return text;
    }

    /** 记一次抑制并交出空串：名字与 {@link #suppressed()} 那个访问器分开，两者同名会变成重载冲突。 */
    private String blocked() {
        suppressed++;
        return "";
    }

    /** 真的画出去过几次（用于「双向」判据：ASCII 必须大于 0）。 */
    int draws() {
        return draws;
    }

    /** 被抑制过几次（未就绪的串一次记一次，用来区分「没画」与「没这行」）。 */
    int suppressed() {
        return suppressed;
    }

    /** 被改写成 ASCII 变体的次数：这一栏是「我们换了写法」的记录，N 恒为 0 时也照样打。 */
    int transliterated() {
        return transliterated;
    }
}
