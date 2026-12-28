// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-networking-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.client.networking.v1;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-networking-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public final class ClientConfigurationNetworking {
    public static boolean canSend(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#canSend(Lnet/minecraft/class_2960;)Z");
    }
    public static java.util.Set getGlobalReceivers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#getGlobalReceivers()Ljava/util/Set;");
    }
    public static java.util.Set getReceived() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#getReceived()Ljava/util/Set;");
    }
    public static java.util.Set getSendable() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#getSendable()Ljava/util/Set;");
    }
    public static net.fabricmc.fabric.api.networking.v1.PacketSender getSender() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#getSender()Lnet/fabricmc/fabric/api/networking/v1/PacketSender;");
    }
    public static net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking.ConfigurationPayloadHandler unregisterReceiver(net.minecraft.class_2960 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking#unregisterReceiver(Lnet/minecraft/class_2960;)Lnet/fabricmc/fabric/api/client/networking/v1/ClientConfigurationNetworking$ConfigurationPayloadHandler;");
    }
    public interface ConfigurationPayloadHandler {
    }
    public interface Context {
        net.minecraft.class_310 client();
        net.fabricmc.fabric.api.networking.v1.PacketSender responseSender();
    }
}
