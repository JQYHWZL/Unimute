package net.minecraftforge.common.extensions;

import com.google.gson.JsonObject;
import net.minecraft.class_2960;
import net.minecraft.class_3497;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeRawTagBuilder}：接口注入到 {@code class_3497}（TagBuilder）上。
 *
 * <h2>成员级对齐（本轮）</h2>
 *
 * <p>上游六个 default：{@code getRawBuilder}、{@code serializeTagAdditions(JsonObject)}（**空体**）、
 * {@code remove}/{@code removeElement}/{@code removeTag}/{@code replace}。
 *
 * <p><b>实现了</b>：{@link #serializeTagAdditions(JsonObject)} —— 上游就是空体（子类覆盖才写内容），
 * 这里照抄空体，不是我们省事。
 *
 * <p><b>未实现</b>：另五个都要在 {@code TagBuilder} 内部改状态（删除条目/替换），而 {@code class_3497}
 * 在我们视图里没有对应的可变入口——抛带码异常，不返回一个「没改过」的 builder。
 */
public interface IForgeRawTagBuilder {

    /**
     * @throws UnsupportedOperationException 恒抛：{@code class_3497} 在视图里没有取原生 builder 的入口
     */
    default class_3497 getRawBuilder() {
        throw unsupported("getRawBuilder");
    }

    /** 上游语义：默认空体（由子类写入额外 JSON）。 */
    default void serializeTagAdditions(final JsonObject tagJson) {
    }

    /**
     * @throws UnsupportedOperationException 恒抛：见类注释
     */
    default class_3497 remove(Object tagEntry, final String source) {
        throw unsupported("remove");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：见类注释
     */
    default class_3497 removeElement(final class_2960 elementId, final String source) {
        throw unsupported("removeElement");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：见类注释
     */
    default class_3497 removeTag(final class_2960 tagId, final String source) {
        throw unsupported("removeTag");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：见类注释
     */
    default class_3497 replace() {
        throw unsupported("replace");
    }

    private static UnsupportedOperationException unsupported(String member) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " IForgeRawTagBuilder#" + member + "：class_3497 在本仓视图里没有对应的可变入口");
    }
}
