package net.fabricmc.fabric.api.renderer.v1.model;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/model/WrapperBakedModel
 *
 * <p>包装模型的标记接口（上游同名接口）：让别的模组能在不知道包装类型的情况下取到被包装的模型。
 *
 * <p>逐成员：{@code getWrappedModel()} 只有声明；{@link #unwrap(net.minecraft.class_1087)} **实现**，
 * 照上游原文逐层剥，并保留上游的两条拒绝——包装到 {@code null} 时返回当前这层，
 * **自己包自己时抛 {@code IllegalArgumentException}**（那是死循环，上游就是抛）。
 */
public interface WrapperBakedModel {

    net.minecraft.class_1087 getWrappedModel();

    static net.minecraft.class_1087 unwrap(net.minecraft.class_1087 model) {
        while (model instanceof WrapperBakedModel wrapper) {
            net.minecraft.class_1087 wrapped = wrapper.getWrappedModel();

            if (wrapped == null) {
                return model;
            } else if (wrapped == model) {
                throw new IllegalArgumentException("Model " + model + " is wrapping itself!");
            } else {
                model = wrapped;
            }
        }

        return model;
    }
}
