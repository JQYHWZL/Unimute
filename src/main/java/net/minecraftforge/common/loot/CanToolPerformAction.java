package net.minecraftforge.common.loot;

import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.Set;
import net.minecraft.class_169;
import net.minecraft.class_1799;
import net.minecraft.class_181;
import net.minecraft.class_47;
import net.minecraft.class_5335;
import net.minecraft.class_5341;
import net.minecraft.class_5342;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.extensions.IForgeItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.loot.CanToolPerformAction}：
 * 「掉落上下文里的工具能执行某个 {@code ToolAction}」的战利品条件。
 */
public class CanToolPerformAction implements class_5341 {

    public static final class_5342 LOOT_CONDITION_TYPE = new class_5342(new Serializer());

    final ToolAction action;

    public CanToolPerformAction(ToolAction action) {
        this.action = action;
    }

    @Override
    public class_5342 method_29325() {
        return LOOT_CONDITION_TYPE;
    }

    @Override
    public Set<class_169<?>> method_293() {
        return ImmutableSet.of(class_181.field_1229);
    }

    @Override
    public boolean test(class_47 lootContext) {
        class_1799 itemstack = (class_1799) lootContext.method_296(class_181.field_1229);
        return itemstack != null && ((IForgeItemStack) (Object) itemstack).canPerformAction(this.action);
    }

    public static class_5341.class_210 canToolPerformAction(ToolAction action) {
        return () -> new CanToolPerformAction(action);
    }

    /** 上游 {@code CanToolPerformAction.Serializer}：读写 {@code {"action": "<name>"}}。 */
    public static class Serializer implements class_5335<CanToolPerformAction> {

        @Override
        public void method_516(JsonObject json, CanToolPerformAction itemCondition,
                JsonSerializationContext context) {
            json.addProperty("action", itemCondition.action.name());
        }

        @Override
        public CanToolPerformAction method_517(JsonObject json, JsonDeserializationContext context) {
            return new CanToolPerformAction(ToolAction.get(json.get("action").getAsString()));
        }

        public void serialize(JsonObject json, CanToolPerformAction itemCondition,
                JsonSerializationContext context) {
            method_516(json, itemCondition, context);
        }

        public CanToolPerformAction deserialize(JsonObject json, JsonDeserializationContext context) {
            return method_517(json, context);
        }
    }
    // region forge1211gen net/minecraftforge/common/loot/CanToolPerformAction
    public static final com.mojang.serialization.MapCodec CODEC = null;
    public static final net.minecraft.class_5342 TYPE = null;
    // endregion forge1211gen
}
