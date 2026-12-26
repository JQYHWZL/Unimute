// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/RegisterSpawnPlacementsEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.event.IModBusEvent;
public class RegisterSpawnPlacementsEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.class_1299<?>, MergedSpawnPredicate<?>> map;

    
    public RegisterSpawnPlacementsEvent(Map<net.minecraft.class_1299<?>, MergedSpawnPredicate<?>> map) {
        this.map = map;
    }

    
    public <T extends net.minecraft.class_1297> void register(net.minecraft.class_1299<T> entityType, net.minecraft.class_1317.class_4306<T> predicate) {
        register(entityType, null, null, predicate, Operation.OR);
    }

    
    public <T extends net.minecraft.class_1297> void register(net.minecraft.class_1299<T> entityType, net.minecraft.class_1317.class_4306<T> predicate, Operation operation) {
        register(entityType, null, null, predicate, operation);
    }

    
    @SuppressWarnings("unchecked")
    public <T extends net.minecraft.class_1297> void register(net.minecraft.class_1299<T> entityType,  net.minecraft.class_9168 placementType,  net.minecraft.class_2902.class_2903 heightmap, net.minecraft.class_1317.class_4306<T> predicate, Operation operation) {
        if (!map.containsKey(entityType)) {
            if (placementType == null) {
                throw new NullPointerException("Registering a new Spawn net.minecraft.class_799.class_5826 requires a nonnull placement type! net.minecraft.class_1297 Type: " + net.minecraft.class_7923.field_41177.method_10221(entityType));
            }
            if (heightmap == null) {
                throw new NullPointerException("Registering a new Spawn net.minecraft.class_799.class_5826 requires a nonnull heightmap type! net.minecraft.class_1297 Type: " + net.minecraft.class_7923.field_41177.method_10221(entityType));
            }
            map.put(entityType, new MergedSpawnPredicate<>(predicate, placementType, heightmap));
        } else {
            if (operation != Operation.REPLACE && (heightmap != null || placementType != null)) {
                throw new IllegalStateException("Nonnull heightmap types or spawn placement types may only be used with the REPLACE operation. net.minecraft.class_1297 Type: " + net.minecraft.class_7923.field_41177.method_10221(entityType));
            }
            ((MergedSpawnPredicate<T>) map.get(entityType)).merge(operation, predicate, placementType, heightmap);
        }
    }

    public enum Operation {
        
        AND,
        
        OR,
        
        REPLACE
    }

    public static class MergedSpawnPredicate<T extends net.minecraft.class_1297> {
        private final net.minecraft.class_1317.class_4306<T> originalPredicate;
        private final List<net.minecraft.class_1317.class_4306<T>> orPredicates;
        private final List<net.minecraft.class_1317.class_4306<T>> andPredicates;
        
        private net.minecraft.class_1317.class_4306<T> replacementPredicate;
        private net.minecraft.class_9168 spawnType;
        private net.minecraft.class_2902.class_2903 heightmapType;

        public MergedSpawnPredicate(net.minecraft.class_1317.class_4306<T> originalPredicate, net.minecraft.class_9168 spawnType, net.minecraft.class_2902.class_2903 heightmapType) {
            this.originalPredicate = originalPredicate;
            this.orPredicates = new ArrayList<>();
            this.andPredicates = new ArrayList<>();
            this.replacementPredicate = null;
            this.spawnType = spawnType;
            this.heightmapType = heightmapType;
        }

        public net.minecraft.class_9168 getSpawnType() {
            return spawnType;
        }

        public net.minecraft.class_2902.class_2903 getHeightmapType() {
            return heightmapType;
        }

        private void merge(Operation operation, net.minecraft.class_1317.class_4306<T> predicate,  net.minecraft.class_9168 spawnType,  net.minecraft.class_2902.class_2903 heightmapType) {
            if (operation == Operation.AND) {
                andPredicates.add(predicate);
            } else if (operation == Operation.OR) {
                orPredicates.add(predicate);
            } else if (operation == Operation.REPLACE) {
                replacementPredicate = predicate;
                if (spawnType != null) {
                    this.spawnType = spawnType;
                }
                if (heightmapType != null) {
                    this.heightmapType = heightmapType;
                }
            }
        }

        
        public net.minecraft.class_1317.class_4306<T> build() {
            if (replacementPredicate != null) {
                return replacementPredicate;
            }
            final var original = originalPredicate;

            final net.minecraft.class_1317.class_4306<T> compiledOrPredicate = (entityType, level, spawnType, pos, random) -> {
                if (original.test(entityType, level, spawnType, pos, random)) {
                    return true;
                }
                for (net.minecraft.class_1317.class_4306<T> predicate : orPredicates) {
                    if (predicate.test(entityType, level, spawnType, pos, random)) {
                        return true;
                    }
                }
                return false;
            };

            final net.minecraft.class_1317.class_4306<T> compiledAndPredicate = (entityType, level, spawnType, pos, random) -> {
                if (!compiledOrPredicate.test(entityType, level, spawnType, pos, random)) {
                    return false;
                }
                for (net.minecraft.class_1317.class_4306<T> predicate : andPredicates) {
                    if (!predicate.test(entityType, level, spawnType, pos, random)) {
                        return false;
                    }
                }
                return true;
            };

            return compiledAndPredicate;
        }
    }
}
