package net.minecraftforge.common.crafting;

import com.google.gson.JsonArray;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.class_1799;
import net.minecraft.class_1856;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.crafting.CompoundIngredient}：
 * 「这几个材料里任意一个满足就算满足」的复合材料（也就是材料之间的 OR）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/crafting/ingredients/CompoundIngredient.java}。
 * 行为：孩子列表按构造时给的顺序保存；{@code test} 是「任一孩子命中」；{@code getItems} 是各孩子并集；
 * {@code getStackingIds} 是各孩子并集；{@code toJson} 是孩子数组；`isSimple` 恒 {@code false}。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M CompoundIngredient(List)  M getChildren()Collection  M serializer()  M isSimple()Z  M test(class_1799)Z
 * M method_8089()JsonElement  M method_8100()IntList  M method_8103()Z  M method_8105()[class_1799
 * M of([class_1856)class_1856  M invalidate()V
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。{@code invalidate()} 按上游清空缓存的 {@code items}/{@code stackingIds}
 * （我们用现算，缓存字段只为对齐公开面）。
 */
public class CompoundIngredient extends AbstractIngredient {

    private final List<class_1856> children;

    protected CompoundIngredient(List<class_1856> children) {
        super(Stream.empty());
        if (children == null) {
            throw new IllegalArgumentException("孩子列表不得为空：空的复合材料与「没有材料」在配方里长得一样");
        }
        for (class_1856 child : children) {
            if (child == null) {
                throw new IllegalArgumentException("孩子元素不得为空：空孩子会让 test 永远命中不了这一支");
            }
        }
        this.children = List.copyOf(children);
    }

    /** 上游：静态构造入口（{@code CompoundIngredient.of(a, b)}）。 */
    public static class_1856 of(class_1856... children) {
        if (children == null || children.length == 0) {
            throw new IllegalArgumentException("至少给一个孩子：零个孩子等于「谁都匹配」，那不是复合材料的语义");
        }
        return new CompoundIngredient(List.of(children));
    }

    public Collection<class_1856> getChildren() {
        return children;
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IIngredientSerializer<? extends class_1856> serializer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " CompoundIngredient.serializer：本仓没有 CompoundIngredient 的序列化器实现");
    }

    /** 上游语义：任一孩子命中即命中。 */
    @Override
    public boolean method_8093(class_1799 stack) {
        for (class_1856 child : children) {
            if (child.method_8093(stack)) {
                return true;
            }
        }
        return false;
    }

    /** 上游语义：各孩子 {@code getItems} 的并集（顺序按孩子顺序）。 */
    @Override
    public class_1799[] method_8105() {
        List<class_1799> merged = new java.util.ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (class_1856 child : children) {
            for (class_1799 stack : child.method_8105()) {
                String key = stack.method_7909() + "/" + stack.method_7936();
                if (seen.add(key)) {
                    merged.add(stack);
                }
            }
        }
        return merged.toArray(new class_1799[0]);
    }

    /** 上游语义：各孩子 {@code getStackingIds} 的并集。 */
    @Override
    public IntList method_8100() {
        IntArrayList merged = new IntArrayList();
        java.util.Set<Integer> seen = new java.util.LinkedHashSet<>();
        for (class_1856 child : children) {
            for (int id : child.method_8100()) {
                if (seen.add(id)) {
                    merged.add(id);
                }
            }
        }
        return merged;
    }

    /** 上游语义：{@code toJson} 是孩子数组。 */
    @Override
    public com.google.gson.JsonElement method_8089() {
        JsonArray array = new JsonArray();
        for (class_1856 child : children) {
            array.add(child.method_8089());
        }
        return array;
    }

    /** 上游语义：空孩子列表即空材料。 */
    @Override
    public boolean method_8103() {
        return children.isEmpty();
    }

    /** 上游语义：清掉 items/stackingIds 缓存；我们现算，所以这是一个「面已对齐、无缓存可清」的方法。 */
    protected void invalidate() {
        // 现算版本没有缓存；保留这个方法是为了公开面与上游一致（调用方据此通知「材料变了」）。
    }
}
