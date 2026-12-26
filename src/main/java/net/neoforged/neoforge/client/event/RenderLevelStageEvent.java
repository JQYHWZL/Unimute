// ported from upstream NeoForge 1.21.1 net/neoforged/neoforge/client/event/RenderLevelStageEvent.java (behaviour copied; type names translated to 1.20.1 intermediary)
package net.neoforged.neoforge.client.event;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import net.neoforged.neoforge.common.NeoForge;
// 上游这个文件用的是 `org.joml.Matrix4f`（JOML 的顶层类）。移植时只翻了类型名、漏了 import，
// 于是 `Matrix4f` 成了裸名。javac 会把它当成「某个类的嵌套类找不到」，报 member-absent——
// 这类错误在 100 条噪音里根本看不出来，但它是**编译期**就能发现的机械疏漏。
import org.joml.Matrix4f;
public class RenderLevelStageEvent extends Event {
    private final Stage stage;
    private final net.minecraft.class_761 levelRenderer;
    private final net.minecraft.class_4587 poseStack;
    private final Matrix4f modelViewMatrix;
    private final Matrix4f projectionMatrix;
    private final int renderTick;
    private final net.minecraft.class_9779 partialTick;
    private final net.minecraft.class_4184 camera;
    private final net.minecraft.class_4604 frustum;

    public RenderLevelStageEvent(Stage stage, net.minecraft.class_761 levelRenderer,  net.minecraft.class_4587 poseStack, Matrix4f modelViewMatrix, Matrix4f projectionMatrix, int renderTick, net.minecraft.class_9779 partialTick, net.minecraft.class_4184 camera, net.minecraft.class_4604 frustum) {
        this.stage = stage;
        this.levelRenderer = levelRenderer;
        this.poseStack = poseStack != null ? poseStack : new net.minecraft.class_4587();
        this.modelViewMatrix = modelViewMatrix;
        this.projectionMatrix = projectionMatrix;
        this.renderTick = renderTick;
        this.partialTick = partialTick;
        this.camera = camera;
        this.frustum = frustum;
    }

    
    public Stage getStage() {
        return stage;
    }

    
    public net.minecraft.class_761 getLevelRenderer() {
        return levelRenderer;
    }

    
    public net.minecraft.class_4587 getPoseStack() {
        return poseStack;
    }

    
    public Matrix4f getModelViewMatrix() {
        return modelViewMatrix;
    }

    
    public Matrix4f getProjectionMatrix() {
        return projectionMatrix;
    }

    
    public int getRenderTick() {
        return renderTick;
    }

    
    public net.minecraft.class_9779 getPartialTick() {
        return partialTick;
    }

    
    public net.minecraft.class_4184 getCamera() {
        return camera;
    }

    
    public net.minecraft.class_4604 getFrustum() {
        return frustum;
    }

    
    public static class RegisterStageEvent extends Event implements IModBusEvent {
        
        public Stage register(net.minecraft.class_2960 name,  net.minecraft.class_1921 renderType) throws IllegalArgumentException {
            return Stage.register(name, renderType);
        }
    }

    
    public static class Stage {
        private static final Map<net.minecraft.class_1921, Stage> RENDER_TYPE_STAGES = new HashMap<>();

        
        public static final Stage AFTER_SKY = register("after_sky", null);
        
        public static final Stage AFTER_SOLID_BLOCKS = register("after_solid_blocks", net.minecraft.class_1921.method_23577());
        
        public static final Stage AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS = register("after_cutout_mipped_blocks", net.minecraft.class_1921.method_23579());
        
        public static final Stage AFTER_CUTOUT_BLOCKS = register("after_cutout_blocks", net.minecraft.class_1921.method_23581());
        
        public static final Stage AFTER_ENTITIES = register("after_entities", null);
        
        public static final Stage AFTER_BLOCK_ENTITIES = register("after_block_entities", null);
        
        public static final Stage AFTER_TRANSLUCENT_BLOCKS = register("after_translucent_blocks", net.minecraft.class_1921.method_23583());
        
        public static final Stage AFTER_TRIPWIRE_BLOCKS = register("after_tripwire_blocks", net.minecraft.class_1921.method_29997());
        
        public static final Stage AFTER_PARTICLES = register("after_particles", null);
        
        public static final Stage AFTER_WEATHER = register("after_weather", null);
        
        public static final Stage AFTER_LEVEL = register("after_level", null);

        private final String name;

        private Stage(String name) {
            this.name = name;
        }

        private static Stage register(net.minecraft.class_2960 name,  net.minecraft.class_1921 renderType) throws IllegalArgumentException {
            Stage stage = new Stage(name.toString());
            if (renderType != null && RENDER_TYPE_STAGES.putIfAbsent(renderType, stage) != null)
                throw new IllegalArgumentException("Attempted to replace an existing RenderLevelStageEvent.Stage for a net.minecraft.class_1921: Stage = " + stage + ", net.minecraft.class_1921 = " + renderType);
            return stage;
        }

        private static Stage register(String name,  net.minecraft.class_1921 renderType) throws IllegalArgumentException {
            return register(net.minecraft.class_2960.method_12829(name), renderType);
        }

        @Override
        public String toString() {
            return this.name;
        }

        
        
        public static Stage fromRenderType(net.minecraft.class_1921 renderType) {
            return RENDER_TYPE_STAGES.get(renderType);
        }
    }
}
