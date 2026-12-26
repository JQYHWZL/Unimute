// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/event/entity/living/SpawnClusterSizeEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.event.entity.living;

public class SpawnClusterSizeEvent extends LivingEvent {
    private int size;

    public SpawnClusterSizeEvent(net.minecraft.class_1308 entity) {
        super(entity);
        this.size = entity.method_5945();
    }

    
    public int getSize() {
        return size;
    }

    
    public void setSize(int size) {
        this.size = size;
    }

    @Override
    public net.minecraft.class_1308 getEntity() {
        return (net.minecraft.class_1308) super.getEntity();
    }
}
