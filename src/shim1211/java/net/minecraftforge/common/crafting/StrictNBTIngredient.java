/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.common.crafting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.stream.Stream;
import net.minecraft.class_1799;
import net.minecraft.class_1856;
import net.minecraft.class_2540;
import net.minecraftforge.common.extensions.IForgeItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 上游 Forge 47.4.28 的 {@code StrictNBTIngredient}：物品 + **完整**堆叠匹配的材料
 * （物品、损伤值、count 与 shareTag 全部相等才算匹配）。
 *
 * <p>序列化：JSON 写 {@code item}/{@code count}（有 NBT 时再写 {@code nbt}）；
 * 网络包直接读写整个 {@code ItemStack}。
 */
public class StrictNBTIngredient extends AbstractIngredient {

    private final class_1799 stack;

    protected StrictNBTIngredient(class_1799 stack) {
        super(Stream.of(new class_1856.class_1857(stack)));
        this.stack = stack;
    }

    public static StrictNBTIngredient of(class_1799 stack) {
        return new StrictNBTIngredient(stack);
    }

    @Override
    public boolean test(@Nullable class_1799 input) {
        if (input == null) {
            return false;
        }
        return this.stack.method_7909() == input.method_7909()
                && this.stack.method_7919() == input.method_7919()
                && ((IForgeItemStack) (Object) this.stack).areShareTagsEqual(input);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IIngredientSerializer<? extends class_1856> serializer() {
        return Serializer.INSTANCE;
    }

    public net.minecraftforge.common.crafting.IIngredientSerializer getSerializer() {
        return Serializer.INSTANCE;
    }

    @Override
    public JsonElement method_8089() {
        JsonObject json = new JsonObject();
        json.addProperty("type", CraftingHelper.getID(Serializer.INSTANCE).toString());
        json.addProperty("item", ForgeRegistries.ITEMS.getKey(this.stack.method_7909()).toString());
        json.addProperty("count", this.stack.method_7947());
        if (this.stack.method_7985()) {
            json.addProperty("nbt", this.stack.method_7969().toString());
        }
        return json;
    }

    /** 上游 {@code StrictNBTIngredient.Serializer}：JSON 与网络包的读写。 */
    public static class Serializer implements IIngredientSerializer<StrictNBTIngredient> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public StrictNBTIngredient parse(class_2540 buffer) {
            return new StrictNBTIngredient(buffer.method_10819());
        }

        @Override
        public StrictNBTIngredient parse(JsonObject json) {
            return new StrictNBTIngredient(CraftingHelper.getItemStack(json, true));
        }

        @Override
        public void write(class_2540 buffer, StrictNBTIngredient ingredient) {
            buffer.method_10793(ingredient.stack);
        }
    }
}
