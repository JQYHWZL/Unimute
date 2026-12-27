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

    /** 上游 {@code misc(VertexFormatElement, int...)}：父类没有这条注入面，按既定口径拒绝。 */
    public class_4588 misc(class_296 element, int... values) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " VertexConsumerWrapper.misc：父类 VertexConsumer 在本视图里没有 misc 注入面");
    }
}
