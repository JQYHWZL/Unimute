package net.minecraftforge.client.model;

import java.util.List;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraft.class_1058;
import net.minecraft.class_1087;
import net.minecraft.class_1093;
import net.minecraft.class_2350;
import net.minecraft.class_777;
import net.minecraft.class_806;
import net.minecraft.class_809;

/**
 * 上游 Forge 47.4.28 的 {@code IModelBuilder}：构建 {@code BakedModel} 时的四边形收集器。
 *
 * <p>两个实现：{@code Simple} 走原版 {@code SimpleBakedModel.Builder}（渲染类型覆盖组在本仓视图里
 * 没有 Forge 补的 {@code build(RenderTypeGroup, RenderTypeGroup)} 重载，所以 build 走无参 {@code method_4746}），
 * {@code Collecting} 只把四边形收进列表、build 交空模型占位。
 */
public interface IModelBuilder<T extends IModelBuilder<T>> {

    static IModelBuilder<?> of(boolean hasAmbientOcclusion, boolean usesBlockLight, boolean isGui3d,
            class_809 transforms, class_806 overrides, class_1058 particle, RenderTypeGroup renderTypes) {
        return new Simple(hasAmbientOcclusion, usesBlockLight, isGui3d, transforms, overrides, particle, renderTypes);
    }

    static IModelBuilder<?> of(boolean hasAmbientOcclusion, boolean usesBlockLight, boolean isGui3d,
            class_809 transforms, class_806 overrides, class_1058 particle, RenderTypeGroup renderTypes,
            RenderTypeGroup renderTypesFast) {
        return new Simple(hasAmbientOcclusion, usesBlockLight, isGui3d, transforms, overrides, particle,
                renderTypes, renderTypesFast);
    }

    static IModelBuilder<?> collecting(List<class_777> quads) {
        return new Collecting(quads);
    }

    T addCulledFace(class_2350 facing, class_777 quad);

    T addUnculledFace(class_777 quad);

    class_1087 build();

    final class Simple implements IModelBuilder<Simple> {
        private final class_1093.class_1094 builder;
        private final RenderTypeGroup renderTypes;
        private final RenderTypeGroup renderTypesFast;

        private Simple(boolean hasAmbientOcclusion, boolean usesBlockLight, boolean isGui3d, class_809 transforms,
                class_806 overrides, class_1058 particle, RenderTypeGroup renderTypes) {
            this(hasAmbientOcclusion, usesBlockLight, isGui3d, transforms, overrides, particle,
                    renderTypes, RenderTypeGroup.EMPTY);
        }

        private Simple(boolean hasAmbientOcclusion, boolean usesBlockLight, boolean isGui3d, class_809 transforms,
                class_806 overrides, class_1058 particle, RenderTypeGroup renderTypes, RenderTypeGroup renderTypesFast) {
            this.builder = new class_1093.class_1094(hasAmbientOcclusion, usesBlockLight, isGui3d, transforms, overrides)
                    .method_4747(particle);
            this.renderTypes = renderTypes;
            this.renderTypesFast = renderTypesFast;
        }

        @Override
        public Simple addCulledFace(class_2350 facing, class_777 quad) {
            builder.method_4745(facing, quad);
            return this;
        }

        @Override
        public Simple addUnculledFace(class_777 quad) {
            builder.method_4748(quad);
            return this;
        }

        @Override
        public class_1087 build() {
            return builder.method_4746();
        }
    }

    final class Collecting implements IModelBuilder<Collecting> {
        private final List<class_777> quads;

        private Collecting(List<class_777> quads) {
            this.quads = quads;
        }

        @Override
        public Collecting addCulledFace(class_2350 facing, class_777 quad) {
            quads.add(quad);
            return this;
        }

        @Override
        public Collecting addUnculledFace(class_777 quad) {
            quads.add(quad);
            return this;
        }

        @Override
        public class_1087 build() {
            return EmptyModel.BAKED;
        }
    }
}
