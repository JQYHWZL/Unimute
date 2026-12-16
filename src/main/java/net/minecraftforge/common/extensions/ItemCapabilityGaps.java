package net.minecraftforge.common.extensions;

import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1802;

/**
 * {@code ItemStack} 能力面未承载时的留痕（{@code IForgeItem#initCapabilities} 的配套）。
 *
 * <p>为什么单独一个类、而不是把码直接写在 {@link IForgeItem} 里：**接口里的字段一律是 public**，
 * 往里加常量会给公开面多出一条上游没有的差异（`ShimSurfaceCompletenessTest` 会记成 `EXTRA`）。
 * 这个类是包私有，不进公开面。
 *
 * <p><b>缺口是什么</b>：上游 {@code initCapabilities} 的默认体是
 * {@code ShulkerItemStackInvWrapper.createDefaultProvider(stack)}——潜影盒类型返回一个
 * 承载 inventory 的 {@code ICapabilityProvider}，其余返回 {@code null}。
 * 那个 wrapper 我们没有（`IItemHandler` + NBT 承载 + 17 个潜影盒变体判断，是一整类），
 * 所以**潜影盒那一段是明确的债**：默认档返回 {@code null} 并在这里打一行
 * {@code GAP ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM}，让「我们放弃了什么」在启动摘要里可见。
 *
 * <p><b>不静默</b>：这一行与本仓库其它垫片缺口同形（`GAP &lt;码&gt; key=value`，
 * 见 {@code VariantBlockStateBuilder.reportGenerationGap}），是可被摘要读取的那一类，不是 debug 日志。
 */
final class ItemCapabilityGaps {

    /**
     * 能力缺口码：`ItemStack` 上该物品的能力面我们未承载。
     *
     * <p>归因为**我方债**（能力缺口），不是模组缺陷——模组没写错什么，是我们没做潜影盒承载。
     * 按仓库口径它的结局是「判决我方债 + 继续加载 + 启动摘要逐条列」，`--strict` 下才中止。
     */
    static final String ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM = "ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM";

    private static volatile boolean reported;

    private ItemCapabilityGaps() {}

    /** 上游 {@code ShulkerItemStackInvWrapper.createDefaultProvider} 里被逐个比较的 17 个物品。 */
    static boolean isShulker(class_1792 item) {
        return item == class_1802.field_8545
                || item == class_1802.field_8722
                || item == class_1802.field_8380
                || item == class_1802.field_8050
                || item == class_1802.field_8829
                || item == class_1802.field_8271
                || item == class_1802.field_8548
                || item == class_1802.field_8520
                || item == class_1802.field_8627
                || item == class_1802.field_8451
                || item == class_1802.field_8213
                || item == class_1802.field_8816
                || item == class_1802.field_8350
                || item == class_1802.field_8584
                || item == class_1802.field_8461
                || item == class_1802.field_8676
                || item == class_1802.field_8268;
    }

    static void report(class_1799 stack) {
        if (!reported) {
            reported = true;
            System.out.println("GAP " + ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM
                    + " item=" + stack.method_7909()
                    + " surface=ITEMSTACK_CAPABILITY"
                    + " —— 我们没有 ShulkerItemStackInvWrapper，潜影盒的 inventory 能力不会提供；"
                    + "默认档返回 null 并继续加载，缺口记在这里（--strict 下应中止）");
        }
    }
}
