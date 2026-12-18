package dev.unimute.boot.ui;

import java.awt.Font;

/**
 * 「这一串字现在能不能画」的唯一判据，以及它对每次尝试的记账。
 *
 * <p>为什么要有这一处：早期界面拿 AWT 逻辑字体的 <b>fallback</b> 去画 CJK，资源就绪前画出来是方块字
 * （tofu），而「能变回来」只说明字库没问题、是时序问题。所以判据不是「有没有中文字体」，
 * 而是<b>此刻这个 {@link Font} 画不画得出这串字</b>——未就绪就一行都不画，并记账，
 * 免得「没画」与「画了空白」在日志和截图上同形。
 *
 * <p>{@link #canDrawText} 是<b>唯一</b>判据：标签、标题、状态行全部过这一处，谁都不许自己写一份
 * {@code canDisplayUpTo} 比较——两份判据并存时，最坏的结果是标签被清空而标题照画。
 */
final class SplashTextGate {

    private int draws;

    private int suppressed;

    /**
     * 这个字体画不画得出这串字。
     *
     * @return 空串一律 {@code false}（空串不构成一次绘制，别把它记成「画成功」）；
     *         {@code canDisplayUpTo} 返回 {@code -1} 才算画得出
     */
    static boolean canDrawText(Font font, String text) {
        return font != null && text != null && !text.isEmpty() && font.canDisplayUpTo(text) == -1;
    }

    /**
     * 过闸：能画就原样返回并记一次绘制，画不出就返回空串并记一次抑制。
     *
     * <p>空串/ {@code null} 直接返回空串且<b>不记账</b>：清空标签不是一次被抑制的绘制。
     */
    String gate(Font font, String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (canDrawText(font, text)) {
            draws++;
            return text;
        }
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
}
