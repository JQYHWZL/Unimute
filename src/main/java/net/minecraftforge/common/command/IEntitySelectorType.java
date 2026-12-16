package net.minecraftforge.common.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.class_2300;
import net.minecraft.class_2303;
import net.minecraft.class_2561;

/**
 * 自定义实体选择器类型（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.common.command.IEntitySelectorType}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -s '…IEntitySelectorType'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：两个抽象成员，<b>全部声明</b>。
 * {@code build} 拿解析器上下文（{@code class_2303}）造选择器（{@code class_2300}），
 * {@code getSuggestionTooltip} 是补全提示里那行说明（{@code class_2561}）。
 */
public interface IEntitySelectorType {

    class_2300 build(class_2303 parser) throws CommandSyntaxException;

    class_2561 getSuggestionTooltip();
}
