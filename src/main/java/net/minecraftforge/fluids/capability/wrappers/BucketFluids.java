package net.minecraftforge.fluids.capability.wrappers;

import net.minecraft.class_1755;
import net.minecraft.class_3611;

/**
 * 上游 Forge 给 {@code BucketItem}（{@code class_1755}）补的 {@code getFluid()}：1.20.1 的编译视图里
 * 原版类只留了私有字段 {@code field_7905}，这里按字段读回来。
 */
final class BucketFluids {

    private BucketFluids() {}

    static class_3611 fluidOf(class_1755 bucket) {
        try {
            java.lang.reflect.Field content = class_1755.class.getDeclaredField("field_7905");
            content.setAccessible(true);
            return (class_3611) content.get(bucket);
        } catch (ReflectiveOperationException unreadable) {
            throw new IllegalStateException("BucketItem 的 fluid 字段（field_7905）读不到", unreadable);
        }
    }
}
