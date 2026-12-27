package net.minecraftforge.common.extensions;

import com.google.gson.JsonObject;
import net.minecraft.class_2960;
import net.minecraft.class_3495;
import net.minecraft.class_3497;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeRawTagBuilder}：接口注入到 {@code class_3495}（{@code TagBuilder}）上。
 *
 * <h2>为什么这个类型必须存在</h2>
 *
 * <p>它被我们的**接口注入表**点名（{@code dev/unimute/host/forge-interface-injection.tsv}）。
 * 类型缺席时，模组字节在 link 期直接 {@code NoClassDefFoundError}。
 *
 * <h2>成员级面：按上游字节逐条对齐（五个，不是六个）</h2>
 *
 * <p>{@code javap -cp forge-1.20.1-47.4.28-universal.jar net.minecraftforge.common.extensions.IForgeRawTagBuilder}：
 *
 * <pre>
 * public default TagBuilder getRawBuilder();
 * public default void serializeTagAdditions(JsonObject);
 * public default TagBuilder remove(TagEntry, String);
 * public default TagBuilder removeElement(ResourceLocation, String);
 * public default TagBuilder removeTag(ResourceLocation, String);
 * </pre>
 *
 * <p>两个类型必须是 {@code class_3495}（{@code TagBuilder}）与 {@code class_3497}（{@code TagEntry}）——写成别的类
 * 描述符就对不上。上游<b>没有</b> {@code replace()}；早先这里多声明过一条，那是给上游没有的成员开了一条口径，
 * 已删。
 *
 * <p><b>实现了</b>：{@link #serializeTagAdditions(JsonObject)} 的空体（上游方法体只有一条 {@code return}，
 * 子类覆盖才写内容）；这一条照抄空体，不是我们省事。
 *
 * <p><b>签名对齐、调用即抛</b>：其余四条都要改 {@code TagBuilder} 内部的 {@code entries}/{@code remove} 两张私有表，
 * 并通过 {@code getRawBuilder()} 把自己交回去做链式调用。原版这类字段在我们视图里是私有的、也没有对应的放宽项；
 * 改法只有加 access widener（等于改原版类）或反射（运行期才知道成不成立），两条都不该在「不知道真相」时硬做。
 */
public interface IForgeRawTagBuilder {

    /**
     * 上游：链式调用交回自己。
     *
     * @throws UnsupportedOperationException 恒抛：{@code TagBuilder} 在视图里没有取原生 builder 的入口
     */
    default class_3495 getRawBuilder() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#getRawBuilder: 上游把注入到 TagBuilder 上的 "
                        + "this 交回，本仓没有可核实的方式把它转成 TagBuilder 视图");
    }

    /**
     * 上游：默认空体（{@code javap -c} 的方法体只有一条 {@code return}），子类覆盖才写内容。
     *
     * <p>这一条<b>照抄空体</b>：上游语义就是「默认什么都不做」。
     */
    default void serializeTagAdditions(JsonObject json) {
    }

    /**
     * 上游：按条目类型移除一条已有条目。
     *
     * @throws UnsupportedOperationException 恒抛：要改 TagBuilder 的私有 entries 表
     */
    default class_3495 remove(class_3497 entryType, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#remove: 上游改 TagBuilder 的私有 entries 表，"
                        + "该字段在本仓视图里没有放宽");
    }

    /**
     * 上游：移除一个元素条目。
     *
     * @throws UnsupportedOperationException 恒抛：同 {@link #remove}
     */
    default class_3495 removeElement(class_2960 id, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#removeElement: 同 remove，缺 TagBuilder 私有表访问");
    }

    /**
     * 上游：移除一个标签条目。
     *
     * @throws UnsupportedOperationException 恒抛：同 {@link #remove}
     */
    default class_3495 removeTag(class_2960 id, String name) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.extensions.IForgeRawTagBuilder#removeTag: 同 remove，缺 TagBuilder 私有表访问");
    }
    // region forge1211gen net/minecraftforge/common/extensions/IForgeRawTagBuilder
    default net.minecraft.class_3495 replace() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.extensions.IForgeRawTagBuilder#replace()Lnet/minecraft/class_3495;");
    }
    // endregion forge1211gen
}
