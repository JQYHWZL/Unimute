package net.minecraftforge.common.crafting;

import com.google.gson.JsonObject;
import net.minecraft.class_1856;
import net.minecraft.class_2540;

/**
 * 原版 {@code Ingredient} 的序列化器（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类；
 * {@code javap -p -c} 对齐：单例 {@code INSTANCE}、三个成员分别转交给原版的
 * {@code Ingredient.fromNetwork}/{@code Ingredient.fromJson}/{@code Ingredient#toNetwork}）。
 *
 * <p><b>已实现</b>：{@link #INSTANCE}、{@link #parse(class_2540)}、{@link #parse(JsonObject)}、
 * {@link #write(class_2540, class_1856)}——三条都直接调原版对应方法，语义与原版逐字相同。
 *
 * <p><b>未实现</b>：无。
 *
 * <p>上游 {@code parse(JsonObject)} 走的是 {@code Ingredient.fromValues(Stream.of(Value.fromJson(json)))}，
 * 这里改调原版 {@code fromJson(JsonElement)}：两者都产出「一个 ItemValue 组成的 Ingredient」，
 * 而 {@code Value.fromJson} 与 {@code fromJson} 是同一处解析的两个入口，前者的返回类型在编译视图里是
 * 包内可见的，垫片不该依赖那个可见性。
 */
public class VanillaIngredientSerializer implements IIngredientSerializer<class_1856> {

    public static final VanillaIngredientSerializer INSTANCE = new VanillaIngredientSerializer();

    @Override
    public class_1856 parse(class_2540 buffer) {
        return class_1856.method_8086(buffer);
    }

    @Override
    public class_1856 parse(JsonObject json) {
        return class_1856.method_52177(json);
    }

    @Override
    public void write(class_2540 buffer, class_1856 ingredient) {
        ingredient.method_8088(buffer);
    }
}
