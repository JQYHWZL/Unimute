package net.minecraftforge.client.model.pipeline;

import net.minecraft.class_296;
import net.minecraft.class_4588;

/**
 * 上游 Forge 47.4.28 的 {@code VertexConsumerWrapper}：把 {@code VertexConsumer} 的每个链式
 * 调用转给 {@code parent}（并返回 this 以便继续链式），子类只需 override 关心的那几个。
 */
public abstract class VertexConsumerWrapper implements class_4588 {

    protected final class_4588 parent;

    public VertexConsumerWrapper(class_4588 parent) {
        this.parent = parent;
    }

    @Override
    public class_4588 method_22912(double x, double y, double z) {
        parent.method_22912(x, y, z);
        return this;
    }

    @Override
    public class_4588 method_1336(int r, int g, int b, int a) {
        parent.method_1336(r, g, b, a);
        return this;
    }

    @Override
    public class_4588 method_22913(float u, float v) {
        parent.method_22913(u, v);
        return this;
    }

    @Override
    public class_4588 method_22917(int u, int v) {
        parent.method_22917(u, v);
        return this;
    }

    @Override
    public class_4588 method_22921(int u, int v) {
        parent.method_22921(u, v);
        return this;
    }

    @Override
    public class_4588 method_22914(float x, float y, float z) {
        parent.method_22914(x, y, z);
        return this;
    }

    @Override
    public void method_1344() {
        parent.method_1344();
    }

    @Override
    public void method_22901(int r, int g, int b, int a) {
        parent.method_22901(r, g, b, a);
    }

    @Override
    public void method_35666() {
        parent.method_35666();
    }
    // region forge1211gen net/minecraftforge/client/model/pipeline/VertexConsumerWrapper
    public net.minecraft.class_4588 addVertex(float a0, float a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#addVertex(FFF)Lnet/minecraft/class_4588;");
    }
    public net.minecraft.class_4588 setColor(int a0, int a1, int a2, int a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#setColor(IIII)Lnet/minecraft/class_4588;");
    }
    public net.minecraft.class_4588 setNormal(float a0, float a1, float a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#setNormal(FFF)Lnet/minecraft/class_4588;");
    }
    public net.minecraft.class_4588 setUv(float a0, float a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#setUv(FF)Lnet/minecraft/class_4588;");
    }
    public net.minecraft.class_4588 setUv1(int a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#setUv1(II)Lnet/minecraft/class_4588;");
    }
    public net.minecraft.class_4588 setUv2(int a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.model.pipeline.VertexConsumerWrapper#setUv2(II)Lnet/minecraft/class_4588;");
    }
    // endregion forge1211gen

    /** 上游 {@code misc(VertexFormatElement, int...)}：父类没有这条注入面，按既定口径拒绝。 */
    public class_4588 misc(class_296 element, int... values) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " VertexConsumerWrapper.misc：父类 VertexConsumer 在本视图里没有 misc 注入面");
    }
}
