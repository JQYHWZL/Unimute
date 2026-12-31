package dev.unimute.boot;

/**
 * fabric-registry-sync 把 freeze 推迟到客户端/服务端启动时的那条补偿序列锚点（1.20.1 intermediary 名）：
 * {@code BuiltInRegistries.bootStrap()}（{@code class_7923#method_47476}）与
 * {@code CreativeModeTabs.validate()}（{@code class_7706#method_47334}）。
 *
 * <p><b>为什么放在引导包而不是 {@code host/**}。</b>宿主侧的中转名棘轮闸门
 * （{@code HostIntermediaryLiteralGateTest}）对 {@code host/**} 里新出现的硬编码中转名只许减不许增；
 * 这条补偿序列的名字由引导包独占持有，宿主侧按常量引用，不在 {@code host/**} 再写第二份字面量。
 *
 * <p>出处（一手证据）：fabric-registry-sync-v0 0.92.12 的
 * {@code MinecraftClientMixin#onStart}（注入到 {@code MinecraftClient.run}）与
 * {@code MinecraftServerMixin#beforeSetupServer}（注入到 {@code MinecraftServer.runServer}）里正是这两条
 * {@code invokestatic}；本类只固定这两个名字，调用序列由 {@code HostRunner} 编排。
 */
public final class FabricRegistrySyncAnchors {

    /** {@code net.minecraft.core.registries.BuiltInRegistries}（{@code class_7923}）的 intermediary 名。 */
    public static final String BUILT_IN_REGISTRIES_CLASS = "net.minecraft.class_7923";

    /** {@code BuiltInRegistries.bootStrap()} 的 intermediary 名（原版 {@code method_47476}）。 */
    public static final String BOOTSTRAP_METHOD = "method_47476";

    /** {@code net.minecraft.world.item.CreativeModeTabs}（{@code class_7706}）的 intermediary 名。 */
    public static final String CREATIVE_MODE_TABS_CLASS = "net.minecraft.class_7706";

    /** {@code CreativeModeTabs.validate()} 的 intermediary 名（原版 {@code method_47334}）。 */
    public static final String VALIDATE_METHOD = "method_47334";

    /** 摘要行与拒绝文案里的调用序列（短名形态，与日志既有格式逐字一致）。 */
    public static final String SEQUENCE =
            "class_7923#method_47476 then class_7706#method_47334";

    /** 与 {@link #SEQUENCE} 同一条序列，用「→」写法（拒绝文案里的既有格式）。 */
    public static final String SEQUENCE_ARROW =
            "class_7923#method_47476 → class_7706#method_47334";

    private FabricRegistrySyncAnchors() {}
}
