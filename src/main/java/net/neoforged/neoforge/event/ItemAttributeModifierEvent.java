// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/ItemAttributeModifierEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import com.google.common.collect.ImmutableList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.neoforged.bus.api.Event;
public class ItemAttributeModifierEvent extends Event {
    private final net.minecraft.class_1799 stack;
    private final ItemAttributeModifiers defaultModifiers;
    private ItemAttributeModifiersBuilder builder;

    
    public ItemAttributeModifierEvent(net.minecraft.class_1799 stack, ItemAttributeModifiers defaultModifiers) {
        this.stack = stack;
        this.defaultModifiers = defaultModifiers;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return this.stack;
    }

    
    public ItemAttributeModifiers getDefaultModifiers() {
        return this.defaultModifiers;
    }

    
    public List<ItemAttributeModifiers.Entry> getModifiers() {
        return this.builder == null ? this.defaultModifiers.modifiers() : this.builder.getEntryView();
    }

    
    public boolean addModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, EquipmentSlotGroup slot) {
        return getBuilder().addModifier(attribute, modifier, slot);
    }

    
    public boolean removeModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_2960 id) {
        return getBuilder().removeModifier(attribute, id);
    }

    
    public void replaceModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, EquipmentSlotGroup slot) {
        getBuilder().replaceModifier(attribute, modifier, slot);
    }

    
    public boolean removeIf(Predicate<ItemAttributeModifiers.Entry> condition) {
        return getBuilder().removeIf(condition);
    }

    
    public boolean removeAllModifiersFor(net.minecraft.class_6880<net.minecraft.class_1320> attribute) {
        return getBuilder().removeIf(entry -> entry.attribute().equals(attribute));
    }

    
    public void clearModifiers() {
        getBuilder().clear();
    }

    
    public ItemAttributeModifiers build() {
        return this.builder == null ? this.defaultModifiers : this.builder.build(this.defaultModifiers.showInTooltip());
    }

    
    private ItemAttributeModifiersBuilder getBuilder() {
        if (this.builder == null) {
            this.builder = new ItemAttributeModifiersBuilder(this.defaultModifiers);
        }

        return this.builder;
    }

    
    private static class ItemAttributeModifiersBuilder {
        private List<ItemAttributeModifiers.Entry> entries;
        private Map<Key, ItemAttributeModifiers.Entry> entriesByKey;

        ItemAttributeModifiersBuilder(ItemAttributeModifiers defaultModifiers) {
            this.entries = new LinkedList<>();
            this.entriesByKey = new HashMap<>(defaultModifiers.modifiers().size());

            for (ItemAttributeModifiers.Entry entry : defaultModifiers.modifiers()) {
                entries.add(entry);
                entriesByKey.put(new Key(entry.attribute(), entry.modifier().id()), entry);
            }
        }

        
        List<ItemAttributeModifiers.Entry> getEntryView() {
            return Collections.unmodifiableList(this.entries);
        }

        
        boolean addModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, EquipmentSlotGroup slot) {
            Key key = new Key(attribute, modifier.id());
            if (entriesByKey.containsKey(key)) {
                return false;
            }

            ItemAttributeModifiers.Entry entry = new ItemAttributeModifiers.Entry(attribute, modifier, slot);
            entries.add(entry);
            entriesByKey.put(key, entry);
            return true;
        }

        
        boolean removeModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_2960 id) {
            ItemAttributeModifiers.Entry entry = entriesByKey.remove(new Key(attribute, id));

            if (entry != null) {
                entries.remove(entry);
                return true;
            }

            return false;
        }

        
        
        ItemAttributeModifiers.Entry replaceModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, EquipmentSlotGroup slot) {
            Key key = new Key(attribute, modifier.id());
            ItemAttributeModifiers.Entry entry = new ItemAttributeModifiers.Entry(attribute, modifier, slot);
            if (entriesByKey.containsKey(key)) {
                ItemAttributeModifiers.Entry previousEntry = entriesByKey.get(key);
                int index = entries.indexOf(previousEntry);
                if (index != -1) {
                    entries.set(index, entry);
                } else { 
                    entries.add(entry);
                }
                entriesByKey.put(key, entry);
                return previousEntry;
            } else {
                entries.add(entry);
                entriesByKey.put(key, entry);
                return null;
            }
        }

        
        boolean removeIf(Predicate<ItemAttributeModifiers.Entry> condition) {
            this.entries.removeIf(condition);
            return this.entriesByKey.values().removeIf(condition);
        }

        void clear() {
            this.entries.clear();
            this.entriesByKey.clear();
        }

        public ItemAttributeModifiers build(boolean showInTooltip) {
            return new ItemAttributeModifiers(ImmutableList.copyOf(this.entries), showInTooltip);
        }

        
        private static record Key(net.minecraft.class_6880<net.minecraft.class_1320> attr, net.minecraft.class_2960 id) {

        }
    }
}
