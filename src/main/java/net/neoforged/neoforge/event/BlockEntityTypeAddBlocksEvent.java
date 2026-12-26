// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/BlockEntityTypeAddBlocksEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public class BlockEntityTypeAddBlocksEvent extends Event implements IModBusEvent {
    private final Function<net.minecraft.class_2591<?>, ? extends Class<?>> memoizedCommonSuperClass = net.minecraft.class_156.method_34866((net.minecraft.class_2591<?> blockEntityType) -> getCommonSuperClassForExistingValidBlocks(blockEntityType.field_19315));

    public BlockEntityTypeAddBlocksEvent() {}

    
    public void modify(net.minecraft.class_2591<?> blockEntityType, net.minecraft.class_2248... blocksToAdd) {
        if (blocksToAdd.length == 0) {
            return;
        }

        Set<net.minecraft.class_2248> currentValidBlocks = new HashSet<>(blockEntityType.field_19315);

        for (net.minecraft.class_2248 block : blocksToAdd) {
            addValidBlock(block, memoizedCommonSuperClass.apply(blockEntityType), currentValidBlocks);
        }

        blockEntityType.field_19315.clear();
        blockEntityType.field_19315.addAll(currentValidBlocks);
    }

    
    public void modify(net.minecraft.class_5321<net.minecraft.class_2591<?>> blockEntityTypeKey, net.minecraft.class_2248... blocksToAdd) {
        net.minecraft.class_7923.field_41181.method_31189(blockEntityTypeKey)
                .ifPresent(blockEntityType -> modify(blockEntityType, blocksToAdd));
    }

    
    public void modify(BiPredicate<net.minecraft.class_5321<net.minecraft.class_2591<?>>, net.minecraft.class_2591<?>> blockEntityTypeToMatch, net.minecraft.class_2248... blocksToAdd) {
        for (Map.Entry<net.minecraft.class_5321<net.minecraft.class_2591<?>>, net.minecraft.class_2591<?>> blockEntityTypeEntry : net.minecraft.class_7923.field_41181.method_29722()) {
            if (blockEntityTypeToMatch.test(blockEntityTypeEntry.getKey(), blockEntityTypeEntry.getValue())) {
                modify(blockEntityTypeEntry.getValue(), blocksToAdd);
            }
        }
    }

    private void addValidBlock(net.minecraft.class_2248 block,  Class<?> baseClass, Set<net.minecraft.class_2248> currentValidBlocks) {
        if (baseClass == null || baseClass.isAssignableFrom(block.getClass())) {
            currentValidBlocks.add(block);
        } else {
            throw new IllegalArgumentException("Given block " + block + " does not derive from existing valid block's common superclass of " + baseClass);
        }
    }

    
    private Class<?> getCommonSuperClassForExistingValidBlocks(Set<net.minecraft.class_2248> validBlocks) {
        Class<?> calculatedBaseClass = null;

        for (net.minecraft.class_2248 existingBlock : validBlocks) {
            if (calculatedBaseClass != null) {
                calculatedBaseClass = findClosestCommonSuper(calculatedBaseClass, existingBlock.getClass());
            } else {
                calculatedBaseClass = existingBlock.getClass();
            }
        }

        return calculatedBaseClass;
    }

    private static Class<?> findClosestCommonSuper(Class<?> superClass, Class<?> childClass) {
        while (!superClass.isAssignableFrom(childClass)) {
            superClass = superClass.getSuperclass();
        }
        return superClass;
    }
}
