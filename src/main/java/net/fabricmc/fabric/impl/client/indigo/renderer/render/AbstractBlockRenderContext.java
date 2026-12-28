package net.fabricmc.fabric.impl.client.indigo.renderer.render;

public abstract class AbstractBlockRenderContext extends net.fabricmc.fabric.impl.client.indigo.renderer.render.AbstractRenderContext {
    public abstract class BakedModelConsumerImpl extends java.lang.Object implements net.fabricmc.fabric.api.renderer.v1.render.RenderContext.BakedModelConsumer {
        public void accept(net.minecraft.class_1087 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext$BakedModelConsumerImpl#accept(Lnet/minecraft/class_1087;)V");
        }
        public void accept(net.minecraft.class_1087 a0, net.minecraft.class_2680 a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext$BakedModelConsumerImpl#accept(Lnet/minecraft/class_1087;Lnet/minecraft/class_2680;)V");
        }
    }
    public net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter getEmitter() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext#getEmitter()Lnet/fabricmc/fabric/api/renderer/v1/mesh/QuadEmitter;");
    }

    public net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter getVanillaModelEmitter() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext#getVanillaModelEmitter()Lnet/fabricmc/fabric/api/renderer/v1/mesh/QuadEmitter;");
    }

    public net.minecraft.class_811 itemTransformationMode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext#itemTransformationMode()Lnet/minecraft/class_811;");
    }
    public net.fabricmc.fabric.api.renderer.v1.render.RenderContext.BakedModelConsumer bakedModelConsumer() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext#bakedModelConsumer()Lnet/fabricmc/fabric/api/renderer/v1/render/RenderContext$BakedModelConsumer;");
    }
    public boolean isFaceCulled(net.minecraft.class_2350 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext#isFaceCulled(Lnet/minecraft/class_2350;)Z");
    }

    protected AbstractBlockRenderContext() {
    }
}
