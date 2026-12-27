// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-loot-api-v3-0.102.0.jar) sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1；不要手改，改请改生成器
package net.fabricmc.fabric.api.loot.v3;

/**
 * 上游 net.fabricmc:fabric-api:0.102.0+1.21.1 (fabric-loot-api-v3-0.102.0.jar)（sha256=fd021e3ea8d043805207f39d43ac4b358629b30f0d9280ffc5a886a433291bd1）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public final class LootTableEvents {
    public static final net.fabricmc.fabric.api.event.Event ALL_LOADED = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/loot/v3/LootTableEvents#ALL_LOADED");
    public static final net.fabricmc.fabric.api.event.Event MODIFY = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/loot/v3/LootTableEvents#MODIFY");
    public static final net.fabricmc.fabric.api.event.Event REPLACE = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/fabric/api/loot/v3/LootTableEvents#REPLACE");
    public interface Loaded {
        void onLootTablesLoaded(net.minecraft.class_3300 a0, net.minecraft.class_2378 a1);
    }
    public interface Modify {
        void modifyLootTable(net.minecraft.class_5321 a0, net.minecraft.class_52.class_53 a1, net.fabricmc.fabric.api.loot.v3.LootTableSource a2, net.minecraft.class_7225.class_7874 a3);
    }
    public interface Replace {
        net.minecraft.class_52 replaceLootTable(net.minecraft.class_5321 a0, net.minecraft.class_52 a1, net.fabricmc.fabric.api.loot.v3.LootTableSource a2, net.minecraft.class_7225.class_7874 a3);
    }
}
