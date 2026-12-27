// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-networking-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.impl.networking.client;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-networking-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
abstract class ClientCommonNetworkAddon extends net.fabricmc.fabric.impl.networking.AbstractChanneledNetworkAddon {
    public void onServerReady() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#onServerReady()V");
    }
    public net.minecraft.class_2596 createPacket(net.minecraft.class_2960 a0, net.minecraft.class_2540 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#createPacket(Lnet/minecraft/class_2960;Lnet/minecraft/class_2540;)Lnet/minecraft/class_2596;");
    }
    public void handleRegistration(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#handleRegistration(Lnet/minecraft/class_2960;)V");
    }
    public void handleUnregistration(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#handleUnregistration(Lnet/minecraft/class_2960;)V");
    }
    public void invokeDisconnectEvent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#invokeDisconnectEvent()V");
    }
    public void invokeRegisterEvent(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#invokeRegisterEvent(Ljava/util/List;)V");
    }
    public void invokeUnregisterEvent(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#invokeUnregisterEvent(Ljava/util/List;)V");
    }
    public boolean isReservedChannel(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#isReservedChannel(Lnet/minecraft/class_2960;)Z");
    }
    public void lateInit() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#lateInit()V");
    }
    public void receive(java.lang.Object a0, net.minecraft.class_2540 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#receive(Ljava/lang/Object;Lnet/minecraft/class_2540;)V");
    }
    public void schedule(java.lang.Runnable a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#schedule(Ljava/lang/Runnable;)V");
    }
    ClientCommonNetworkAddon() {
        super((net.fabricmc.fabric.impl.networking.GlobalReceiverRegistry) null, (net.minecraft.class_2535) null, (java.lang.String) null);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.networking.client.ClientCommonNetworkAddon#<init>()V");
    }
}
