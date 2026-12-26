package net.neoforged.neoforge.client.textures;

import net.minecraft.class_1058;
import net.minecraft.class_1059;
import net.minecraft.class_1920;
import net.minecraft.class_2338;
import net.minecraft.class_2960;
import net.minecraft.class_3610;

/**
 * NeoForge 1.21.1 的 {@code FluidSpriteCache}：按流体状态查静/流/覆盖三张图集 sprite。
 *
 * <p>已实现：{@link #getFluidSprites}（走 Forge 侧同形的 {@code IClientFluidTypeExtensions}）与
 * {@link #reload}（取 blocks 图集、记住 missing 图）。1.20.1 的 {@code TextureAtlas} 没有 1.21 的
 * {@code getTextures()} 映射表，因此按 sprite 键现查（{@code method_4608}）。
 */
public final class FluidSpriteCache {

    private static class_1059 atlas = null;
    private static class_1058 missingSprite = null;

    private FluidSpriteCache() {
    }

    public static class_1058[] getFluidSprites(class_1920 p0, class_2338 p1, class_3610 p2) {
        net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions props =
                net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(p2);
        class_2960 overlay = props.getOverlayTexture(p2, p0, p1);
        return new class_1058[] {
                sprite(props.getStillTexture(p2, p0, p1)),
                sprite(props.getFlowingTexture(p2, p0, p1)),
                overlay == null ? null : sprite(overlay),
        };
    }

    private static class_1058 sprite(class_2960 texture) {
        if (atlas == null) {
            return missingSprite;
        }
        class_1058 found = atlas.method_4608(texture);
        return found == null ? missingSprite : found;
    }

    public static void reload() {
        atlas = net.minecraft.class_310.method_1551().method_1554().method_24153(class_1059.field_5275);
        if (atlas != null) {
            class_1058 missing = atlas.method_4608(new class_2960("missingno"));
            missingSprite = missing == null ? atlas.method_4608(new class_2960("missing")) : missing;
        }
    }
}
