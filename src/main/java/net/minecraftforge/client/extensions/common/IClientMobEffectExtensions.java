package net.minecraftforge.client.extensions.common;

import net.minecraft.class_1293;
import net.minecraft.class_1291;
import net.minecraft.class_329;
import net.minecraft.class_332;
import net.minecraft.class_485;

/**
 * {@code MobEffect} 的客户端扩展（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.extensions.common.IClientMobEffectExtensions}）。
 *
 * <p>语料一次都没引用这个类型（{@code phase=-}，0 个模组类），但它在 Forge 的客户端面里是公开的：
 * 玩家装的模组不限于我们手上这 45 件，少一个类型就是运行期 {@code NoClassDefFoundError}。
 * 所以类型与上游的 default 全部保留，行为按上游（{@code isVisibleIn*} 是 {@code true}，
 * 三个渲染钩子是 {@code false} = 不接管）。
 *
 * <p>上游原文（{@code forge-1.20.1-47.4.28-sources.jar}）：
 * {@code of(MobEffectInstance)} → {@code of(instance.m_19544_())}（getEffect），
 * {@code of(MobEffect)} → {@code effect.getEffectRendererInternal() instanceof ... ? r : DEFAULT}。
 */
public interface IClientMobEffectExtensions {

    /** 「没有扩展」的实例。上游：{@code new IClientMobEffectExtensions() { }}。 */
    IClientMobEffectExtensions DEFAULT = new IClientMobEffectExtensions() {};

    /** 上游：{@code of(instance.m_19544_())}。 */
    static IClientMobEffectExtensions of(class_1293 instance) {
        return of(instance.method_5579());
    }

    /** 上游：{@code effect.getEffectRendererInternal() instanceof IClientMobEffectExtensions r ? r : DEFAULT}。 */
    static IClientMobEffectExtensions of(class_1291 effect) {
        IClientMobEffectExtensions extension = ClientExtensionsLookup.extensionOf(effect, IClientMobEffectExtensions.class);
        return extension != null ? extension : DEFAULT;
    }

    /** 上游 default：{@code return true;}（背包里显示）。 */
    default boolean isVisibleInInventory(class_1293 instance) {
        return true;
    }

    /** 上游 default：{@code return true;}（HUD 上显示）。 */
    default boolean isVisibleInGui(class_1293 instance) {
        return true;
    }

    /** 上游 default：{@code return false;}（不接管，交回原版画）。 */
    default boolean renderInventoryIcon(class_1293 instance, class_485<?> screen, class_332 guiGraphics,
            int x, int y, int blitOffset) {
        return false;
    }

    /** 上游 default：{@code return false;}。 */
    default boolean renderInventoryText(class_1293 instance, class_485<?> screen, class_332 guiGraphics,
            int x, int y, int blitOffset) {
        return false;
    }

    /** 上游 default：{@code return false;}。 */
    default boolean renderGuiIcon(class_1293 instance, class_329 gui, class_332 guiGraphics,
            int x, int y, float z, float alpha) {
        return false;
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code renderInventoryIcon(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/client/gui/screens/inventory/EffectRenderingInventoryScreen;Lnet/minecraft/client/gui/GuiGraphics;III)Z}；未实现，调用即抛。 */
    default boolean renderInventoryIcon(net.minecraft.class_1293 a0, net.minecraft.class_485 a1, net.minecraft.class_332 a2, int a3, int a4, int a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.extensions.common.IClientMobEffectExtensions member=renderInventoryIcon capability=stub");
    }

    /** 上游成员 {@code renderInventoryText(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/client/gui/screens/inventory/EffectRenderingInventoryScreen;Lnet/minecraft/client/gui/GuiGraphics;III)Z}；未实现，调用即抛。 */
    default boolean renderInventoryText(net.minecraft.class_1293 a0, net.minecraft.class_485 a1, net.minecraft.class_332 a2, int a3, int a4, int a5) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.extensions.common.IClientMobEffectExtensions member=renderInventoryText capability=stub");
    }

    /** 上游成员 {@code renderGuiIcon(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/client/gui/Gui;Lnet/minecraft/client/gui/GuiGraphics;IIFF)Z}；未实现，调用即抛。 */
    default boolean renderGuiIcon(net.minecraft.class_1293 a0, net.minecraft.class_329 a1, net.minecraft.class_332 a2, int a3, int a4, float a5, float a6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.extensions.common.IClientMobEffectExtensions member=renderGuiIcon capability=stub");
    }
}
