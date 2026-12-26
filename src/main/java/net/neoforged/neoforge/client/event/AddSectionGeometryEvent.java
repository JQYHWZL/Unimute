// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/AddSectionGeometryEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import com.google.common.base.Preconditions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
public class AddSectionGeometryEvent extends Event {
    private final List<AdditionalSectionRenderer> additionalRenderers = new ArrayList<>();
    private final net.minecraft.class_2338 sectionOrigin;
    private final net.minecraft.class_1937 level;

    public AddSectionGeometryEvent(net.minecraft.class_2338 sectionOrigin, net.minecraft.class_1937 level) {
        this.sectionOrigin = sectionOrigin;
        this.level = level;
    }

    
    public void addRenderer(AdditionalSectionRenderer renderer) {
        additionalRenderers.add(renderer);
    }

    
    public List<AdditionalSectionRenderer> getAdditionalRenderers() {
        return additionalRenderers;
    }

    
    public net.minecraft.class_2338 getSectionOrigin() {
        return sectionOrigin;
    }

    
    public net.minecraft.class_1937 getLevel() {
        Preconditions.checkState(net.minecraft.class_310.method_1551().method_18854());
        return level;
    }

    
    @FunctionalInterface
    public interface AdditionalSectionRenderer {
        void render(SectionRenderingContext context);
    }

    public static final class SectionRenderingContext {
        private final Function<net.minecraft.class_1921, net.minecraft.class_4588> getOrCreateLayer;
        private final net.minecraft.class_1920 region;
        private final net.minecraft.class_4587 poseStack;

        
        public SectionRenderingContext(
                Function<net.minecraft.class_1921, net.minecraft.class_4588> getOrCreateLayer, net.minecraft.class_1920 region, net.minecraft.class_4587 poseStack) {
            this.getOrCreateLayer = getOrCreateLayer;
            this.region = region;
            this.poseStack = poseStack;
        }

        
        public net.minecraft.class_4588 getOrCreateChunkBuffer(net.minecraft.class_1921 type) {
            return getOrCreateLayer.apply(type);
        }

        
        public Object getQuadLighter(boolean smooth) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.neoforged.neoforge.client.event.AddSectionGeometryEvent$SectionRenderingContext member=getQuadLighter(Z) capability=stub");
        }

        public net.minecraft.class_4587 getPoseStack() {
            return poseStack;
        }

        
        public net.minecraft.class_1920 getRegion() {
            return region;
        }
    }
}
