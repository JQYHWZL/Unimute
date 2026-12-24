package net.minecraftforge.client.model.renderable;

import java.util.Arrays;
import net.minecraft.class_2350;
import net.minecraft.class_2680;
import net.minecraft.class_5819;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Vector4f;

/**
 * 可渲染的已烘焙模型（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.client.model.renderable.BakedModelRenderable}）。
 *
 * <p>本文件只写上游嵌套 record {@code BakedModelRenderable.Context}：渲染时的那组上下文
 * （方块状态、可见面数组、随机源、种子、模型数据、染色）。{@code ALL_FACES_AND_NULL} 是
 * 「全部方向 + 末尾一个 null」的数组（上游 {@code Arrays.copyOf(Direction.values(), len+1)}），
 * {@code WHITE} 为 {@code (1,1,1,1)}；一个参数的构造器按上游默认值折成全参构造器。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class BakedModelRenderable {

    /** 上游 {@code BakedModelRenderable.Context}（record）：烘焙模型渲染上下文。 */
    public record Context(class_2680 state, class_2350[] faces, class_5819 randomSource, long seed, ModelData data,
            org.joml.Vector4f tint) {

        private static final class_2350[] ALL_FACES_AND_NULL = Arrays.copyOf(class_2350.values(),
                class_2350.values().length + 1);

        private static final Vector4f WHITE = new Vector4f(1.0f, 1.0f, 1.0f, 1.0f);

        public Context(ModelData data) {
            this(null, ALL_FACES_AND_NULL, class_5819.method_43047(), 42L, data, WHITE);
        }
    }
}
