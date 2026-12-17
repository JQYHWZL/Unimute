package net.minecraftforge.client.gui.overlay;

import net.minecraft.class_2960;

/**
 * 带名字的叠加层（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.gui.overlay.NamedGuiOverlay}）。
 *
 * <p>上游是一个 {@code record}：{@code record NamedGuiOverlay(ResourceLocation id, IGuiOverlay overlay)}。
 * 记录在这里必须也是 record——{@code RenderGuiOverlayEvent} 一族的访问器是 {@code id()}/{@code overlay()}/
 * {@code type()}，而且模组会把它当键放进 {@code Map}（record 的 equals/hashCode 就是那两个分量）。
 *
 * <p><b>与模组的优先级</b>：本类是我们<b>主路径上的实现</b>——我们自己的宿主代码会直接调用它；
 * 模组若自带同名类，那一份仍可覆盖（一个名字一个定义者），但本类不是兜底。
 */
public record NamedGuiOverlay(class_2960 id, IGuiOverlay overlay) {
}
