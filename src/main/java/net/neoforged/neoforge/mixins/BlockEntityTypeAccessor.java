package net.neoforged.neoforge.mixins;

import java.util.Set;

/** NeoForge 1.21.1 的方块实体类型访问器（对应上游 mixin accessor 面）。 */
public interface BlockEntityTypeAccessor {

    void neoforge$setValidBlocks(Set<net.minecraft.class_2248> validBlocks);
}
