package net.minecraftforge.common.crafting;

import java.util.function.Consumer;
import net.minecraft.class_1860;
import net.minecraft.class_1865;
import net.minecraft.class_2960;
import net.minecraft.class_8790;
import net.minecraft.class_8779;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.registries.ObjectHolder;

/**
 * 上游 Forge 52.1.20 的 {@code ConditionalRecipe}（1.21.1 线覆盖层）。
 *
 * <p>1.21.1 的配方流水线改成了 {@code RecipeOutput}（{@code class_8790}）+ {@code AdvancementHolder}
 * （{@code class_8779}），1.20.1 的 {@code FinishedRecipe}（{@code class_2444}）已删除。这里只保
 * 1.21.1 上游的声明面（{@code Builder} 的 condition/mainCondition/recipe/save/advancement），
 * 语义未实现即抛 {@code SHIM_MEMBER_UNIMPLEMENTED}，不返回假值。
 */
public class ConditionalRecipe {

    @ObjectHolder(registryName = "recipe_serializer", value = "forge:conditional")
    public static final class_1865<class_1860<?>> SERIALZIER = null;

    public static Builder builder() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 的 ConditionalRecipe.builder()，语义未实现");
    }

    public static class Builder {

        public Builder condition(ICondition condition) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#condition，语义未实现");
        }

        public Builder mainCondition(ICondition condition) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#mainCondition，语义未实现");
        }

        public Builder recipe(Consumer<Consumer<Object>> recipe) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#recipe(Consumer)，语义未实现");
        }

        public Builder recipe(class_2960 id, class_1860<?> recipe, class_8790 output) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#recipe(ResourceLocation,Recipe,RecipeOutput)，语义未实现");
        }

        public Builder advancement(class_2960 id) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#advancement，语义未实现");
        }

        public void save(class_8790 output, String namespace, String path) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#save(RecipeOutput,String,String)，语义未实现");
        }

        public void save(class_8790 output, class_2960 id) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#save(RecipeOutput,ResourceLocation)，语义未实现");
        }

        public Builder addCondition(ICondition condition) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.Builder#addCondition（1.20.1 形态），语义未实现");
        }
    }

    /** 1.21.1 上游的进度持有者引用（占位声明，语义未实现）。 */
    public static class InnerAdvancement {
        public class_8779 advancement() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.InnerAdvancement#advancement，语义未实现");
        }

        public ICondition condition() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalRecipe.InnerAdvancement#condition，语义未实现");
        }
    }
}
