package net.minecraftforge.common.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.HashMap;
import net.minecraft.class_2300;
import net.minecraft.class_2303;

/**
 * 自定义实体选择器的注册表（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.common.command.EntitySelectorManager}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…EntitySelectorManager'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：<b>全部实现</b>，没有抛异常的成员。
 * <ul>
 *   <li>静态初始化照字节码：只有 {@code REGISTRY = new HashMap<>()}，<b>没有默认注册任何类型</b>——
 *       所有自定义选择器都由模组自己 {@link #register}。</li>
 *   <li>{@link #parseSelector} 的四步照字节码还原：读得出东西时记下游标 → 读一个不带引号的词 →
 *       在表里查 → 查到就 {@code type.build(parser)} 并返回；<b>查不到要把游标退回去</b>再返回 {@code null}
 *       （游标不复位会让后面的原版解析从错位置开始）。</li>
 *   <li>{@link #fillSelectorSuggestions} 的形态照字节码：对表里每一项 {@code builder.suggest(键 + ":",
 *       type.getSuggestionTooltip())}——键后面那个冒号是上游的拼法（{@code makeConcatWithConstants} 一个实参）。</li>
 *   <li>成员名走 SRG→intermediary 两跳：{@code m_121346_}→{@code class_2303.method_9835}（{@code getReader()}）。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class EntitySelectorManager {

    private static final HashMap<String, IEntitySelectorType> REGISTRY = new HashMap<>();

    public static void register(String name, IEntitySelectorType type) {
        REGISTRY.put(name, type);
    }

    public static class_2300 parseSelector(class_2303 parser) throws CommandSyntaxException {
        if (parser.method_9835().canRead()) {
            int cursor = parser.method_9835().getCursor();
            String name = parser.method_9835().readUnquotedString();
            IEntitySelectorType type = REGISTRY.get(name);
            if (type != null) {
                return type.build(parser);
            }
            parser.method_9835().setCursor(cursor);
        }
        return null;
    }

    public static void fillSelectorSuggestions(SuggestionsBuilder builder) {
        REGISTRY.forEach((name, type) -> builder.suggest(name + ":", type.getSuggestionTooltip()));
    }
}
