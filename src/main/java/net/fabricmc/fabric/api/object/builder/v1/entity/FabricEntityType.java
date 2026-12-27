// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-object-builder-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.object.builder.v1.entity;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-object-builder-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface FabricEntityType {
    public interface Builder {
        default net.minecraft.class_1299.class_1300 alwaysUpdateVelocity(boolean a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder#alwaysUpdateVelocity(Z)Lnet/minecraft/class_1299$class_1300;");
        }
        default net.minecraft.class_1299 build() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder#build()Lnet/minecraft/class_1299;");
        }
        public static net.minecraft.class_1299.class_1300 createLiving(net.minecraft.class_1299.class_4049 a0, net.minecraft.class_1311 a1, java.util.function.UnaryOperator a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder#createLiving(Lnet/minecraft/class_1299$class_4049;Lnet/minecraft/class_1311;Ljava/util/function/UnaryOperator;)Lnet/minecraft/class_1299$class_1300;");
        }
        public static net.minecraft.class_1299.class_1300 createMob(net.minecraft.class_1299.class_4049 a0, net.minecraft.class_1311 a1, java.util.function.UnaryOperator a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder#createMob(Lnet/minecraft/class_1299$class_4049;Lnet/minecraft/class_1311;Ljava/util/function/UnaryOperator;)Lnet/minecraft/class_1299$class_1300;");
        }
        public interface Living {
            net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Living defaultAttributes(java.util.function.Supplier a0);
        }
        public interface Mob extends net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Living {
            net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Mob defaultAttributes(java.util.function.Supplier a0);
        }
    }
}
