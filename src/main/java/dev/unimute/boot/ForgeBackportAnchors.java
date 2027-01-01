package dev.unimute.boot;

/**
 * Forge 47.4.28 给 1.20.1 原版类回移的成员所引用的原版类型/成员中转名（{@code ResourceLocation}、
 * {@code ResourceKey}、{@code Holder}、{@code TagKey} 一族，见 {@code ProgrammaticDonors} 的程序化 donor）。
 *
 * <p><b>为什么放在引导/锚点包而不是 {@code host/**}。</b>宿主侧的中转名棘轮闸门
 * （{@code HostIntermediaryLiteralGateTest}）对 {@code host/**} 里新出现的硬编码中转名只许减不许增；
 * 这些名字是固定版本的事实，由本类独占持有，donor 生成代码按常量引用，不在 {@code host/**} 再写第二份字面量。
 */
public final class ForgeBackportAnchors {

    /** {@code ResourceLocation}（{@code class_2960}）的内部名。 */
    public static final String RESOURCE_LOCATION = "net/minecraft/class_2960";

    /** {@code ResourceKey}（{@code class_5321}）的内部名。 */
    public static final String RESOURCE_KEY = "net/minecraft/class_5321";

    /** {@code Holder}（{@code class_6880}）的内部名。 */
    public static final String HOLDER = "net/minecraft/class_6880";

    /** {@code Holder.Reference}（{@code class_6880$class_6883}）的内部名。 */
    public static final String HOLDER_REFERENCE = HOLDER + "$class_6883";

    /** {@code Holder.Reference.Type}（{@code class_6880$class_6883$class_6884}）的内部名。 */
    public static final String HOLDER_REFERENCE_TYPE = HOLDER_REFERENCE + "$class_6884";

    /** {@code ResourceLocation} 构造器第三参的类型（{@code class_2960$class_7658}）内部名。 */
    public static final String RESOURCE_LOCATION_CTOR_ARG = RESOURCE_LOCATION + "$class_7658";

    /** {@code TagKey}（{@code class_6862}）的内部名。 */
    public static final String TAG_KEY = "net/minecraft/class_6862";

    /** {@code Lnet/minecraft/class_2960;}。 */
    public static final String RESOURCE_LOCATION_DESC = "L" + RESOURCE_LOCATION + ";";

    /** {@code Lnet/minecraft/class_5321;}。 */
    public static final String RESOURCE_KEY_DESC = "L" + RESOURCE_KEY + ";";

    /** {@code Lnet/minecraft/class_6862;}。 */
    public static final String TAG_KEY_DESC = "L" + TAG_KEY + ";";

    /** {@code Lnet/minecraft/class_6880$class_6883$class_6884;}。 */
    public static final String HOLDER_REFERENCE_TYPE_DESC = "L" + HOLDER_REFERENCE_TYPE + ";";

    /** {@code (Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/class_2960$class_7658;)V}。 */
    public static final String RESOURCE_LOCATION_CTOR_DESC =
            "(Ljava/lang/String;Ljava/lang/String;L" + RESOURCE_LOCATION_CTOR_ARG + ";)V";

    /** {@code ResourceLocation.assertValidPath(String, String, String)}：{@code method_45137}。 */
    public static final String RESOURCE_LOCATION_ASSERT_VALID_PATH = "method_45137";

    /** {@code ResourceLocation.of(String, char)}：{@code method_12838}。 */
    public static final String RESOURCE_LOCATION_BY_CHAR = "method_12838";

    /** {@code ResourceLocation.isValidPath(String)}：{@code method_20208}。 */
    public static final String RESOURCE_LOCATION_IS_VALID_PATH = "method_20208";

    /** {@code ResourceLocation.isValidNamespace(String)}：{@code method_20209}。 */
    public static final String RESOURCE_LOCATION_IS_VALID_NAMESPACE = "method_20209";

    /** {@code ResourceLocation.compareTo(ResourceLocation)}：{@code method_12833}。 */
    public static final String RESOURCE_LOCATION_COMPARE_TO = "method_12833";

    /** {@code Holder.is(TagKey)}：{@code method_40220}。 */
    public static final String HOLDER_IS = "method_40220";

    /** {@code Holder.tags()}：{@code method_40228}。 */
    public static final String HOLDER_TAGS = "method_40228";

    /** {@code CreativeModeTab}（{@code class_1761}）的内部名。 */
    public static final String CREATIVE_MODE_TAB = "net/minecraft/class_1761";

    /** {@code CreativeModeTab$Builder}（{@code class_1761$class_7913}）的内部名。 */
    public static final String CREATIVE_MODE_TAB_BUILDER_CLASS = CREATIVE_MODE_TAB + "$class_7913";

    /** {@code CreativeModeTab$Row}（{@code class_1761$class_7915}）的内部名。 */
    public static final String CREATIVE_MODE_TAB_ROW = CREATIVE_MODE_TAB + "$class_7915";

    /** {@code CreativeModeTab$Row.TOP}：{@code field_41049}（枚举 {@code <clinit>} 里 ldc "TOP" 后 putstatic 的那个字段）。 */
    public static final String CREATIVE_MODE_TAB_ROW_TOP = "field_41049";

    /** {@code CreativeModeTab$Row} 的描述符 {Lnet/minecraft/class_1761$class_7915;}。 */
    public static final String CREATIVE_MODE_TAB_ROW_DESC = "L" + CREATIVE_MODE_TAB_ROW + ";";

    /** 原版两参工厂 {@code CreativeModeTab.builder(Row, int)}：{@code method_47307}，体就是 {@code new Builder(row, pos)}。 */
    public static final String CREATIVE_MODE_TAB_BUILDER_OF_ROW = "method_47307";

    /** {@code (Lnet/minecraft/class_1761$class_7915;I)Lnet/minecraft/class_1761$class_7913;}。 */
    public static final String CREATIVE_MODE_TAB_BUILDER_OF_ROW_DESC =
            "(" + CREATIVE_MODE_TAB_ROW_DESC + "I)L" + CREATIVE_MODE_TAB_BUILDER_CLASS + ";";

    private ForgeBackportAnchors() {}
}
