package net.minecraftforge.registries;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * 上游 {@code ForgeRegistry$1}：{@code ForgeRegistry#iterator()} 的匿名迭代器。
 *
 * <p>上游按 id 的可用位集扫表、用 {@code cur/next} 两个格子实现（见 {@code javap -p -c}）；
 * 我们这边同一张表的取值来自本次运行的原版注册表，所以按同一份值快照逐个吐，语义等价：
 * {@code hasNext()} 为假时 {@code next()} 按 {@link Iterator} 契约抛 {@link NoSuchElementException}。
 */
class ForgeRegistry$1<T> implements Iterator<T> {

    private final List<T> values;
    private int position;

    ForgeRegistry$1(ForgeRegistry<T> registry) {
        this.values = List.copyOf(registry.getValues());
    }

    @Override
    public boolean hasNext() {
        return position < values.size();
    }

    @Override
    public T next() {
        if (!hasNext()) {
            throw new NoSuchElementException();
        }
        return values.get(position++);
    }
}
