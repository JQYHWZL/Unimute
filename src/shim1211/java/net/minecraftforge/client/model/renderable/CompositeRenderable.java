// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.client.model.renderable;

import net.minecraft.class_4587;
import net.minecraft.class_4597;

public abstract class CompositeRenderable implements net.minecraftforge.client.model.renderable.IRenderable<net.minecraftforge.client.model.renderable.CompositeRenderable.Transforms> {

    public CompositeRenderable() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable 构造，语义未实现");
    }
    public void render(net.minecraft.class_4587 a0, net.minecraft.class_4597 a1, net.minecraftforge.client.model.renderable.ITextureRenderTypeLookup a2, int a3, int a4, float a5, net.minecraftforge.client.model.renderable.CompositeRenderable.Transforms a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable#render，语义未实现");
    }
    public static net.minecraftforge.client.model.renderable.CompositeRenderable.Builder builder() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable#builder，语义未实现");
    }
    public void render(net.minecraft.class_4587 a0, net.minecraft.class_4597 a1, net.minecraftforge.client.model.renderable.ITextureRenderTypeLookup a2, int a3, int a4, float a5, java.lang.Object a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable#render，语义未实现");
    }
    public static class Builder {
        public net.minecraftforge.client.model.renderable.CompositeRenderable.PartBuilder<net.minecraftforge.client.model.renderable.CompositeRenderable.Builder> child(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$Builder#child，语义未实现");
        }
        public net.minecraftforge.client.model.renderable.CompositeRenderable get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$Builder#get，语义未实现");
        }
    }
    public static class PartBuilder<T> {
        public net.minecraftforge.client.model.renderable.CompositeRenderable.PartBuilder<net.minecraftforge.client.model.renderable.CompositeRenderable.PartBuilder<T>> child(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$PartBuilder#child，语义未实现");
        }
        public net.minecraftforge.client.model.renderable.CompositeRenderable.PartBuilder<T> addMesh(net.minecraft.class_2960 a0, java.util.List<net.minecraft.class_777> a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$PartBuilder#addMesh，语义未实现");
        }
        public T end() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$PartBuilder#end，语义未实现");
        }
    }
    public static class Transforms {
        public net.minecraftforge.client.model.renderable.CompositeRenderable.Transforms of(com.google.common.collect.ImmutableMap<java.lang.String, org.joml.Matrix4f> a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$Transforms#of，语义未实现");
        }
        public org.joml.Matrix4f getTransform(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 上游 net.minecraftforge.client.model.renderable.CompositeRenderable$Transforms#getTransform，语义未实现");
        }
    }
}
