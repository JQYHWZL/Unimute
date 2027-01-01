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
 *       构造器自己会把 {@code field_1839}（{@code keyMappings}）填成非空的 {@code KeyMapping[]}；</li>
 *   <li>{@code class_310.field_1745}：实例字段 {@code Minecraft.resourceManager}，类型 {@code class_3304}
 *       （{@code ReloadableResourceManager}）——上游 Forge 的模组构造期（geckolib 的
 *       {@code GeckoLibCache.registerReloadListener} 是实证）要求它已经是可注册重载监听器的实例；</li>
 *   <li>{@code class_3304}：{@code ReloadableResourceManager} 的构造器签名
 *       {@code (Lnet/minecraft/class_3264;)V}，它只建监听表与空 {@code MultiPackResourceManager}，
 *       不碰窗口/渲染，无头路径可以真构造；</li>
 *   <li>{@code class_3264.field_14188}：{@code PackType.CLIENT_RESOURCES} 静态常量，
 *       {@code class_3304} 构造器的实参；</li>
 *   <li>{@code class_315.field_1863} / {@code field_1897}：{@code Options.minecraft}（{@code class_310}）与
 *       {@code Options.optionsFile}（{@code java.io.File}）——最小实例（真构造器失败时的兜底）只填这两格；
 *       {@code field_1839}（{@code keyMappings}）最小实例填不出，留 {@code null} 并在缺口行点名。</li>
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

    /** {@code Options#minecraft}（类型 {@code class_310}）：最小实例唯一能如实填的引用格之一。 */
    public static final String OPTIONS_MINECRAFT_FIELD = "field_1863";

    /** {@code Options#optionsFile}（类型 {@code java.io.File}）：最小实例填的是真实的 options.txt 路径。 */
    public static final String OPTIONS_FILE_FIELD = "field_1897";

    /** {@code Options#keyMappings}（类型 {@code class_367[]}）：最小实例填不出（真构造器才建），留 null 并点名。 */
    public static final String OPTIONS_KEY_MAPPINGS_FIELD = "field_1839";

    /** {@code Minecraft#resourceManager}（类型 {@code class_3304}）：模组构造期要的重载监听注册面。 */
    public static final String MINECRAFT_RESOURCE_MANAGER_FIELD = "field_1745";

    /** {@code net.minecraft.server.packs.resources.ReloadableResourceManager}（{@code class_3304}）的 intermediary 名。 */
    public static final String RELOADABLE_RESOURCE_MANAGER_CLASS = "net.minecraft.class_3304";

    /** {@code net.minecraft.server.packs.PackType}（{@code class_3264}）的 intermediary 名。 */
    public static final String PACK_TYPE_CLASS = "net.minecraft.class_3264";

    /** {@code PackType.CLIENT_RESOURCES} 静态常量字段：{@code class_3304} 真构造器的实参。 */
    public static final String PACK_TYPE_CLIENT_RESOURCES_FIELD = "field_14188";

    /** {@code net.minecraft.client.User}（{@code class_320}）的 intermediary 名：无头路径要填 {@code Minecraft#user}。 */
    public static final String USER_CLASS = "net.minecraft.class_320";

    /** {@code User.Type}（{@code class_321}）：{@code User} 构造器的最后一个实参。 */
    public static final String USER_TYPE_CLASS = "net.minecraft.class_320$class_321";

    /** {@code Minecraft#user} 实例字段名（{@code field_1726}，类型 {@code class_320}）。 */
    public static final String MINECRAFT_USER_FIELD = "field_1726";

    private HeadlessClientAnchors() {}
}
