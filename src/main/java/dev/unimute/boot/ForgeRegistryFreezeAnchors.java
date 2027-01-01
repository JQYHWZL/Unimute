package dev.unimute.boot;

/**
 * Forge 线「注册表解冻窗口」的锚点（Minecraft 1.20.1 intermediary 名）。
 *
 * <p>上游 Forge 47.4.28 的注册表生命周期有两段原版不存在的时钟：{@code GameData.unfreezeData()}
 * （GATHER 相位的 {@code UNFREEZE_DATA} 状态，{@code src/main/java/net/minecraftforge/registries/GameData.java}）
 * 把 {@code BuiltInRegistries.REGISTRY} 里仍是 {@code MappedRegistry} 的表逐个 {@code unfreeze()}，
 * 到 COMPLETE 相位的 {@code FREEZE_DATA}（{@code GameData.freezeData()}）再逐个 {@code freeze()}；
 * 中间的 {@code CONSTRUCT} / {@code LOAD_REGISTRIES} 是模组唯一合法的登记时段。本宿主的原版引导
 * （{@code Bootstrap.bootStrap()} → {@code BuiltInRegistries.bootStrap()}）与上游同为「引导即冻结」，
 * 所以 Forge 线必须按同一时钟把这段时间窗补出来。
 *
 * <p><b>为什么放在引导包而不是 {@code host/**}。</b>宿主侧的中转名棘轮闸门
 * （{@code HostIntermediaryLiteralGateTest}）对 {@code host/**} 新出现的硬编码中转名只许减不许增；
 * 这些名字是固定版本的事实，由这条窗口链独占持有，宿主侧按常量引用，不在 {@code host/**} 再写第二份字面量。
 *
 * <p>名字出处（逐条可查，{@code javap -p} {@code libs/minecraft-1.20.1-intermediary.jar}）：
 *
 * <ul>
 *   <li>{@code net.minecraft.class_7923}：{@code BuiltInRegistries}；</li>
 *   <li>{@code field_41167}：{@code public static final Registry REGISTRY}（根注册表；与私有别名
 *       {@code field_41170} 指向同一个 {@code MappedRegistry} 实例，Create 6 的
 *       {@code BuiltInRegistriesAccessor} 读的 {@code field_41170} 就是它）；</li>
 *   <li>{@code net.minecraft.class_2370}：{@code MappedRegistry}；</li>
 *   <li>{@code field_36463}：{@code MappedRegistry} 的私有 {@code boolean} 冻结位；{@code method_40274(key)}
 *       与 {@code method_45939()} 在它为真时抛 {@code Registry is already frozen}；</li>
 *   <li>{@code method_40276}：{@code MappedRegistry.freeze()}（已冻结时直接返回自身）；</li>
 *   <li>{@code iterator}：{@code Registry.iterator()}（JDK 接口方法名，不经混淆，枚举表内已登记的注册表）。</li>
 * </ul>
 */
public final class ForgeRegistryFreezeAnchors {

    /** {@code net.minecraft.core.registries.BuiltInRegistries}（{@code class_7923}）的 intermediary 名。 */
    public static final String BUILT_IN_REGISTRIES_CLASS = "net.minecraft.class_7923";

    /** {@code BuiltInRegistries.REGISTRY}（根注册表，{@code field_41167}）的字段名。 */
    public static final String REGISTRY_FIELD = "field_41167";

    /** {@code net.minecraft.core.MappedRegistry}（{@code class_2370}）的 intermediary 名。 */
    public static final String MAPPED_REGISTRY_CLASS = "net.minecraft.class_2370";

    /** {@code MappedRegistry.frozen}（{@code field_36463}）的字段名：上游 {@code unfreeze()} 写的就是它。 */
    public static final String FROZEN_FIELD = "field_36463";

    /** {@code MappedRegistry.freeze()}（{@code method_40276}）的方法名。 */
    public static final String FREEZE_METHOD = "method_40276";

    /** {@code Registry.iterator()}（{@code class_2378} 声明的 JDK 同名方法）的方法名。 */
    public static final String ITERATOR_METHOD = "iterator";

    private ForgeRegistryFreezeAnchors() {}
}
