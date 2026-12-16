package net.fabricmc.fabric.api.renderer.v1.model;

import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;

/**
 * upstream: fabric-api 0.92.2+1.20.1 fabric-renderer-api-v1 net/fabricmc/fabric/api/renderer/v1/model/ForwardingBakedModel
 *
 * <p>包装型烘焙模型的基类（上游同名抽象类）：把原版的每个方法原样转给 {@code wrapped}。
 *
 * <h2>逐成员：全部实现（纯转发）</h2>
 * <p>原版方法名到 intermediary 的对照不是猜的，取自
 * {@code libs/maps/mojmap-intermediary-a577a487.tiny} 的 {@code c net/minecraft/client/resources/model/BakedModel net/minecraft/class_1087} 段：
 * {@code getQuads→method_4707}、{@code useAmbientOcclusion→method_4708}、{@code getTransforms→method_4709}、
 * {@code getOverrides→method_4710}、{@code getParticleIcon→method_4711}、{@code isGui3d→method_4712}、
 * {@code isCustomRenderer→method_4713}、{@code usesBlockLight→method_24304}。
 *
 * <p><b>一处与上游不同</b>：上游的 {@code emitBlockQuads}/{@code emitItemQuads} 直接调
 * {@code wrapped.emitBlockQuads(...)}——那能编译是因为上游把这两个方法**注入**进了原版 {@code BakedModel}；
 * 我们的 {@code class_1087} 是原版那份，所以这里先转 {@link FabricBakedModel}：被包装的对象没有实现它时
 * 会抛 {@code ClassCastException}，而不是静默什么都不画。
 */
public abstract class ForwardingBakedModel implements net.minecraft.class_1087, WrapperBakedModel {

    /** 实现方必须自己设好。 */
    protected net.minecraft.class_1087 wrapped;

    public ForwardingBakedModel() {
    }

    public boolean isVanillaAdapter() {
        return ((FabricBakedModel) wrapped).isVanillaAdapter();
    }

    public void emitBlockQuads(net.minecraft.class_1920 blockView, net.minecraft.class_2680 state,
                               net.minecraft.class_2338 pos, Supplier<net.minecraft.class_5819> randomSupplier,
                               RenderContext context) {
        ((FabricBakedModel) wrapped).emitBlockQuads(blockView, state, pos, randomSupplier, context);
    }

    public void emitItemQuads(net.minecraft.class_1799 stack, Supplier<net.minecraft.class_5819> randomSupplier,
                              RenderContext context) {
        ((FabricBakedModel) wrapped).emitItemQuads(stack, randomSupplier, context);
    }

    @Override
    public List<net.minecraft.class_777> method_4707(net.minecraft.class_2680 state, net.minecraft.class_2350 face,
                                                     net.minecraft.class_5819 random) {
        return wrapped.method_4707(state, face, random);
    }

    @Override
    public boolean method_4708() {
        return wrapped.method_4708();
    }

    @Override
    public boolean method_24304() {
        return wrapped.method_24304();
    }

    @Override
    public boolean method_4713() {
        return wrapped.method_4713();
    }

    @Override
    public net.minecraft.class_1058 method_4711() {
        return wrapped.method_4711();
    }

    @Override
    public boolean method_4712() {
        return wrapped.method_4712();
    }

    @Override
    public net.minecraft.class_809 method_4709() {
        return wrapped.method_4709();
    }

    @Override
    public net.minecraft.class_806 method_4710() {
        return wrapped.method_4710();
    }

    @Override
    public net.minecraft.class_1087 getWrappedModel() {
        return wrapped;
    }
}
