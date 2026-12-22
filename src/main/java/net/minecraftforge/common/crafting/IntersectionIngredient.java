package net.minecraftforge.common.crafting;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.class_1799;
import net.minecraft.class_1856;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.crafting.IntersectionIngredient}：
 * 「所有孩子都命中才算命中」的材料（材料之间的交集）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/crafting/ingredients/IntersectionIngredient.java}。
 * 行为：`of(children...)` 至少一个孩子；`test(stack)` = 全部命中；`getItems` 取**第一个**孩子的物品表
 * 再逐个过其余孩子（交集的物品集一定落在第一个孩子的物品集里——上游同样从第一个孩子起算）。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M of([class_1856)class_1856  M test(class_1799)Z  M isSimple()Z  M serializer()
 * M method_8089()JsonElement  M method_8105()[class_1799  M method_8100()IntList  M method_8103()Z
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。
 */
public class IntersectionIngredient extends AbstractIngredient {

    private final List<class_1856> children;

    protected IntersectionIngredient(List<class_1856> children) {
        super(Stream.empty());
        this.children = List.copyOf(children);
    }

    /** 上游语义：至少一个孩子；只有一个孩子时直接返回它（少一层包装）。 */
    public static class_1856 of(class_1856... children) {
        if (children == null || children.length == 0) {
            throw new IllegalArgumentException("至少给一个孩子：零个孩子的交集等于「谁都不匹配」，那不是交集语义");
        }
        for (class_1856 child : children) {
            if (child == null) {
                throw new IllegalArgumentException("孩子元素不得为空：空孩子会让交集永远为空");
            }
        }
        return children.length == 1 ? children[0] : new IntersectionIngredient(List.of(children));
    }

    public List<class_1856> getChildren() {
        return children;
    }

    @Override
    public boolean isSimple() {
        return children.stream().allMatch(class_1856::isSimple);
    }

    @Override
    public IIngredientSerializer<? extends class_1856> serializer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IntersectionIngredient.serializer：本仓没有它的序列化器实现");
    }

    /** 上游语义：全部孩子都命中。 */
    @Override
    public boolean method_8093(class_1799 stack) {
        for (class_1856 child : children) {
            if (!child.method_8093(stack)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public class_1799[] method_8105() {
        java.util.List<class_1799> kept = new java.util.ArrayList<>();
        for (class_1799 candidate : children.get(0).method_8105()) {
            boolean inAll = true;
            for (int index = 1; index < children.size(); index++) {
                if (!children.get(index).method_8093(candidate)) {
                    inAll = false;
                    break;
                }
            }
            if (inAll) {
                kept.add(candidate);
            }
        }
        return kept.toArray(new class_1799[0]);
    }

    @Override
    public it.unimi.dsi.fastutil.ints.IntList method_8100() {
        it.unimi.dsi.fastutil.ints.IntArrayList kept = new it.unimi.dsi.fastutil.ints.IntArrayList();
        java.util.Set<Integer> intersect = new java.util.LinkedHashSet<>();
        for (int id : children.get(0).method_8100()) {
            intersect.add(id);
        }
        for (int index = 1; index < children.size(); index++) {
            java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
            for (int id : children.get(index).method_8100()) {
                ids.add(id);
            }
            intersect.retainAll(ids);
        }
        kept.addAll(intersect);
        return kept;
    }

    @Override
    public com.google.gson.JsonElement method_8089() {
        com.google.gson.JsonObject json = new com.google.gson.JsonObject();
        json.addProperty("type", "forge:intersection");
        com.google.gson.JsonArray array = new com.google.gson.JsonArray();
        for (class_1856 child : children) {
            array.add(child.method_8089());
        }
        json.add("children", array);
        return json;
    }

    @Override
    public boolean method_8103() {
        return false;
    }
}
