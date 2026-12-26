// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/ViewportEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public abstract class ViewportEvent extends Event {
    private final net.minecraft.class_757 renderer;
    private final net.minecraft.class_4184 camera;
    private final double partialTick;

    
    public ViewportEvent(net.minecraft.class_757 renderer, net.minecraft.class_4184 camera, double partialTick) {
        this.renderer = renderer;
        this.camera = camera;
        this.partialTick = partialTick;
    }

    
    public net.minecraft.class_757 getRenderer() {
        return renderer;
    }

    
    public net.minecraft.class_4184 getCamera() {
        return camera;
    }

    
    public double getPartialTick() {
        return partialTick;
    }

    
    public static class RenderFog extends ViewportEvent implements ICancellableEvent {
        private final net.minecraft.class_758.class_4596 mode;
        private final net.minecraft.class_5636 type;
        private float farPlaneDistance;
        private float nearPlaneDistance;
        private net.minecraft.class_6854 fogShape;

        
        public RenderFog(net.minecraft.class_758.class_4596 mode, net.minecraft.class_5636 type, net.minecraft.class_4184 camera, float partialTicks, float nearPlaneDistance, float farPlaneDistance, net.minecraft.class_6854 fogShape) {
            super(net.minecraft.class_310.method_1551().field_1773, camera, partialTicks);
            this.mode = mode;
            this.type = type;
            setFarPlaneDistance(farPlaneDistance);
            setNearPlaneDistance(nearPlaneDistance);
            setFogShape(fogShape);
        }

        
        public net.minecraft.class_758.class_4596 getMode() {
            return mode;
        }

        
        public net.minecraft.class_5636 getType() {
            return type;
        }

        
        public float getFarPlaneDistance() {
            return farPlaneDistance;
        }

        
        public float getNearPlaneDistance() {
            return nearPlaneDistance;
        }

        
        public net.minecraft.class_6854 getFogShape() {
            return fogShape;
        }

        
        public void setFarPlaneDistance(float distance) {
            farPlaneDistance = distance;
        }

        
        public void setNearPlaneDistance(float distance) {
            nearPlaneDistance = distance;
        }

        
        public void setFogShape(net.minecraft.class_6854 shape) {
            fogShape = shape;
        }

        
        public void scaleFarPlaneDistance(float factor) {
            farPlaneDistance *= factor;
        }

        
        public void scaleNearPlaneDistance(float factor) {
            nearPlaneDistance *= factor;
        }
    }

    
    public static class ComputeFogColor extends ViewportEvent {
        private float red;
        private float green;
        private float blue;

        
        public ComputeFogColor(net.minecraft.class_4184 camera, float partialTicks, float red, float green, float blue) {
            super(net.minecraft.class_310.method_1551().field_1773, camera, partialTicks);
            this.setRed(red);
            this.setGreen(green);
            this.setBlue(blue);
        }

        
        public float getRed() {
            return red;
        }

        
        public void setRed(float red) {
            this.red = red;
        }

        
        public float getGreen() {
            return green;
        }

        
        public void setGreen(float green) {
            this.green = green;
        }

        
        public float getBlue() {
            return blue;
        }

        
        public void setBlue(float blue) {
            this.blue = blue;
        }
    }

    
    public static class ComputeCameraAngles extends ViewportEvent {
        private float yaw;
        private float pitch;
        private float roll;

        
        public ComputeCameraAngles(net.minecraft.class_4184 camera, double renderPartialTicks, float yaw, float pitch, float roll) {
            super(net.minecraft.class_310.method_1551().field_1773, camera, renderPartialTicks);
            this.setYaw(yaw);
            this.setPitch(pitch);
            this.setRoll(roll);
        }

        
        public float getYaw() {
            return yaw;
        }

        
        public void setYaw(float yaw) {
            this.yaw = yaw;
        }

        
        public float getPitch() {
            return pitch;
        }

        
        public void setPitch(float pitch) {
            this.pitch = pitch;
        }

        
        public float getRoll() {
            return roll;
        }

        
        public void setRoll(float roll) {
            this.roll = roll;
        }
    }

    
    public static class ComputeFov extends ViewportEvent {
        private final boolean usedConfiguredFov;
        private double fov;

        
        public ComputeFov(net.minecraft.class_757 renderer, net.minecraft.class_4184 camera, double renderPartialTicks, double fov, boolean usedConfiguredFov) {
            super(renderer, camera, renderPartialTicks);
            this.usedConfiguredFov = usedConfiguredFov;
            this.setFOV(fov);
        }

        
        public double getFOV() {
            return fov;
        }

        
        public void setFOV(double fov) {
            this.fov = fov;
        }

        
        public boolean usedConfiguredFov() {
            return usedConfiguredFov;
        }
    }
}
