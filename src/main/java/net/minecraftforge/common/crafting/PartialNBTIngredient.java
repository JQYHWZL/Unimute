/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.common.crafting;

import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.class_1792;
import net.minecraft.class_1799;
import net.minecraft.class_1856;
import net.minecraft.class_1935;
import net.minecraft.class_2105;
import net.minecraft.class_2487;
import net.minecraft.class_2540;
import net.minecraft.class_3518;
import net.minecraftforge.common.extensions.IForgeFriendlyByteBuf;
import net.minecraftforge.common.extensions.IForgeItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 上游 Forge 47.4.28 的 {@code PartialNBTIngredient}：物品 + **部分** NBT 匹配的材料
 * （输入槽的堆叠要包含给定 NBT 的全部键值，用 {@code NbtPredicate} 判）。
 *
 * <p>语义按上游：构造时把 items 与 nbt 建好；{@code test} 判物品在集合里且
 * {@code NbtPredicate(nbt).matches(输入堆叠的 shareTag)}；{@code isSimple} 恒 false；
 * 序列化器按 {@code item}/{@code items} 两个二选一的键写 JSON、按 id 列表 + NBT 读写网络包。
 */
public class PartialNBTIngredient extends AbstractIngredient {

    private final Set<class_1792> items;
    private final class_2487 nbt;
    private final class_2105 predicate;

    protected PartialNBTIngredient(Set<class_1792> items, class_2487 nbt) {
        super(items.stream().map(item -> {
            class_1799 stack = new class_1799(item);
            stack.method_7980(nbt.method_10553());
            return new class_1856.class_1857(stack);
        }));
        if (items.isEmpty()) {
            throw new IllegalArgumentException("Cannot create a PartialNBTIngredient with no items");
        }
        this.items = Collections.unmodifiableSet(items);
        this.nbt = nbt;
        this.predicate = new class_2105(nbt);
    }

    public static PartialNBTIngredient of(class_2487 nbt, class_1935... items) {
        return new PartialNBTIngredient(
                Arrays.stream(items).map(class_1935::method_8389).collect(Collectors.toSet()), nbt);
    }

    public static PartialNBTIngredient of(class_1935 item, class_2487 nbt) {
        return new PartialNBTIngredient(Set.of(item.method_8389()), nbt);
    }

    @Override
    public boolean test(@Nullable class_1799 input) {
        if (input == null) {
            return false;
        }
        return this.items.contains(input.method_7909())
                && this.predicate.method_9077(((IForgeItemStack) (Object) input).getShareTag());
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
        if (this.items.size() == 1) {
            json.addProperty("item", ForgeRegistries.ITEMS.getKey(this.items.iterator().next()).toString());
        } else {
            JsonArray items = new JsonArray();
            this.items.stream().map(ForgeRegistries.ITEMS::getKey).sorted()
                    .forEach(name -> items.add(name.toString()));
            json.add("items", items);
        }
        json.addProperty("nbt", this.nbt.toString());
        return json;
    }

    /** 上游 {@code PartialNBTIngredient.Serializer}：JSON 与网络包的读写。 */
    public static class Serializer implements IIngredientSerializer<PartialNBTIngredient> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public PartialNBTIngredient parse(JsonObject json) {
            ImmutableSet<class_1792> items;
            if (json.has("item")) {
                items = ImmutableSet.of(CraftingHelper.getItem(class_3518.method_15265(json, "item"), true));
            } else if (json.has("items")) {
                ImmutableSet.Builder<class_1792> builder = ImmutableSet.builder();
                JsonArray itemArray = class_3518.method_15261(json, "items");
                for (int i = 0; i < itemArray.size(); i++) {
                    builder.add(CraftingHelper.getItem(
                            class_3518.method_15287(itemArray.get(i), "items[" + i + "]"), true));
                }
                items = builder.build();
            } else {
                throw new JsonSyntaxException("Must set either 'item' or 'items'");
            }
            if (!json.has("nbt")) {
                throw new JsonSyntaxException("Missing nbt, expected to find a String or JsonObject");
            }
            class_2487 nbt = CraftingHelper.getNBT(json.get("nbt"));
            return new PartialNBTIngredient(items, nbt);
        }

        @Override
        public PartialNBTIngredient parse(class_2540 buffer) {
            Set<class_1792> items = Stream.generate(
                            () -> (class_1792) ((IForgeFriendlyByteBuf) (Object) buffer).readRegistryIdUnsafe(ForgeRegistries.ITEMS))
                    .limit(buffer.method_10816())
                    .collect(Collectors.toSet());
            class_2487 nbt = buffer.method_10798();
            return new PartialNBTIngredient(items, Objects.requireNonNull(nbt));
        }

        @Override
        public void write(class_2540 buffer, PartialNBTIngredient ingredient) {
            buffer.method_10804(ingredient.items.size());
            for (class_1792 item : ingredient.items) {
                ((IForgeFriendlyByteBuf) (Object) buffer).writeRegistryIdUnsafe(ForgeRegistries.ITEMS, item);
            }
            buffer.method_10794(ingredient.nbt);
        }
    }
}
