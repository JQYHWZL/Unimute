package net.minecraftforge.client;

import java.util.function.Supplier;
import net.minecraft.class_1921;
import net.minecraft.class_2960;

/**
 * Forge 1.20.1（47.4.28）{@code net.minecraftforge.client.ForgeRenderTypes} 垫片。
 *
 * <p>上游是一个带 8 个常量的枚举，每个常量惰性求值一个 {@code RenderType}（通过 {@code get()}）；
 * 另有一组静态工厂方法。缺一个公开成员，模组会在链接期拿到 {@code NoSuchFieldError}/
 * {@code NoSuchMethodError}；所以这里按上游成员逐条补齐（名字 + 描述符逐字对齐
 * {@code libs/shim-upstream-surface-*.tsv.gz}）。
 *
 * <p><b>实现口径</b>：上游用 {@code RenderType.create} 自定义 {@code CompositeState}（例如把 diffuse
 * lighting 关掉的 unlit 着色器、{@code OutputStateShard} 的 particles target）。我们的垫片不持有
 * Forge 的资源与着色器面，所以每条转发到语义最近的原版 {@code RenderType} 工厂（{@code class_1921}）：
 * <ul>
 *   <li>{@code getItemLayeredSolid} → {@code entitySolid}；{@code getItemLayeredCutout}/{@code getEntityCutoutMipped}
 *       → {@code entityCutout}/{@code entityCutoutNoCull}；{@code getItemLayeredTranslucent}/{@code getUnsortedTranslucent}/
 *       {@code getTranslucentParticlesTarget} → {@code entityTranslucent}；</li>
 *   <li>{@code getUnlitTranslucent} → {@code entityTranslucentEmissive}（fullbright 近似「无漫反射」）；</li>
 *   <li>{@code getText*} → 原版对应的 {@code text}/{@code textIntensity}/… 工厂；
 *       {@code enableTextTextureLinearFiltering} 只保留字段面（上游用它切换自定义 linear 纹理状态，
 *       我们没有那条自定义 {@code RenderType} 路径）。</li>
 * </ul>
 * 调用不会抛 {@code SHIM_MEMBER_UNIMPLEMENTED}：返回的都是真实可用的原版 {@code RenderType}，只是自定义
 * 状态（unlit 着色器 / particles target / linear 过滤）与上游不同——写在明面上，不假装等价。
 */
