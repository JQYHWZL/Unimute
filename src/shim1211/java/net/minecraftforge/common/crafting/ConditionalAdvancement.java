package net.minecraftforge.common.crafting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.class_161;
import net.minecraft.class_2444;
import net.minecraft.class_3518;
import net.minecraftforge.common.crafting.conditions.ICondition;
import org.jetbrains.annotations.Nullable;

/**
 * 上游 Forge 47.4.28 的 {@code ConditionalAdvancement}：按条件挑一条进度的数据生成器输出
 * （{@code ConditionalRecipe} 用它给「条件配方」造进度）。
 *
 * <p>语义与上游一致：{@code processConditional} 优先读 {@code advancements} 数组，逐项跑
 * {@code conditions} 并返回第一条成立项的 {@code advancement} Json；没有该键时退化为「整份 json 带
 * {@code conditions}，成立即返回原 json，不成立返回 null」。{@code Builder} 的条件/进度成对记录，
 * {@code write()} 之后锁定（再改抛 {@code IllegalStateException}）。
 */
public class ConditionalAdvancement {

    public static Builder builder() {
        return new Builder();
    }

    @Nullable
    public static JsonObject processConditional(JsonObject json, ICondition.IContext context) {
        JsonArray entries = class_3518.method_15292(json, "advancements", null);
        if (entries == null) {
            return CraftingHelper.processConditions(json, "conditions", context) ? json : null;
        }
        int idx = 0;
        for (JsonElement ele : entries) {
            if (!ele.isJsonObject()) {
                throw new JsonSyntaxException("Invalid advancement entry at index " + idx + " Must be JsonObject");
            }
            if (CraftingHelper.processConditions(
                    class_3518.method_15261(ele.getAsJsonObject(), "conditions"), context)) {
                return class_3518.method_15296(ele.getAsJsonObject(), "advancement");
            }
            idx++;
        }
        return null;
    }

    public static class Builder {
        private final List<ICondition[]> conditions = new ArrayList<>();
        private final List<Supplier<JsonElement>> advancements = new ArrayList<>();
        private final List<ICondition> currentConditions = new ArrayList<>();
        private boolean locked;

        public Builder addCondition(ICondition condition) {
            if (locked) {
                throw new IllegalStateException("Attempted to modify finished builder");
            }
            currentConditions.add(condition);
            return this;
        }

        public Builder addAdvancement(Consumer<Consumer<class_161.class_162>> callable) {
            if (locked) {
                throw new IllegalStateException("Attempted to modify finished builder");
            }
            callable.accept(this::addAdvancement);
            return this;
        }

        public Builder addAdvancement(class_161.class_162 advancement) {
            return addAdvancement(() -> advancement.method_698());
        }

        public Builder addAdvancement(class_2444 fromRecipe) {
            return addAdvancement(() -> fromRecipe.method_10415());
        }

        private Builder addAdvancement(Supplier<JsonElement> jsonSupplier) {
            if (locked) {
                throw new IllegalStateException("Attempted to modify finished builder");
            }
            if (currentConditions.isEmpty()) {
                throw new IllegalStateException("Can not add a advancement with no conditions.");
            }
            conditions.add(currentConditions.toArray(new ICondition[currentConditions.size()]));
            advancements.add(jsonSupplier);
            currentConditions.clear();
            return this;
        }

        public JsonObject write() {
            if (!locked) {
                if (!currentConditions.isEmpty()) {
                    throw new IllegalStateException("Invalid builder state: Orphaned conditions");
                }
                if (advancements.isEmpty()) {
                    throw new IllegalStateException("Invalid builder state: No Advancements");
                }
                locked = true;
            }
            JsonObject json = new JsonObject();
            JsonArray array = new JsonArray();
            json.add("advancements", array);
            for (int x = 0; x < conditions.size(); x++) {
                JsonObject holder = new JsonObject();
                JsonArray conds = new JsonArray();
                for (ICondition c : conditions.get(x)) {
                    conds.add(CraftingHelper.serialize(c));
                }
                holder.add("conditions", conds);
                holder.add("advancement", advancements.get(x).get());
                array.add(holder);
            }
            return json;
        }
            // region forge1211gen net/minecraftforge/common/crafting/ConditionalAdvancement$Builder
        public com.google.gson.JsonObject build(net.minecraft.class_7225.class_7874 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Builder#build(Lnet/minecraft/class_7225$class_7874;)Lcom/google/gson/JsonObject;");
        }
        // endregion forge1211gen
            // region forge1211gen2 net/minecraftforge/common/crafting/ConditionalAdvancement$Builder
        public net.minecraftforge.common.crafting.ConditionalAdvancement.Builder advancement(com.google.gson.JsonObject a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Builder#advancement(Lcom/google/gson/JsonObject;)Lnet/minecraftforge/common/crafting/ConditionalAdvancement$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalAdvancement.Builder advancement(java.util.function.Consumer a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Builder#advancement(Ljava/util/function/Consumer;)Lnet/minecraftforge/common/crafting/ConditionalAdvancement$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalAdvancement.Builder advancement(net.minecraft.class_161.class_162 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Builder#advancement(Lnet/minecraft/class_161$class_162;)Lnet/minecraftforge/common/crafting/ConditionalAdvancement$Builder;");
        }
        public net.minecraftforge.common.crafting.ConditionalAdvancement.Builder condition(net.minecraftforge.common.crafting.conditions.ICondition a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Builder#condition(Lnet/minecraftforge/common/crafting/conditions/ICondition;)Lnet/minecraftforge/common/crafting/ConditionalAdvancement$Builder;");
        }
        // endregion forge1211gen2
    }
public static class Adv {
    public net.minecraft.class_161 adv() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#adv()Lnet/minecraft/class_161;");
    }
    public net.minecraftforge.common.crafting.conditions.ICondition condition() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#condition()Lnet/minecraftforge/common/crafting/conditions/ICondition;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#hashCode()I");
    }
    public com.google.gson.JsonObject json() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#json()Lcom/google/gson/JsonObject;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.crafting.ConditionalAdvancement.Adv#toString()Ljava/lang/String;");
    }
}
}
