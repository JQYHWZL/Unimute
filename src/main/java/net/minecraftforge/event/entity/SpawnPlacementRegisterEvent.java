package net.minecraftforge.event.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.class_1297;
import net.minecraft.class_1299;
import net.minecraft.class_1317;
import net.minecraft.class_1317;
import net.minecraft.class_2902;

/**
 * 机械移植自 forge-1.20.1-47.4.28-sources.jar 的 SpawnPlacementRegisterEvent.java：
 * 去掉注释、类名换成 intermediary（对着 libs/minecraft-1.20.1-intermediary.jar 编），成员签名与方法体保持上游语义未改。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class SpawnPlacementRegisterEvent extends Event implements IModBusEvent
{
    private final Map<class_1299<?>, MergedSpawnPredicate<?>> map;

    public SpawnPlacementRegisterEvent(Map<class_1299<?>, MergedSpawnPredicate<?>> map)
    {
        this.map = map;
    }

    public <T extends class_1297> void register(class_1299<T> entityType, class_1317.class_4306<T> predicate)
    {
        register(entityType, null, null, predicate, Operation.OR);
    }

    public <T extends class_1297> void register(class_1299<T> entityType, class_1317.class_4306<T> predicate, Operation operation)
    {
        register(entityType, null, null, predicate, operation);
    }

    public <T extends class_1297> void register(class_1299<T> entityType, class_1317.class_1319 placementType, class_2902.class_2903 heightmap, class_1317.class_4306<T> predicate, Operation operation)
    {
        if (!map.containsKey(entityType))
        {
            if (placementType == null)
            {
                throw new NullPointerException("Registering a new Spawn Predicate requires a nonnull placement type! class_1297 Type: " + ForgeRegistries.ENTITY_TYPES.getKey(entityType));
            }
            if (heightmap == null)
            {
                throw new NullPointerException("Registering a new Spawn Predicate requires a nonnull heightmap type! class_1297 Type: "+ ForgeRegistries.ENTITY_TYPES.getKey(entityType));
            }
            map.put(entityType, new MergedSpawnPredicate<>(predicate, placementType, heightmap));
        }
        else
        {
            if (operation != Operation.REPLACE && (heightmap != null || placementType != null))
            {
                throw new IllegalStateException("Nonnull heightmap types or spawn placement types may only be used with the REPLACE operation. class_1297 Type: "+ ForgeRegistries.ENTITY_TYPES.getKey(entityType));
            }
            ((MergedSpawnPredicate<T>) map.get(entityType)).merge(operation, predicate, placementType, heightmap);
        }
    }

    public enum Operation
    {

        AND,

        OR,

        REPLACE
    }

    public static class MergedSpawnPredicate<T extends class_1297>
    {
        private final class_1317.class_4306<T> originalPredicate;
        private final List<class_1317.class_4306<T>> orPredicates;
        private final List<class_1317.class_4306<T>> andPredicates;
        private class_1317.class_4306<T> replacementPredicate;
        private class_1317.class_1319 spawnType;
        private class_2902.class_2903 heightmapType;

        public MergedSpawnPredicate(class_1317.class_4306<T> originalPredicate, class_1317.class_1319 spawnType, class_2902.class_2903 heightmapType)
        {
            this.originalPredicate = originalPredicate;
            this.orPredicates = new ArrayList<>();
            this.andPredicates = new ArrayList<>();
            this.replacementPredicate = null;
            this.spawnType = spawnType;
            this.heightmapType = heightmapType;
        }

        public class_1317.class_1319 getSpawnType()
        {
            return spawnType;
        }

        public class_2902.class_2903 getHeightmapType()
        {
            return heightmapType;
        }

        private void merge(Operation operation, class_1317.class_4306<T> predicate, class_1317.class_1319 spawnType, class_2902.class_2903 heightmapType)
        {
            if (operation == Operation.AND)
            {
                andPredicates.add(predicate);
            }
            else if (operation == Operation.OR)
            {
                orPredicates.add(predicate);
            }
            else if (operation == Operation.REPLACE)
            {
                replacementPredicate = predicate;
                if (spawnType != null)
                {
                    this.spawnType = spawnType;
                }
                if (heightmapType != null)
                {
                    this.heightmapType = heightmapType;
                }
            }
        }

        public class_1317.class_4306<T> build()
        {
            if (replacementPredicate != null)
            {
                return replacementPredicate;
            }
            final var original = originalPredicate;

            final class_1317.class_4306<T> compiledOrPredicate = (entityType, level, spawnType, pos, random) -> {
                if (original.test(entityType, level, spawnType, pos, random))
                {
                    return true;
                }
                for (class_1317.class_4306<T> predicate : orPredicates)
                {
                    if (predicate.test(entityType, level, spawnType, pos, random))
                    {
                        return true;
                    }
                }
                return false;
            };

            final class_1317.class_4306<T> compiledAndPredicate = (entityType, level, spawnType, pos, random) -> {
                if (!compiledOrPredicate.test(entityType, level, spawnType, pos, random))
                {
                    return false;
                }
                for (class_1317.class_4306<T> predicate : andPredicates)
                {
                    if (!predicate.test(entityType, level, spawnType, pos, random))
                    {
                        return false;
                    }
                }
                return true;
            };

            return compiledAndPredicate;
        }
    }

    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    public SpawnPlacementRegisterEvent(java.util.Map a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.entity.SpawnPlacementRegisterEvent#<init>(Ljava/util/Map;)V");
    }
    // endregion generated by tools/shim-gen
}
