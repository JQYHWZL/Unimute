// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/CalculateDetachedCameraDistanceEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class CalculateDetachedCameraDistanceEvent extends Event {
    private final net.minecraft.class_4184 camera;
    private final boolean cameraFlipped;
    private final float entityScale;

    private float distance;

    
    public CalculateDetachedCameraDistanceEvent(net.minecraft.class_4184 camera, boolean cameraFlipped, float entityScale, float distance) {
        this.camera = camera;
        this.cameraFlipped = cameraFlipped;
        this.entityScale = entityScale;
        this.distance = distance;
    }

    
    public net.minecraft.class_4184 getCamera() {
        return camera;
    }

    
    public boolean isCameraFlipped() {
        return cameraFlipped;
    }

    
    public float getEntityScalingFactor() {
        return entityScale;
    }

    
    public float getDistance() {
        return distance;
    }

    
    public void setDistance(float distance) {
        this.distance = distance;
    }
}
