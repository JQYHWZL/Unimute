// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.client.model;

import net.minecraft.class_1058;
import net.minecraft.class_1087;
import net.minecraft.class_2350;
import net.minecraft.class_777;
import net.minecraft.class_806;
import net.minecraft.class_809;

public interface IModelBuilder<T extends net.minecraftforge.client.model.IModelBuilder<T>> {

    static net.minecraftforge.client.model.IModelBuilder<?> of(boolean a0, boolean a1, boolean a2, net.minecraft.class_809 a3, net.minecraft.class_806 a4, net.minecraft.class_1058 a5, net.minecraftforge.client.RenderTypeGroup a6) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.IModelBuilder#of，语义未实现");
    }
    static net.minecraftforge.client.model.IModelBuilder<?> of(boolean a0, boolean a1, boolean a2, net.minecraft.class_809 a3, net.minecraft.class_806 a4, net.minecraft.class_1058 a5, net.minecraftforge.client.RenderTypeGroup a6, net.minecraftforge.client.RenderTypeGroup a7) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.IModelBuilder#of，语义未实现");
    }
    static net.minecraftforge.client.model.IModelBuilder<?> collecting(java.util.List<net.minecraft.class_777> a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.IModelBuilder#collecting，语义未实现");
    }
    T addCulledFace(net.minecraft.class_2350 a0, net.minecraft.class_777 a1);
    T addUnculledFace(net.minecraft.class_777 a0);
    net.minecraft.class_1087 build();
}
