package net.minecraftforge.client.model.generators;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.class_2960;

/**
 * 物品模型构建器（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.model.generators.ItemModelBuilder}）。
 *
 * <p>上游在父类之上加了 {@code override()} 那一簇（物品模型的条件覆盖）。{@code override()} 的字节码是
 * 「新建一个绑定到本构建器的 {@code OverrideBuilder} 并记进 {@code overrides} 列表，返回它」。
 * {@code OverrideBuilder} 的三条成员（{@code predicate}/{@code model}/{@code end}）已按上游落地：
 * 前两条存值并返回自己，{@code end()} 回到本构建器，模组那条
 * {@code override().predicate(...).model(...).end().texture(...)} 能一路链到底。
 * 上游在此之上还有 {@code rotation}（1.20.1 universal jar 的 javap 里没有这一条），本仓不声明。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ItemModelBuilder extends ModelBuilder<ItemModelBuilder> {

    public ItemModelBuilder(ModelFile modelFile) {
        super(modelFile);
    }

    /**
     * 上游的构造器形状：{@code (ResourceLocation, ExistingFileHelper)}。
     *
     * <p>模组子类会按这个形状调 {@code super(...)}，所以它必须存在；位置直接当模型位置，
     * 与上游「{@code ModelBuilder} 自己就是它写出位置的那个 {@code ModelFile}」一致。
     */
    public ItemModelBuilder(class_2960 location, net.minecraftforge.common.data.ExistingFileHelper existingFileHelper) {
        this(new ModelFile.UncheckedModelFile(location));
    }

    protected List<OverrideBuilder> overrides = new ArrayList<>();

    /**
     * 开一条条件覆盖（上游 {@code override()}）。
     *
     * <p>字节码：{@code new OverrideBuilder(this)} → 存进 {@code overrides} → {@code areturn}。
     * 我们照做，列表真实持有；真正把覆盖写进 json 的那一步不存在（本仓没有数据生成输出端）。
     */
    public OverrideBuilder override() {
        OverrideBuilder builder = new OverrideBuilder(this);
        overrides.add(builder);
        return builder;
    }


    /** 上游 {@code ItemModelBuilder$OverrideBuilder} 的类型身份（构造器形状照抄：public、收本构建器）。 */
    public static class OverrideBuilder {

        private final ItemModelBuilder parent;

        public OverrideBuilder(ItemModelBuilder parent) {
            this.parent = Objects.requireNonNull(parent, "parent");
        }

        /**
         * 上游：这条覆盖的条件——一个属性（{@code ResourceLocation}）+ 阈值。
         *
         * <p>上游字节就是把这对值存进字段再 {@code areturn this}；我们照做。条件本身不在这里求值，
         * 装配成 json 的那一步（我们还没有数据生成输出端，见 {@link ItemModelBuilder} 类注释）才读它。
         */
        public OverrideBuilder predicate(class_2960 type, float value) {
            this.predicateType = type;
            this.predicateValue = value;
            return this;
        }

        /** 条件属性名（上游同名字段；装配 json 时读）。 */
        private class_2960 predicateType;

        /** 条件阈值（上游同名字段；装配 json 时读）。 */
        private float predicateValue;

        /** 上游：条件满足时用哪个模型文件；同样只存值、链式返回自己。 */
        public OverrideBuilder model(ModelFile model) {
            this.model = model;
            return this;
        }

        /** 条件成立时用的模型文件（上游同名字段；装配 json 时读）。 */
        private ModelFile model;

        /** 上游：回到父构建器，让 {@code override()...end()...} 接着往下链。 */
        public ItemModelBuilder end() {
            return this.parent;
        }

    }
}
