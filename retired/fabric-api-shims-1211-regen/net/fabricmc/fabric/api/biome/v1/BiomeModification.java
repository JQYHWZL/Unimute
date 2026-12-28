package net.fabricmc.fabric.api.biome.v1;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 上游 {@code fabric-api 0.92.2+1.20.1} 的 {@code net.fabricmc.fabric.api.biome.v1.BiomeModification}：
 * 由 {@link BiomeModifications#create(net.minecraft.class_2960)} 造出、按阶段登记的一条世界生成修改。
 *
 * <p>依据：上游字节码（{@code javap -p}）——一个 {@code class_2960} 字段、包私有构造器
 * {@code (class_2960)}、两个公开 {@code add} 重载。
 *
 * <p>上游语义要求把这条修改登记进「按 {@link ModificationPhase} 排序的世界生成修改管线」。
 * 我们还没有承载这条管线的实现，所以两个 {@code add} 按既定口径带码拒绝
 * （{@code SHIM_MEMBER_UNIMPLEMENTED}），不返回假值。
 */
public class BiomeModification {

    private final net.minecraft.class_2960 id;

    BiomeModification(net.minecraft.class_2960 id) {
        this.id = id;
    }

    public BiomeModification add(ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            Consumer<BiomeModificationContext> modifier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " BiomeModification#add 需要世界生成修改管线，宿主还没有这一块（biome modification=" + id + "）");
    }

    public BiomeModification add(ModificationPhase phase, Predicate<BiomeSelectionContext> selector,
            BiConsumer<BiomeSelectionContext, BiomeModificationContext> modifier) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " BiomeModification#add 需要世界生成修改管线，宿主还没有这一块（biome modification=" + id + "）");
    }
}
