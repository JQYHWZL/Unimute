package net.minecraftforge.client.textures;

import net.minecraft.class_1011;
import net.minecraft.class_1058;
import net.minecraft.class_1079;
import net.minecraft.class_2960;
import net.minecraft.class_3298;
import net.minecraft.class_7764;
import net.minecraft.class_7771;

/**
 * 自定义图集精灵（texture atlas sprite）的加载器（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.textures.ITextureAtlasSpriteLoader}）。
 *
 * <p>上游：模组在自己纹理的 {@code .mcmeta} 里写
 * <pre>{ "forge": { "loader": "examplemod:example_tas_loader" } }</pre>
 * 我们按名字查到实例后，把 {@code loadContents}/{@code makeSprite} 交给它。
 *
 * <p>这里只写接口本身：两条方法都是抽象声明（由模组的实现给），一个成员都不缺、描述符逐字对上游——
 * 描述符里带着 {@code class_1011}（NativeImage）/{@code class_7764}（SpriteContents）/{@code class_7771}（FrameSize）/{@code class_1079}（AnimationMetadataSection）
 * 这些类型，错一个字模组的实现类就 {@code AbstractMethodError}。
 *
 * <p>注册入口在 Forge 的 {@code RegisterTextureAtlasSpriteLoadersEvent} 上，本仓还没有那个事件类
 * （{@code client/event/**} 归 L5）；{@link TextureAtlasSpriteLoaderManager#init()} 因此带码抛。
 */
public interface ITextureAtlasSpriteLoader {

    class_7764 loadContents(class_2960 name, class_3298 resource, class_7771 frameSize, class_1011 image,
            class_1079 animationMeta, ForgeTextureMetadata forgeMeta);

    class_1058 makeSprite(class_2960 atlasName, class_7764 contents, int atlasWidth, int atlasHeight,
            int spriteX, int spriteY, int mipmapLevel);
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code makeSprite(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/texture/SpriteContents;IIIII)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;}；未实现，调用即抛。 */
    default net.minecraft.class_1058 makeSprite(net.minecraft.class_2960 a0, net.minecraft.class_7764 a1, int a2, int a3, int a4, int a5, int a6) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.textures.ITextureAtlasSpriteLoader member=makeSprite capability=stub");
    }
}
