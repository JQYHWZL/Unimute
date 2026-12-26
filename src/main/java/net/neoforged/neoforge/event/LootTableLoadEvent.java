// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/LootTableLoadEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event;

import java.util.Objects;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class LootTableLoadEvent extends Event implements ICancellableEvent {
    private final net.minecraft.class_7225.class_7874 registries;
    private final net.minecraft.class_2960 name;
    private net.minecraft.class_52 table;

    
    private net.minecraft.class_5321<net.minecraft.class_52> key;

    
    @Deprecated
    public LootTableLoadEvent(net.minecraft.class_2960 name, net.minecraft.class_52 table) {
        this(net.minecraft.class_5455.field_40585, name, table);
    }

    
    public LootTableLoadEvent(net.minecraft.class_7225.class_7874 registries, net.minecraft.class_2960 name, net.minecraft.class_52 table) {
        this.registries = registries;
        this.name = name;
        this.table = table;
    }

    
    public net.minecraft.class_7225.class_7874 getRegistries() {
        return this.registries;
    }

    public net.minecraft.class_2960 getName() {
        return this.name;
    }

    public net.minecraft.class_5321<net.minecraft.class_52> getKey() {
        if (this.key == null) {
            this.key = net.minecraft.class_5321.method_29179(net.minecraft.class_7924.field_50079, name);
        }
        return this.key;
    }

    public net.minecraft.class_52 getTable() {
        return this.table;
    }

    public void setTable(net.minecraft.class_52 table) {
        Objects.requireNonNull(table);
        this.table = table;
    }
}
