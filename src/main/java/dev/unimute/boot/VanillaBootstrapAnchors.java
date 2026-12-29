package dev.unimute.boot;

/**
 * 原版引导链的两个锚点（1.20.1 intermediary 名）：{@code Bootstrap.bootStrap()} 与
 * {@code SharedConstants.tryDetectVersion()}。
 *
 * <p>放在引导包而不是 {@code host/**}：宿主侧的中转名棘轮闸门（{@code HostIntermediaryLiteralGateTest}）
 * 对 {@code host/**} 里新出现的硬编码中转名零容忍。这两个名字是固定版本的事实，由这条引导链独占一方持有，
 * 宿主侧按常量引用，不在 {@code host/**} 再写第二份字面量。
 */
public final class VanillaBootstrapAnchors {

    /** {@code net.minecraft.server.Bootstrap} 的 intermediary 名。 */
    public static final String BOOTSTRAP_CLASS = "net.minecraft.class_2966";

    /** {@code Bootstrap.bootStrap()V} 的 intermediary 名。 */
    public static final String BOOTSTRAP_METHOD = "method_12851";

    /** {@code net.minecraft.SharedConstants} 的 intermediary 名。 */
    public static final String DETECT_VERSION_CLASS = "net.minecraft.class_155";

    /** {@code SharedConstants.tryDetectVersion()} 的 intermediary 名。 */
    public static final String DETECT_VERSION_METHOD = "method_36208";

    private VanillaBootstrapAnchors() {}
}
