package net.minecraftforge.registries;

import java.util.Optional;
import net.minecraft.class_5321;
import net.minecraft.class_6862;
import net.minecraft.class_6880;
import net.minecraft.class_6885;
import net.minecraft.class_7871;

/**
 * 上游 {@code NamespacedWrapper$1}：{@code NamespacedWrapper#holderGetter()} 返回的
 * {@code HolderGetter<T>} 视图。
 *
 * <p>上游把 {@code findGetter} 的两个方法转给包装器自己的取 Holder / 取标签实现；这里同样转给
 * {@link NamespacedWrapper} 的同名包内方法，不另造一份缓存。
 */
class NamespacedWrapper$1<T> implements class_7871<T> {

    private final NamespacedWrapper<T> wrapper;

    NamespacedWrapper$1(NamespacedWrapper<T> wrapper) {
        this.wrapper = wrapper;
    }

    @Override
    public Optional<class_6880.class_6883<T>> method_46746(class_5321<T> key) {
        return Optional.of(method_46747(key));
    }

    @Override
    public class_6880.class_6883<T> method_46747(class_5321<T> key) {
        return wrapper.getHolderOrThrow(key);
    }

    @Override
    public Optional<class_6885.class_6888<T>> method_46733(class_6862<T> tag) {
        return Optional.of(method_46735(tag));
    }

    @Override
    public class_6885.class_6888<T> method_46735(class_6862<T> tag) {
        return wrapper.getTagOrThrow(tag);
    }
}
