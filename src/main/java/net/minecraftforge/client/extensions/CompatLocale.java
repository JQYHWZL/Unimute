package net.minecraftforge.client.extensions;

import java.util.Locale;

/**
 * 「玩家选的 locale」从语言代码算出来：Forge 在 1.20.1 里给 {@code LanguageManager} 打了这个补丁
 * （{@code patches/minecraft/net/minecraft/client/resources/language/LanguageManager.java.patch}）：
 *
 * <pre>
 * private java.util.Locale javaLocale;
 * public java.util.Locale getJavaLocale() { return javaLocale; }
 * public void setSelected(String code) {
 *     this.currentCode = code;
 *     final String[] langSplit = code.split("_", 2);
 *     this.javaLocale = langSplit.length == 1
 *             ? new java.util.Locale(langSplit[0])
 *             : new java.util.Locale(langSplit[0], langSplit[1]);
 * }
 * </pre>
 *
 * <p>我们不改写 {@code LanguageManager} 的字节（那条补丁面归 L4/AT 那一侧），而是在调用点按同一个式子算：
 * 读的是原版 {@code getSelected()}（{@code method_4669}），算的是上游那条 split。
 * <b>不猜</b>：从「当前加载的语言」反推会在大小写与地区码上给出与上游不同的 Locale，
 * 而格式化结果错得没有任何痕迹。
 *
 * <p>类不是 public、方法不是 public：垫片的公开面按上游保留，这条只是本包内的算式。
 */
final class CompatLocale {

    private CompatLocale() {
    }

    /** 上游 {@code LanguageManager#setSelected} 的那两行；{@code null} 按「没有任何语言」处理，与上游拆字符串前一致。 */
    static Locale of(String selectedCode) {
        if (selectedCode == null) {
            throw new IllegalStateException("LanguageManager#getSelected() 返回 null：原版不会这样，"
                    + "空语言代码意味着我们对原版的取值判据错了，不该在这里编一个 Locale");
        }
        String[] split = selectedCode.split("_", 2);
        return split.length == 1 ? new Locale(split[0]) : new Locale(split[0], split[1]);
    }
}