public enum ForgeRenderTypes {
    ITEM_LAYERED_SOLID(() -> getItemLayeredSolid(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_LAYERED_CUTOUT(() -> getItemLayeredCutout(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_LAYERED_CUTOUT_MIPPED(() -> getItemLayeredCutoutMipped(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_LAYERED_TRANSLUCENT(() -> getItemLayeredTranslucent(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_UNSORTED_TRANSLUCENT(() -> getUnsortedTranslucent(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_UNLIT_TRANSLUCENT(() -> getUnlitTranslucent(class_2960.method_60654("textures/atlas/blocks.png"))),
    ITEM_UNSORTED_UNLIT_TRANSLUCENT(() -> getUnlitTranslucent(class_2960.method_60654("textures/atlas/blocks.png"), false)),
    TRANSLUCENT_ON_PARTICLES_TARGET(() -> getTranslucentParticlesTarget(class_2960.method_60654("textures/atlas/blocks.png")));

    /** 上游同名字段（{@code public static boolean}）；自定义线性过滤路径未实现，保留成员面。 */
    public static boolean enableTextTextureLinearFiltering = false;

    private final Supplier<class_1921> supplier;

    ForgeRenderTypes(Supplier<class_1921> supplier) {
        this.supplier = supplier;
    }

    /** 上游 {@code ForgeRenderTypes#get()}：本常量的 RenderType（同一常量多次调用回到同一份）。 */
    public class_1921 get() {
        return supplier.get();
    }

    /** 上游 {@code getItemLayeredSolid(ResourceLocation)}：多层实体纹理的 solid 渲染。 */
    public static class_1921 getItemLayeredSolid(class_2960 textureLocation) {
        return class_1921.method_23572(textureLocation);
    }

    /** 上游 {@code getItemLayeredCutout(ResourceLocation)}：多层实体纹理的 cutout 渲染。 */
    public static class_1921 getItemLayeredCutout(class_2960 textureLocation) {
        return class_1921.method_23576(textureLocation);
    }

    /** 上游 {@code getItemLayeredCutoutMipped(ResourceLocation)}：cutout 且不做背面剔除。 */
    public static class_1921 getItemLayeredCutoutMipped(class_2960 textureLocation) {
        return class_1921.method_23578(textureLocation);
    }

    /** 上游 {@code getItemLayeredTranslucent(ResourceLocation)}：多层实体纹理的 translucent 渲染。 */
    public static class_1921 getItemLayeredTranslucent(class_2960 textureLocation) {
        return class_1921.method_23580(textureLocation);
    }

    /** 上游 {@code getUnsortedTranslucent(ResourceLocation)}：translucent，不做深度排序（原版实体半透明型）。 */
    public static class_1921 getUnsortedTranslucent(class_2960 textureLocation) {
        return class_1921.method_23580(textureLocation);
    }

    /** 上游 {@code getUnlitTranslucent(ResourceLocation)}：fullbright 近似（原版 emissive）。 */
    public static class_1921 getUnlitTranslucent(class_2960 textureLocation) {
        return class_1921.method_42600(textureLocation);
    }

    /** 上游 {@code getUnlitTranslucent(ResourceLocation, boolean)}：排序开关没有原版对应，两个取值同一条。 */
    public static class_1921 getUnlitTranslucent(class_2960 textureLocation, boolean sortingEnabled) {
        return class_1921.method_42600(textureLocation);
    }

    /** 上游 {@code getEntityCutoutMipped(ResourceLocation)}：与 {@code entityCutout} 同族但不剔除背面。 */
    public static class_1921 getEntityCutoutMipped(class_2960 textureLocation) {
        return class_1921.method_23578(textureLocation);
    }

    /** 上游 {@code getText(ResourceLocation)}：原版文字 RenderType。 */
    public static class_1921 getText(class_2960 locationIn) {
        return class_1921.method_23028(locationIn);
    }

    /** 上游 {@code getTextIntensity(ResourceLocation)}：原版高强度文字 RenderType。 */
    public static class_1921 getTextIntensity(class_2960 locationIn) {
        return class_1921.method_36434(locationIn);
    }

    /** 上游 {@code getTextPolygonOffset(ResourceLocation)}：原版带多边形偏移的文字 RenderType。 */
    public static class_1921 getTextPolygonOffset(class_2960 locationIn) {
        return class_1921.method_37345(locationIn);
    }

    /** 上游 {@code getTextIntensityPolygonOffset(ResourceLocation)}：高强度 + 多边形偏移。 */
    public static class_1921 getTextIntensityPolygonOffset(class_2960 locationIn) {
        return class_1921.method_37346(locationIn);
    }

    /** 上游 {@code getTextSeeThrough(ResourceLocation)}：原版穿透文字 RenderType。 */
    public static class_1921 getTextSeeThrough(class_2960 locationIn) {
        return class_1921.method_23030(locationIn);
    }

    /** 上游 {@code getTextIntensitySeeThrough(ResourceLocation)}：高强度 + 穿透。 */
    public static class_1921 getTextIntensitySeeThrough(class_2960 locationIn) {
        return class_1921.method_36435(locationIn);
    }

    /** 上游 {@code getTranslucentParticlesTarget(ResourceLocation)}：particles target 没有原版对应，给实体半透明型。 */
    public static class_1921 getTranslucentParticlesTarget(class_2960 locationIn) {
        return class_1921.method_23580(locationIn);
    }

    /** 上游 {@code ForgeRenderTypes.Internal}：每族 RenderType 工厂函数（本仓转发到同名静态方法）。 */
    private static class Internal {
        public static java.util.function.Function<class_2960, class_1921> LAYERED_ITEM_SOLID =
                ForgeRenderTypes::getItemLayeredSolid;
        public static java.util.function.Function<class_2960, class_1921> LAYERED_ITEM_CUTOUT =
                ForgeRenderTypes::getItemLayeredCutout;
        public static java.util.function.Function<class_2960, class_1921> LAYERED_ITEM_CUTOUT_MIPPED =
                ForgeRenderTypes::getItemLayeredCutoutMipped;
        public static java.util.function.Function<class_2960, class_1921> LAYERED_ITEM_TRANSLUCENT =
                ForgeRenderTypes::getItemLayeredTranslucent;
        public static java.util.function.Function<class_2960, class_1921> UNSORTED_TRANSLUCENT =
                ForgeRenderTypes::getUnsortedTranslucent;
        public static java.util.function.Function<class_2960, class_1921> UNLIT_TRANSLUCENT_SORTED =
                tex -> ForgeRenderTypes.getUnlitTranslucent(tex, true);
        public static java.util.function.Function<class_2960, class_1921> UNLIT_TRANSLUCENT_UNSORTED =
                tex -> ForgeRenderTypes.getUnlitTranslucent(tex, false);
        public static java.util.function.Function<class_2960, class_1921> TEXT = ForgeRenderTypes::getText;
        public static java.util.function.Function<class_2960, class_1921> TEXT_INTENSITY =
                ForgeRenderTypes::getTextIntensity;
        public static java.util.function.Function<class_2960, class_1921> TEXT_POLYGON_OFFSET =
                ForgeRenderTypes::getTextPolygonOffset;
        public static java.util.function.Function<class_2960, class_1921> TEXT_INTENSITY_POLYGON_OFFSET =
                ForgeRenderTypes::getTextIntensityPolygonOffset;
        public static java.util.function.Function<class_2960, class_1921> TEXT_SEETHROUGH =
                ForgeRenderTypes::getTextSeeThrough;
        public static java.util.function.Function<class_2960, class_1921> TEXT_INTENSITY_SEETHROUGH =
                ForgeRenderTypes::getTextIntensitySeeThrough;
        public static java.util.function.Function<class_2960, class_1921> TRANSLUCENT_PARTICLES_TARGET =
                ForgeRenderTypes::getTranslucentParticlesTarget;
    }
public static class CustomizableTextureState extends net.minecraft.class_4668.class_4683 {
    public CustomizableTextureState() {
        super(null, false, false);
    }
}
}
