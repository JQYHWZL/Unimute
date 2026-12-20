package net.minecraftforge.common.extensions;

import com.google.gson.JsonObject;
import net.minecraft.class_2960;
import net.minecraft.class_3495;
import net.minecraft.class_3497;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeRawTagBuilder}。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：已对齐（shape 对齐，行为见下表）</h2>
 *
 * <p>上游五个成员逐个照抄（{@code libs/shim-surface/shim-surface-gaps.tsv} 里那五行已消），全部抛
 * {@link UnsupportedOperationException}，理由是一族：上游这四个「remove*」都要改 {@link class_3495}
 * （{@code TagBuilder}）内部的 {@code entries}/{@code remove} 两张私有表，并通过 {@code getRawBuilder()} 把
 * 自己交回去做链式调用。原版这类字段在我们视图里是私有的、也没有对应的放宽项，改法只有两条：
 * 加 access widener（等于改原版类）或反射（运行期才知道成不成立）。两条都不该在「不知道真相」时硬做，
 * 所以先对齐签名、调用即抛，并在消息里点名缺的是哪张表。
 */
public interface IForgeRawTagBuilder {

    /** 上游：链式调用交回自己。 */
    default class_3495 getRawBuilder() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#getRawBuilder: 上游把 TagBuilder 自己 "
                        + "(this) 交回，本接口是注入到 TagBuilder 上的，没有可核实的方式把它转成 TagBuilder 视图");
    }

    /** 上游：按条目类型移除一条已有条目。 */
    default class_3495 remove(class_3497 entryType, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#remove: 上游改 TagBuilder 的私有 entries 表，"
                        + "该字段在本仓视图里没有放宽");
    }

    /** 上游：移除一个元素条目。 */
    default class_3495 removeElement(class_2960 id, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#removeElement: 同 remove，缺 TagBuilder 私有表访问");
    }

    /** 上游：移除一个标签条目。 */
    default class_3495 removeTag(class_2960 id, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#removeTag: 同 remove，缺 TagBuilder 私有表访问");
    }

    /** 上游：把本 builder 的「增补项」序列化进 json（原版只序列化累积项）。 */
    default void serializeTagAdditions(JsonObject json) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#serializeTagAdditions: 上游读 TagBuilder 的 "
                        + "新增条目并写进 json，缺同一处私有表访问");
    }
}
