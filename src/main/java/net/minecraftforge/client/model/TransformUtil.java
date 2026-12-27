package net.minecraftforge.client.model;

import net.minecraft.class_4590;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 1.20.1 的 {@code Transformation}（{@code class_4590}）只暴露 {@code getMatrix()}：1.21 才有的
 * {@code isIdentity}/{@code transformPosition}/{@code transformNormal}/{@code applyOrigin}/
 * {@code blockCenterToCorner} 在这里按矩阵语义补齐，供本包的垫片使用。
 */
public final class TransformUtil {

    private TransformUtil() {}

    public static boolean isIdentity(class_4590 transform) {
        return transform.method_22936().equals(new Matrix4f());
    }

    public static void transformPosition(class_4590 transform, Vector4f position) {
        transform.method_22936().transform(position);
    }

    public static void transformNormal(class_4590 transform, Vector3f normal) {
        transform.method_22936().transformDirection(normal);
    }

    public static class_4590 applyOrigin(class_4590 transform, Vector3f origin) {
        if (isIdentity(transform)) {
            return transform;
        }
        return new class_4590(new Matrix4f(transform.method_22936()).translate(origin));
    }

    public static class_4590 blockCenterToCorner(class_4590 transform) {
        return applyOrigin(transform, new Vector3f(-0.5f, -0.5f, -0.5f));
    }
}
