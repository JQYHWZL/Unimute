// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-item-group-api-v1-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.client.itemgroup.v1;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-item-group-api-v1-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface FabricCreativeInventoryScreen {
    default int getCurrentPage() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#getCurrentPage()I");
    }
    default java.util.List getItemGroupsOnPage(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#getItemGroupsOnPage(I)Ljava/util/List;");
    }
    default int getPage(net.minecraft.class_1761 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#getPage(Lnet/minecraft/class_1761;)I");
    }
    default int getPageCount() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#getPageCount()I");
    }
    default net.minecraft.class_1761 getSelectedItemGroup() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#getSelectedItemGroup()Lnet/minecraft/class_1761;");
    }
    default boolean hasAdditionalPages() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#hasAdditionalPages()Z");
    }
    default boolean setSelectedItemGroup(net.minecraft.class_1761 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#setSelectedItemGroup(Lnet/minecraft/class_1761;)Z");
    }
    default boolean switchToNextPage() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#switchToNextPage()Z");
    }
    default boolean switchToPage(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#switchToPage(I)Z");
    }
    default boolean switchToPreviousPage() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen#switchToPreviousPage()Z");
    }
}
