// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/BuildCreativeModeTabContentsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet;
// `ObjectSortedSet` 是 fastutil 的顶层接口，上游有 import，移植时漏了。
import it.unimi.dsi.fastutil.objects.ObjectSortedSet;
import it.unimi.dsi.fastutil.objects.ObjectSortedSets;
public final class BuildCreativeModeTabContentsEvent extends Event implements IModBusEvent, net.minecraft.class_1761.class_7704 {
    private final net.minecraft.class_1761 tab;
    private final net.minecraft.class_1761.class_8128 parameters;
    private final InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> parentEntries;
    private final InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> searchEntries;
    private final net.minecraft.class_5321<net.minecraft.class_1761> tabKey;

    
    public BuildCreativeModeTabContentsEvent(net.minecraft.class_1761 tab, net.minecraft.class_5321<net.minecraft.class_1761> tabKey, net.minecraft.class_1761.class_8128 parameters, InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> parentEntries, InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> searchEntries) {
        this.tab = tab;
        this.tabKey = tabKey;
        this.parameters = parameters;
        this.parentEntries = parentEntries;
        this.searchEntries = searchEntries;
    }

    
    public net.minecraft.class_1761 getTab() {
        return this.tab;
    }

    
    public net.minecraft.class_5321<net.minecraft.class_1761> getTabKey() {
        return this.tabKey;
    }

    public net.minecraft.class_7699 getFlags() {
        return this.parameters.comp_1251();
    }

    public net.minecraft.class_1761.class_8128 getParameters() {
        return parameters;
    }

    public boolean hasPermissions() {
        return this.parameters.comp_1252();
    }

    
    public ObjectSortedSet<net.minecraft.class_1799> getParentEntries() {
        return ObjectSortedSets.unmodifiable(this.parentEntries);
    }

    
    public ObjectSortedSet<net.minecraft.class_1799> getSearchEntries() {
        return ObjectSortedSets.unmodifiable(this.searchEntries);
    }

    
    @Override
    public void method_45417(net.minecraft.class_1799 newEntry, net.minecraft.class_1761.class_7705 visibility) {
        assertStackCount(newEntry);

        if (isParentTab(visibility)) {
            assertNewEntryDoesNotAlreadyExists(parentEntries, newEntry);
            parentEntries.add(newEntry);
        }

        if (isSearchTab(visibility)) {
            assertNewEntryDoesNotAlreadyExists(searchEntries, newEntry);
            searchEntries.add(newEntry);
        }
    }

    
    public void insertAfter(net.minecraft.class_1799 existingEntry, net.minecraft.class_1799 newEntry, net.minecraft.class_1761.class_7705 visibility) {
        assertStackCount(newEntry);

        if (isParentTab(visibility)) {
            assertTargetExists(parentEntries, existingEntry);
            assertNewEntryDoesNotAlreadyExists(parentEntries, newEntry);
            parentEntries.addAfter(existingEntry, newEntry);
        }

        if (isSearchTab(visibility)) {
            assertTargetExists(searchEntries, existingEntry);
            assertNewEntryDoesNotAlreadyExists(searchEntries, newEntry);
            searchEntries.addAfter(existingEntry, newEntry);
        }
    }

    
    public void insertBefore(net.minecraft.class_1799 existingEntry, net.minecraft.class_1799 newEntry, net.minecraft.class_1761.class_7705 visibility) {
        assertStackCount(newEntry);

        if (isParentTab(visibility)) {
            assertTargetExists(parentEntries, existingEntry);
            assertNewEntryDoesNotAlreadyExists(parentEntries, newEntry);
            parentEntries.addBefore(existingEntry, newEntry);
        }

        if (isSearchTab(visibility)) {
            assertTargetExists(searchEntries, existingEntry);
            assertNewEntryDoesNotAlreadyExists(searchEntries, newEntry);
            searchEntries.addBefore(existingEntry, newEntry);
        }
    }

    
    public void insertFirst(net.minecraft.class_1799 newEntry, net.minecraft.class_1761.class_7705 visibility) {
        assertStackCount(newEntry);

        if (isParentTab(visibility)) {
            assertNewEntryDoesNotAlreadyExists(parentEntries, newEntry);
            parentEntries.addFirst(newEntry);
        }

        if (isSearchTab(visibility)) {
            assertNewEntryDoesNotAlreadyExists(searchEntries, newEntry);
            searchEntries.addFirst(newEntry);
        }
    }

    
    public void remove(net.minecraft.class_1799 existingEntry, net.minecraft.class_1761.class_7705 visibility) {
        if (isParentTab(visibility)) {
            parentEntries.remove(existingEntry);
        }

        if (isSearchTab(visibility)) {
            searchEntries.remove(existingEntry);
        }
    }

    static boolean isParentTab(net.minecraft.class_1761.class_7705 visibility) {
        return visibility == net.minecraft.class_1761.class_7705.field_40192 || visibility == net.minecraft.class_1761.class_7705.field_40191;
    }

    static boolean isSearchTab(net.minecraft.class_1761.class_7705 visibility) {
        return visibility == net.minecraft.class_1761.class_7705.field_40193 || visibility == net.minecraft.class_1761.class_7705.field_40191;
    }

    private void assertTargetExists(InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> setToCheck, net.minecraft.class_1799 existingEntry) {
        if (!setToCheck.contains(existingEntry)) {
            throw new IllegalArgumentException("Itemstack " + existingEntry + " does not exist in tab's list");
        }
    }

    private void assertNewEntryDoesNotAlreadyExists(InsertableLinkedOpenCustomHashSet<net.minecraft.class_1799> setToCheck, net.minecraft.class_1799 newEntry) {
        if (setToCheck.contains(newEntry)) {
            throw new IllegalArgumentException("Itemstack " + newEntry + " already exists in the tab's list");
        }
    }

    private static void assertStackCount(net.minecraft.class_1799 newEntry) {
        if (newEntry.method_7947() != 1) {
            throw new IllegalArgumentException("The stack count must be 1 for " + newEntry);
        }
    }
}
