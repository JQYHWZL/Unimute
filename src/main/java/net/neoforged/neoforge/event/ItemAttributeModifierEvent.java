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
    private final net.minecraft.class_9285 defaultModifiers;
    private ItemAttributeModifiersBuilder builder;

    
    public ItemAttributeModifierEvent(net.minecraft.class_1799 stack, net.minecraft.class_9285 defaultModifiers) {
        this.stack = stack;
        this.defaultModifiers = defaultModifiers;
    }

    
    public net.minecraft.class_1799 getItemStack() {
        return this.stack;
    }

    
    public net.minecraft.class_9285 getDefaultModifiers() {
        return this.defaultModifiers;
    }

    
    public List<net.minecraft.class_9285.class_9287> getModifiers() {
        return this.builder == null ? this.defaultModifiers.comp_2393() : this.builder.getEntryView();
    }

    
    public boolean addModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, net.minecraft.class_9274 slot) {
        return getBuilder().addModifier(attribute, modifier, slot);
    }

    
    public boolean removeModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_2960 id) {
        return getBuilder().removeModifier(attribute, id);
    }

    
    public void replaceModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, net.minecraft.class_9274 slot) {
        getBuilder().replaceModifier(attribute, modifier, slot);
    }

    
    public boolean removeIf(java.util.function.Predicate<net.minecraft.class_9285.class_9287> condition) {
        return getBuilder().removeIf(condition);
    }

    
    public boolean removeAllModifiersFor(net.minecraft.class_6880<net.minecraft.class_1320> attribute) {
        return getBuilder().removeIf(entry -> entry.comp_2395().equals(attribute));
    }

    
    public void clearModifiers() {
        getBuilder().clear();
    }

    
    public net.minecraft.class_9285 build() {
        return this.builder == null ? this.defaultModifiers : this.builder.build(this.defaultModifiers.comp_2394());
    }

    
    private ItemAttributeModifiersBuilder getBuilder() {
        if (this.builder == null) {
            this.builder = new ItemAttributeModifiersBuilder(this.defaultModifiers);
        }

        return this.builder;
    }

    
    private static class ItemAttributeModifiersBuilder {
        private List<net.minecraft.class_9285.class_9287> entries;
        private Map<Key, net.minecraft.class_9285.class_9287> entriesByKey;

        ItemAttributeModifiersBuilder(net.minecraft.class_9285 defaultModifiers) {
            this.entries = new LinkedList<>();
            this.entriesByKey = new HashMap<>(defaultModifiers.comp_2393().size());

            for (net.minecraft.class_9285.class_9287 entry : defaultModifiers.comp_2393()) {
                entries.add(entry);
                entriesByKey.put(new Key(entry.comp_2395(), entry.comp_2396().comp_2447()), entry);
            }
        }

        
        List<net.minecraft.class_9285.class_9287> getEntryView() {
            return Collections.unmodifiableList(this.entries);
        }

        
        boolean addModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, net.minecraft.class_9274 slot) {
            Key key = new Key(attribute, modifier.comp_2447());
            if (entriesByKey.containsKey(key)) {
                return false;
            }

            net.minecraft.class_9285.class_9287 entry = new net.minecraft.class_9285.class_9287(attribute, modifier, slot);
            entries.add(entry);
            entriesByKey.put(key, entry);
            return true;
        }

        
        boolean removeModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_2960 id) {
            net.minecraft.class_9285.class_9287 entry = entriesByKey.remove(new Key(attribute, id));

            if (entry != null) {
                entries.remove(entry);
                return true;
            }

            return false;
        }

        
        
        net.minecraft.class_9285.class_9287 replaceModifier(net.minecraft.class_6880<net.minecraft.class_1320> attribute, net.minecraft.class_1322 modifier, net.minecraft.class_9274 slot) {
            Key key = new Key(attribute, modifier.comp_2447());
            net.minecraft.class_9285.class_9287 entry = new net.minecraft.class_9285.class_9287(attribute, modifier, slot);
            if (entriesByKey.containsKey(key)) {
                net.minecraft.class_9285.class_9287 previousEntry = entriesByKey.get(key);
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

        
        boolean removeIf(java.util.function.Predicate<net.minecraft.class_9285.class_9287> condition) {
            this.entries.removeIf(condition);
            return this.entriesByKey.values().removeIf(condition);
        }

        void clear() {
            this.entries.clear();
            this.entriesByKey.clear();
        }

        public net.minecraft.class_9285 build(boolean showInTooltip) {
            return new net.minecraft.class_9285(ImmutableList.copyOf(this.entries), showInTooltip);
        }

        
        private static record Key(net.minecraft.class_6880<net.minecraft.class_1320> attr, net.minecraft.class_2960 id) {

        }
    }
}
