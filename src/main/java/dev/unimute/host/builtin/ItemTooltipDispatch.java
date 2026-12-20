package dev.unimute.host.builtin;

import java.util.List;
import java.util.Optional;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraft.class_1836;
import net.minecraft.class_2561;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/**
 * {@code ItemTooltipEvent} 的派发：原版 {@code ItemStack#getTooltipLines} 的 HEAD。
 *
 * <h2>为什么在这里派发</h2>
 *
 * <p>把提示行交给模组改写的唯一时机是「原版正在组装这份提示行的时候」——也就是
 * {@code getTooltipLines} 的入口。上游 Forge 在这一处调 {@code ForgeEventFactory.onItemTooltip(...)}，
 * 并把<b>事件里的那张表</b>当作方法的返回值，所以模组往表里加的每一行都会出现在玩家看到的提示里。
 * 我们照同一形状做：派发 → 取事件里的表 → 交回调用方。
 *
 * <h2>不可取消</h2>
 *
 * <p>{@code ItemTooltipEvent} 上游不可取消（类上没有 {@code @Cancelable}）：模组只能改表的内容。
 * 所以本类**不读取消状态**，也不试图「取消掉提示」——那会让「模组想隐藏一行」与「模组想吞掉整个提示」
 * 在上游一个抛异常、在这里静默生效之间分叉。
 *
 * <h2>{@code player} 允许为 null</h2>
 *
 * <p>原版有若干调用路径（例如服务端的 {@code appendHoverText} 汇总）传的是 {@code null} 玩家，
 * 上游 {@code onItemTooltip} 照收。因此这里把「没有玩家」表达成空值而不是抛错；
 * 类型不符（既不是玩家也不是 null）才是我们自己的错误，立刻抛。
 */
public final class ItemTooltipDispatch {

    private ItemTooltipDispatch() {
    }

    /**
     * 派发一次提示行事件。
     *
     * @param stack 正在组装提示行的物品栈
     * @param player 组装者，可为 {@code null}（原版有这种路径）
     * @param lines 原版已经组装好的那几行（可变表；模组往里面加）
     * @param flags 原版 {@code TooltipFlag}（客户端/服务端的差别在这里）
     * @return 交给原版渲染的那张表（上游把事件里的表当返回值）
     */
    public static Object lines(Object stack, Object player, Object lines, Object flags) {
        class_1799 itemStack = narrow(stack, class_1799.class, "itemStack");
        List<class_2561> tooltip = table(lines);
        ItemTooltipEvent event = new ItemTooltipEvent(itemStack, playerOrNull(player), tooltip,
                narrow(flags, class_1836.class, "flags"));
        dev.unimute.host.EventDispatch.post(event);
        return event.getToolTip();
    }

    /** 「没有玩家」是合法的（上游照收 null）；有玩家但不是玩家类型则是注入签名与处理器对不上。 */
    private static class_1657 playerOrNull(Object player) {
        return Optional.ofNullable(player)
                .map(who -> narrow(who, class_1657.class, "player"))
                .orElse(null);
    }

    @SuppressWarnings("unchecked")
    private static List<class_2561> table(Object lines) {
        if (lines instanceof List<?> list) {
            for (Object element : list) {
                if (element != null && !(element instanceof class_2561)) {
                    throw new IllegalStateException("ITEM_TOOLTIP_TYPE_MISMATCH: getTooltipLines 给的提示行表里出现了 "
                            + element.getClass().getName() + "，期望 class_2561——原版表形态变了，注入规格要重核");
                }
            }
            return (List<class_2561>) list;
        }
        throw new IllegalStateException("ITEM_TOOLTIP_TYPE_MISMATCH: getTooltipLines 的提示行表是 "
                + (lines == null ? "null" : lines.getClass().getName()) + "，期望 java.util.List——"
                + "注入点约定的是原版那张可变表，拿不到它就没有可写的落点");
    }

    private static <T> T narrow(Object value, Class<T> type, String what) {
        if (!type.isInstance(value)) {
            throw new IllegalStateException("ITEM_TOOLTIP_TYPE_MISMATCH: ItemTooltipDispatch 的 " + what
                    + " 收到 " + (value == null ? "null" : value.getClass().getName())
                    + "，注入点约定的是 " + type.getName() + "——注入签名与处理器对不上");
        }
        return type.cast(value);
    }
}
