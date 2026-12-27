// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-item-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.item.v1;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-item-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public final class DefaultItemComponentEvents {
    public static final net.fabricmc.fabric.api.event.Event MODIFY = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/item/v1/DefaultItemComponentEvents#MODIFY");
    public interface ModifyCallback {
        void modify(net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents.ModifyContext a0);
    }
    public interface ModifyContext {
        default void modify(java.util.Collection a0, java.util.function.BiConsumer a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents.ModifyContext#modify(Ljava/util/Collection;Ljava/util/function/BiConsumer;)V");
        }
        void modify(java.util.function.Predicate a0, java.util.function.BiConsumer a1);
        default void modify(net.minecraft.class_1792 a0, java.util.function.Consumer a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents.ModifyContext#modify(Lnet/minecraft/class_1792;Ljava/util/function/Consumer;)V");
        }
    }
}
