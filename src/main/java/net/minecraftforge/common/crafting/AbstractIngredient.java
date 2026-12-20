package net.minecraftforge.common.crafting;

import java.util.stream.Stream;
import net.minecraft.class_1856;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.crafting.AbstractIngredient}：
 * 自定义配方材料的基类（把「大多数方法」变成必须实现，并藏掉原版的静态构造器）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/crafting/ingredients/AbstractIngredient.java}。行为三层：
 * 两个构造器把 values 交给父类；{@code isSimple}/{@code serializer} 是抽象；原版静态工厂在这里
 * **一律抛 {@code UnsupportedOperationException} 并把调用方指向 {@code Ingredient.of(...)}**——
 * 上游自己就是这么拒绝的，我们照这个语义写，而不是发明一个「返回空材料」。
 *
 * <h2>为什么现在能继承</h2>
 *
 * <p>原版 {@code Ingredient}（{@code class_1856}）是 {@code ACC_FINAL} 且没有可继承的构造器。上游靠
 * Forge 的补丁解决；我们靠**按需补丁层**（{@code host/patch/UpstreamPatchLayer}：摘 {@code ACC_FINAL} +
 * 补 {@code protected Ingredient(Stream)}），该层在 {@code ViewPatches.ORDER} 里排第一，
 * **编译视图与运行期视图走同一条链**（{@code dev/unimute/host/ViewPatches} 的类注释记着这条边界）。
 *
 * <p><b>实现了</b>：两个构造器（真把 values 交给父类）、两个抽象方法、六个静态工厂的公开拒绝。
 *
 * <p><b>没实现</b>：上游重写的 {@code method_26964}/{@code method_35226}/{@code method_52177}/
 * {@code method_8086}/{@code method_8089} 等序列化面——父类对这些方法已有实现（我们的构造器把 values
 * 交上去了，父类那几条对它们成立）；上游多写一遍是绕开原版内部对 values 的访问限制，我们没有那条限制，
 * 因此不声明（表面差异、行为不差异）。
 */
public abstract class AbstractIngredient extends class_1856 {

    /** 空构造器：动态材料用（父类拿到空 values，取值方法答空集合——与上游一致）。 */
    protected AbstractIngredient() {
        super(Stream.of());
    }

    /** 带值构造器：有原版表示的材料用。 */
    protected AbstractIngredient(Stream<? extends class_1856.class_1857> values) {
        super(values);
    }

    /** 上游：这条材料是不是「简单」的（原版据此走快速路径）。 */
    @Override
    public abstract boolean isSimple();

    /** 上游：这条材料的序列化器。 */
    public abstract IIngredientSerializer<? extends class_1856> serializer();

    /**
     * @throws UnsupportedOperationException 恒抛，文案与上游同义（指向 {@code Ingredient.fromValues(...)}）
     */
    @Deprecated
    public static class_1856 fromValues(Stream<? extends class_1856.class_1857> values) {
        throw new UnsupportedOperationException("Use Ingredient.fromValues()");
    }

    /**
     * @throws UnsupportedOperationException 恒抛（与上游同义）
     */
    @Deprecated
    public static class_1856 of() {
        throw new UnsupportedOperationException("Use Ingredient.of()");
    }

    /**
     * @throws UnsupportedOperationException 恒抛（与上游同义）
     */
    @Deprecated
    public static class_1856 of(net.minecraft.class_1935... items) {
        throw new UnsupportedOperationException("Use Ingredient.of()");
    }

    /**
     * @throws UnsupportedOperationException 恒抛（与上游同义）
     */
    @Deprecated
    public static class_1856 of(net.minecraft.class_1799... stacks) {
        throw new UnsupportedOperationException("Use Ingredient.of()");
    }

    /**
     * @throws UnsupportedOperationException 恒抛（与上游同义）
     */
    @Deprecated
    public static class_1856 of(Stream<net.minecraft.class_1799> stacks) {
        throw new UnsupportedOperationException("Use Ingredient.of()");
    }

    /**
     * @throws UnsupportedOperationException 恒抛（与上游同义）
     */
    @Deprecated
    public static class_1856 of(net.minecraft.class_6862<net.minecraft.class_1792> tag) {
        throw new UnsupportedOperationException("Use Ingredient.of()");
    }
}
