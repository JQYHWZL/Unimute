// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.client.model.geometry;

import net.minecraft.class_1058;
import net.minecraft.class_1087;
import net.minecraft.class_1100;
import net.minecraft.class_2960;
import net.minecraft.class_3665;
import net.minecraft.class_4730;
import net.minecraft.class_7775;
import net.minecraft.class_806;

public interface IUnbakedGeometry<T extends net.minecraftforge.client.model.geometry.IUnbakedGeometry<T>> {

    net.minecraft.class_1087 bake(net.minecraftforge.client.model.geometry.IGeometryBakingContext a0, net.minecraft.class_7775 a1, java.util.function.Function<net.minecraft.class_4730, net.minecraft.class_1058> a2, net.minecraft.class_3665 a3, net.minecraft.class_806 a4);
    default void resolveParents(java.util.function.Function<net.minecraft.class_2960, net.minecraft.class_1100> a0, net.minecraftforge.client.model.geometry.IGeometryBakingContext a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.geometry.IUnbakedGeometry#resolveParents，语义未实现");
    }
    default java.util.Set<java.lang.String> getConfigurableComponentNames() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.model.geometry.IUnbakedGeometry#getConfigurableComponentNames，语义未实现");
    }
}
