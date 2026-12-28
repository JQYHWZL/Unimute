// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-object-builder-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.impl.object.builder;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-object-builder-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface FabricEntityTypeImpl {
    void fabric_setAlwaysUpdateVelocity(java.lang.Boolean a0);
    public interface Builder {
        public static net.minecraft.class_1299.class_1300 createLiving(net.minecraft.class_1299.class_4049 a0, net.minecraft.class_1311 a1, java.util.function.UnaryOperator a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder#createLiving(Lnet/minecraft/class_1299$class_4049;Lnet/minecraft/class_1311;Ljava/util/function/UnaryOperator;)Lnet/minecraft/class_1299$class_1300;");
        }
        public static net.minecraft.class_1299.class_1300 createMob(net.minecraft.class_1299.class_4049 a0, net.minecraft.class_1311 a1, java.util.function.UnaryOperator a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder#createMob(Lnet/minecraft/class_1299$class_4049;Lnet/minecraft/class_1311;Ljava/util/function/UnaryOperator;)Lnet/minecraft/class_1299$class_1300;");
        }
        void fabric_setLivingEntityBuilder(net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Living a0);
        void fabric_setMobEntityBuilder(net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Mob a0);
        public static class Living implements net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Living {
            public Living() {
                super();
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Living#<init>()V");
            }
            public net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Living defaultAttributes(java.util.function.Supplier a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Living#defaultAttributes(Ljava/util/function/Supplier;)Lnet/fabricmc/fabric/api/object/builder/v1/entity/FabricEntityType$Builder$Living;");
            }
            public void onBuild(net.minecraft.class_1299 a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Living#onBuild(Lnet/minecraft/class_1299;)V");
            }
        }
        public static final class Mob extends net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Living implements net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Mob {
            public Mob() {
                super();
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Mob#<init>()V");
            }
            public net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType.Builder.Mob defaultAttributes(java.util.function.Supplier a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Mob#defaultAttributes(Ljava/util/function/Supplier;)Lnet/fabricmc/fabric/api/object/builder/v1/entity/FabricEntityType$Builder$Mob;");
            }
            public void onBuild(net.minecraft.class_1299 a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.impl.object.builder.FabricEntityTypeImpl.Builder.Mob#onBuild(Lnet/minecraft/class_1299;)V");
            }
        }
    }
}
