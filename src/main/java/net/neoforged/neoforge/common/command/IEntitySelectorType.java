// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/common/command/IEntitySelectorType.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.common.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.function.Predicate;
public interface IEntitySelectorType {
    
    net.minecraft.class_2300 build(net.minecraft.class_2303 parser) throws CommandSyntaxException;

    
    net.minecraft.class_2561 getSuggestionTooltip();
}
