package net.minecraftforge.client.extensions;

import net.minecraft.class_327;
import net.minecraft.class_5348;

/**
 * {@code Font} 的扩展接口（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.extensions.IForgeFont}）。
 *
 * <p>上游原文（{@code forge-1.20.1-47.4.28-sources.jar}）：
 * {@code FormattedText ELLIPSIS = FormattedText.m_130775_("...")} 与
 * {@code default FormattedText ellipsize(FormattedText text, int maxWidth)}——宽度超了就把尾巴截掉再接省略号。
 *
 * <p>名字对着真客户端 jar 核过：{@code FormattedText.of(String)} = {@code class_5348.method_29430}，
 * {@code Font#width(FormattedText)} = {@code method_27525}，
 * {@code Font#plainSubstrByWidth(FormattedText,int)} = {@code method_1714}，
 * {@code FormattedText.composite(FormattedText...)} = {@code method_29433}。
 * {@code ELLIPSIS} 是**真常量**（模组会读它、也会拿它当参数），不是占位。
 */
public interface IForgeFont {

    class_5348 ELLIPSIS = class_5348.method_29430("...");

    /**
     * 把接口接收者收回原版 {@code Font} 具体类型（供本接口 {@link #ellipsize} 等 default 方法直接调用）。
     *
     * <p>为什么必须是 {@code default} 而不是裸 abstract：本接口 {@code ellipsize} 第一行就调 {@code this.self()}，
     * 若 {@code self()} 是 abstract 而原版 {@code Font} 类没有同名方法，接口注入（synthesized=0）下模组一调
     * {@code ellipsize} 就会抛 {@code AbstractMethodError}。
     */
    default class_327 self() {
        return (class_327) (Object) this;
    }

    default class_5348 ellipsize(class_5348 text, int maxWidth) {
        class_327 self = self();
        int textWidth = self.method_27525(text);
        int ellipsisWidth = self.method_27525(ELLIPSIS);
        if (textWidth > maxWidth) {
            if (ellipsisWidth >= maxWidth) {
                return self.method_1714(text, maxWidth);
            }
            return class_5348.method_29433(self.method_1714(text, maxWidth - ellipsisWidth), ELLIPSIS);
        }
        return text;
    }
}
