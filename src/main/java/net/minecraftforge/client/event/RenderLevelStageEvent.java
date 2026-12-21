package net.minecraftforge.client.event;

import java.util.Objects;
import net.minecraft.class_4587;
import net.minecraft.class_4184;
import net.minecraft.class_4604;
import net.minecraft.class_761;
import net.minecraftforge.eventbus.api.Event;

/**
 * 「世界渲染走到哪一段」（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.event.RenderLevelStageEvent}，按 {@code javap -p} 原文对齐）。
 *
 * <p>语料里 {@code getPoseStack()} 28 次、{@code getStage()} 15 次、{@code getCamera()} 10 次——
 * 这是模组往世界里画东西的唯一入口，所以八个 getter 与 {@link Stage} 的<b>十一个常量</b>都必须是真的：
 * 少一个常量就是模组 clinit 里的 {@code NoSuchFieldError}，而报错指向模组。
 *
 * <p>常量顺序照上游 {@code javap} 的输出，因为模组会 {@code switch} 它（枚举 switch 走 switchMap，
 * 序号变了分支就走错，而日志里一点痕迹都没有）。
 *
 * <p><b>未实现</b>：这个事件本身的派发（要在世界渲染的十一个段落上各插一次）。派发接上之前，
 * 模组登记的这个监听器不会被调用——那是「我们还没做」，不是模组的问题。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RenderLevelStageEvent extends Event {

    private final Stage stage;

    private final class_761 levelRenderer;

    private final class_4587 poseStack;

    private final org.joml.Matrix4f projectionMatrix;

    private final int renderTick;

    private final float partialTick;

    private final class_4184 camera;

    private final class_4604 frustum;

    public RenderLevelStageEvent(Stage stage, class_761 levelRenderer, class_4587 poseStack,
            org.joml.Matrix4f projectionMatrix, int renderTick, float partialTick,
            class_4184 camera, class_4604 frustum) {
        this.stage = Objects.requireNonNull(stage, "渲染阶段");
        this.levelRenderer = levelRenderer;
        this.poseStack = poseStack;
        this.projectionMatrix = projectionMatrix;
        this.renderTick = renderTick;
        this.partialTick = partialTick;
        this.camera = camera;
        this.frustum = frustum;
    }

    public Stage getStage() {
        return stage;
    }

    public class_761 getLevelRenderer() {
        return levelRenderer;
    }

    public class_4587 getPoseStack() {
        return poseStack;
    }

    public org.joml.Matrix4f getProjectionMatrix() {
        return projectionMatrix;
    }

    public int getRenderTick() {
        return renderTick;
    }

    public float getPartialTick() {
        return partialTick;
    }

    public class_4184 getCamera() {
        return camera;
    }

    public class_4604 getFrustum() {
        return frustum;
    }

    /** 渲染阶段（上游十一个常量，顺序即 {@code javap} 输出顺序）。 */
    public enum Stage {
        AFTER_SKY,
        AFTER_SOLID_BLOCKS,
        AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS,
        AFTER_CUTOUT_BLOCKS,
        AFTER_ENTITIES,
        AFTER_BLOCK_ENTITIES,
        AFTER_TRANSLUCENT_BLOCKS,
        AFTER_TRIPWIRE_BLOCKS,
        AFTER_PARTICLES,
        AFTER_WEATHER,
        /**
         * 上游这一段枚举常量带常量体（用它区分「画完之后」的两档），整个枚举类因此没有 {@code ACC_FINAL}
         * （上游 access=33 之外的 {@code ACC_ENUM} 组合）。这里保留一个空常量体，让类头与上游一致；
         * 枚举本来就不可继承，差异只在那一个 bit 上，而形状闸门判的正是那一个 bit。
         */
        AFTER_LEVEL {
        }
    }
}
