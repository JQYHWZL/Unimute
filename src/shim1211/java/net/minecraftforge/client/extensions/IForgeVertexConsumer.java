// generated for 1.21.1 overlay by tools/shim-gen/1211/gen_stub2.py from the 1.21.1 upstream bytecode
package net.minecraftforge.client.extensions;

import net.minecraft.class_296;
import net.minecraft.class_4587.class_4665;
import net.minecraft.class_4588;
import net.minecraft.class_777;

public interface IForgeVertexConsumer {

    default net.minecraft.class_4588 misc(net.minecraft.class_296 a0, int[] a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.extensions.IForgeVertexConsumer#misc，语义未实现");
    }
    default void putBulkData(net.minecraft.class_4587.class_4665 a0, net.minecraft.class_777 a1, float a2, float a3, float a4, float a5, int a6, int a7, boolean a8) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.extensions.IForgeVertexConsumer#putBulkData，语义未实现");
    }
    default int applyBakedLighting(int a0, java.nio.ByteBuffer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.extensions.IForgeVertexConsumer#applyBakedLighting，语义未实现");
    }
    default void applyBakedNormals(org.joml.Vector3f a0, java.nio.ByteBuffer a1, org.joml.Matrix3f a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 net.minecraftforge.client.extensions.IForgeVertexConsumer#applyBakedNormals，语义未实现");
    }
}
