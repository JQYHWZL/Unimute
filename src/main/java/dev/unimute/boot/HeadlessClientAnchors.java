package dev.unimute.boot;

/**
 * 无头 {@code --run} 路径里最小客户端实例（{@code net.minecraft.client.Minecraft}）的锚点（1.20.1 intermediary 名）。
 *
 * <p><b>为什么放在引导包而不是 {@code host/**}。</b>宿主侧的中转名棘轮闸门
 * （{@code HostIntermediaryLiteralGateTest}）对 {@code host/**} 里新出现的硬编码中转名零容忍；
 * 这几个名字是固定版本的事实，由引导包独占持有，宿主侧（{@code HeadlessClientAnchor}）按常量引用。
 *
 * <p><b>这些名字各自是什么（逐条有字节码出处，不是猜的）：</b>
 * <ul>
 *   <li>{@code class_310.field_1700}：原版静态单例字段 {@code Minecraft.instance}，
 *       {@code method_1551()}（{@code getInstance}）的字节码就是 {@code getstatic field_1700; areturn}；</li>
 *   <li>{@code class_310.field_1690}：实例字段 {@code Minecraft.options}，类型 {@code class_315}（{@code Options}）；</li>
 *   <li>{@code class_310.field_1697}：实例字段 {@code Minecraft.gameDirectory}，类型 {@code java.io.File}；</li>
 *   <li>{@code class_310.field_1693}：实例布尔字段 {@code Minecraft.is64Bit}，由 {@code method_1540()Z} 读取
 *       ——{@code class_315} 的构造器会调它挑默认键位/内存档位；</li>
 *   <li>{@code class_315}：{@code Options} 的构造器签名 {@code (Lnet/minecraft/class_310;Ljava/io/File;)V}，
 *       构造器自己会把 {@code field_1839}（{@code keyMappings}）填成非空的 {@code KeyMapping[]}。</li>
 * </ul>
 *
 * <p>本类只固定名字；「装不装、装到什么程度、哪些字段故意留空」由 {@code dev.unimute.host.HeadlessClientAnchor} 决定。
 */
public final class HeadlessClientAnchors {

    /** {@code net.minecraft.client.Minecraft} 的 intermediary 名。 */
    public static final String MINECRAFT_CLASS = "net.minecraft.class_310";

    /** {@code Minecraft} 的静态单例字段（{@code getInstance()} 的字节码直接读它）。 */
    public static final String MINECRAFT_INSTANCE_FIELD = "field_1700";

    /** {@code Minecraft#options}（类型 {@code class_315}）。 */
    public static final String MINECRAFT_OPTIONS_FIELD = "field_1690";

    /** {@code Minecraft#gameDirectory}（类型 {@code java.io.File}）。 */
    public static final String MINECRAFT_GAME_DIRECTORY_FIELD = "field_1697";

    /** {@code Minecraft#is64Bit}（布尔；构造 {@code Options} 前必须先填，否则会按 32 位挑默认值）。 */
    public static final String MINECRAFT_IS_64_BIT_FIELD = "field_1693";

    /** {@code Minecraft.getInstance()} 的方法名；判归因时按它拼出 NPE 消息里的调用点。 */
    public static final String MINECRAFT_GET_INSTANCE_METHOD = "method_1551";

    /** {@code net.minecraft.client.Options}（{@code class_315}）的 intermediary 名。 */
    public static final String OPTIONS_CLASS = "net.minecraft.class_315";

    private HeadlessClientAnchors() {}
}
