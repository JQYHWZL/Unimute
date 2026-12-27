package net.minecraftforge.common.crafting.conditions;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.class_2378;
import net.minecraft.class_2960;
import net.minecraft.class_3505;
import net.minecraft.class_5321;
import net.minecraft.class_6880;

/**
 * 上游 Forge 47.4.28 的 {@code ConditionContext}：用 {@code TagManager} 给条件求值提供标签视图。
 *
 * <p>语义与上游一致：第一次取某注册表标签时把 {@code tagManager.getResult()} 整批读出来放进缓存
 * （{@code IdentityHashMap}）；标签还没加载好（结果为空）时抛 {@code IllegalStateException("Tags have not been loaded yet.")}。
 */
public class ConditionContext implements ICondition.IContext {

    private final class_3505 tagManager;
    private Map<class_5321<?>, Map<class_2960, Collection<class_6880<?>>>> loadedTags;

    public ConditionContext(class_3505 tagManager) {
        this.tagManager = tagManager;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public <T> Map<class_2960, Collection<class_6880<T>>> getAllTags(class_5321<? extends class_2378<T>> registry) {
        if (loadedTags == null) {
            List<class_3505.class_6863<?>> tags = tagManager.method_40096();
            if (tags.isEmpty()) {
                throw new IllegalStateException("Tags have not been loaded yet.");
            }
            loadedTags = new IdentityHashMap<>();
            for (class_3505.class_6863 loadResult : tags) {
                Map<class_2960, Collection<? extends class_6880<?>>> map = Collections.unmodifiableMap(loadResult.comp_329());
                loadedTags.put(loadResult.comp_328(), (Map) map);
            }
        }
        return (Map) loadedTags.getOrDefault(registry, Collections.emptyMap());
    }
}
