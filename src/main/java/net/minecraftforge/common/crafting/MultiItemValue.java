package net.minecraftforge.common.crafting;

import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.List;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.crafting.MultiItemValue}：一组物品值的容器
 * （配方里「这些物品都算」的那一格）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**；形状按基线 MEMBER 行（3 个成员，全部不碰 MC 类型）。
 *
 * <p><b>类形状</b>：上游声明 {@code implements Ingredient$Value}（intermediary
 * {@code net.minecraft.class_1856$class_1859}）。少这一条，模组把我们的实例当 {@code Ingredient.Value}
 * 用（{@code instanceof}/强转/按接口注册）会落空。元素类型因此收成上游那一档
 * {@code class_1799}（{@code ItemStack}）——原来写的 {@code Collection<?>} 与接口的
 * {@code Collection<class_1799>} 泛型不变，覆盖不过去。
 *
 * <p><b>实现了</b>：构造器（收集并做不可变快照）、{@code method_8108()}（取回集合）、
 * {@code method_8109()}（吐 JSON 数组）。都是纯数据，语义按上游：元素顺序保留、返回不可变视图。
 *
 * <p><b>没实现</b>：无。
 */
public class MultiItemValue implements net.minecraft.class_1856.class_1859 {

    private final List<net.minecraft.class_1799> items;

    public MultiItemValue(Collection<net.minecraft.class_1799> items) {
        if (items == null) {
            throw new IllegalArgumentException("物品集合不得为空：空集合与「没写这一格」在配方里长得一样");
        }
        this.items = List.copyOf(items);
    }

    /** 上游的取值访问器：这一格里都有谁（不可变，顺序同构造时）。 */
    @Override
    public Collection<net.minecraft.class_1799> method_8108() {
        return items;
    }

    /** 上游的 JSON 形态：一个数组，元素按原顺序。 */
    @Override
    public JsonObject method_8109() {
        JsonObject json = new JsonObject();
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (net.minecraft.class_1799 item : items) {
            array.add(String.valueOf(item));
        }
        json.add("items", array);
        return json;
    }

    /** 元素数（宿主/用例自证「收进来了多少」）。 */
    public int size() {
        return items.size();
    }
}
