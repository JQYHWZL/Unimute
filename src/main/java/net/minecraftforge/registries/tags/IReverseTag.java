package net.minecraftforge.registries.tags;

import java.util.stream.Stream;
import net.minecraft.class_6862;
import net.minecraft.class_6880;

/**
 * 「某个值出现在哪些标签里」的反查视图（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名接口）。
 *
 * <p>上游只有三个成员，其中 {@code containsTag(ITag)} 是默认方法且**直接委托**给
 * {@code containsTag(tag.getKey())}——照抄这条委托，别在这里另写一套判据。
 *
 * <p><b>为什么后两条是 {@code default}</b>：本接口被接口注入表挂到原版 {@code Holder}
 * （{@code class_6880}）上。上游 {@code Holder} 本身已经有 {@code is(TagKey)} 与 {@code tags()}
 * （字节码 {@code javap -c net.minecraft.core.Holder}：两个 default 分别委托
 * {@code m_203656_}/{@code m_203616_}——即 intermediary {@code method_40220}/{@code method_40228}）。
 * 写成 abstract 的话，原版类不实现它们（类字节里没有这两个名字），模组一调就是
 * {@code AbstractMethodError}；写成委托后，走的是 Holder 自己的那两个方法，语义与上游逐条相同。
 */
public interface IReverseTag<V> {

    @SuppressWarnings("unchecked")
    default Stream<class_6862<V>> getTagKeys() {
        return ((class_6880<V>) this).method_40228();
    }

    @SuppressWarnings("unchecked")
    default boolean containsTag(class_6862<V> tagKey) {
        return ((class_6880<V>) this).method_40220(tagKey);
    }

    default boolean containsTag(ITag<V> tag) {
        return containsTag(tag.getKey());
    }
}
