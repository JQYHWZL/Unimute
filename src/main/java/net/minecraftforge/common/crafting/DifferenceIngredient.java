package net.minecraftforge.common.crafting;

import java.util.stream.Stream;
import net.minecraft.class_1799;
import net.minecraft.class_1856;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.crafting.DifferenceIngredient}：
 * 「父材料命中、且被减掉的那一支不命中」的材料（材料之间的差集）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/crafting/ingredients/DifferenceIngredient.java}。
 * 行为：`test(stack)` = `parent.test(stack) && !subtracted.test(stack)`；`isSimple` 取两者之与；
 * `of(...)` 在「被减掉的那支为空」时**直接返回父材料**（上游同样省掉一层包装）。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M of(class_1856, class_1856)class_1856  M test(class_1799)Z  M isSimple()Z  M serializer()
 * M method_8089()JsonElement  M method_8105()[class_1799  M method_8100()IntList  M method_8103()Z
 * </pre>
 *
 * <p><b>实现了</b>：上表全部（JSON/物品/堆叠 id 面按父材料的取值再过滤被减项）。
 */
public class DifferenceIngredient extends AbstractIngredient {

    private final class_1856 parent;

    private final class_1856 subtracted;

    protected DifferenceIngredient(class_1856 parent, class_1856 subtracted) {
        super(Stream.empty());
        this.parent = parent;
        this.subtracted = subtracted;
    }

    /** 上游语义：被减项为空即返回父材料本身（少一层包装，行为相同）。 */
    public static class_1856 of(class_1856 parent, class_1856 subtracted) {
        if (parent == null) {
            throw new IllegalArgumentException("父材料不得为空：没有父材料就没有「差」可言");
        }
        if (subtracted == null || subtracted.method_8103()) {
            return parent;
        }
        return new DifferenceIngredient(parent, subtracted);
    }

    public class_1856 getParent() {
        return parent;
    }

    public class_1856 getSubtracted() {
        return subtracted;
    }

    @Override
    public boolean isSimple() {
        return parent.isSimple() && subtracted.isSimple();
    }

    @Override
    public IIngredientSerializer<? extends class_1856> serializer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " DifferenceIngredient.serializer：本仓没有它的序列化器实现");
    }

    /** 上游语义：父材料命中且被减项不命中。 */
    @Override
    public boolean method_8093(class_1799 stack) {
        return parent.method_8093(stack) && !subtracted.method_8093(stack);
    }

    @Override
    public class_1799[] method_8105() {
        java.util.List<class_1799> kept = new java.util.ArrayList<>();
        for (class_1799 stack : parent.method_8105()) {
            if (!subtracted.method_8093(stack)) {
                kept.add(stack);
            }
        }
        return kept.toArray(new class_1799[0]);
    }

    @Override
    public it.unimi.dsi.fastutil.ints.IntList method_8100() {
        it.unimi.dsi.fastutil.ints.IntArrayList kept = new it.unimi.dsi.fastutil.ints.IntArrayList();
        java.util.Set<Integer> subtractedIds = new java.util.LinkedHashSet<>();
        for (int id : subtracted.method_8100()) {
            subtractedIds.add(id);
        }
        for (int id : parent.method_8100()) {
            if (!subtractedIds.contains(id)) {
                kept.add(id);
            }
        }
        return kept;
    }

    @Override
    public com.google.gson.JsonElement method_8089() {
        com.google.gson.JsonObject json = new com.google.gson.JsonObject();
        json.addProperty("type", "forge:difference");
        json.add("base", parent.method_8089());
        json.add("subtracted", subtracted.method_8089());
        return json;
    }

    @Override
    public boolean method_8103() {
        return false;
    }
}
