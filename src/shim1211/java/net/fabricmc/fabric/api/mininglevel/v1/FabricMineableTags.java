package net.fabricmc.fabric.api.mininglevel.v1;

import net.minecraft.class_2248;
import net.minecraft.class_2960;
import net.minecraft.class_6862;
import net.minecraft.class_7924;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code FabricMineableTags}：两张 {@code fabric:mineable/*} 方块标签。
 *
 * <p>依据：上游字节码（{@code javap -p -c}）——字段经私有 {@code register(String)} 造出：
 * {@code class_6862.method_40092(class_7924.field_41254, class_2960.method_60655("fabric", name))}（方块注册表键）；
 * 字段名与注册名（{@code mineable/sword}、{@code mineable/shears}）逐条取自 {@code <clinit>}。
 */
public final class FabricMineableTags {

    public static final class_6862<class_2248> SWORD_MINEABLE = register("mineable/sword");
    public static final class_6862<class_2248> SHEARS_MINEABLE = register("mineable/shears");

    private FabricMineableTags() {
    }

    private static class_6862<class_2248> register(String name) {
        return class_6862.method_40092(class_7924.field_41254, class_2960.method_60655("fabric", name));
    }
}
