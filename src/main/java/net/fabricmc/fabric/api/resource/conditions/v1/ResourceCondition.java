// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-resource-conditions-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.resource.conditions.v1;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-resource-conditions-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface ResourceCondition {
    public static final com.mojang.serialization.Codec CODEC = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/resource/conditions/v1/ResourceCondition#CODEC");
    public static final com.mojang.serialization.Codec CONDITION_CODEC = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/resource/conditions/v1/ResourceCondition#CONDITION_CODEC");
    public static final com.mojang.serialization.Codec LIST_CODEC = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/resource/conditions/v1/ResourceCondition#LIST_CODEC");
    net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType getType();
    boolean test(net.minecraft.class_7225.class_7874 a0);
}
