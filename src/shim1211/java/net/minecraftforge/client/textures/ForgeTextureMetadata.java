package net.minecraftforge.client.textures;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.util.Optional;
import net.minecraft.class_2960;
import net.minecraft.class_3270;
import net.minecraft.class_3298;
import net.minecraft.class_3518;

/**
 * 纹理元数据（{@code .mcmeta}）里的 {@code "forge"} 段（对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.textures.ForgeTextureMetadata}）。
 *
 * <p>上游原文逐条照抄：{@code EMPTY = new ForgeTextureMetadata(null)}、
 * {@code forResource(resource)} = {@code resource.getMetadata().getSection(SERIALIZER)}，取不到就是 {@code EMPTY}；
 * 段里有 {@code "loader"} 就按名字去 {@link TextureAtlasSpriteLoaderManager#get} 查，
 * **查不到抛 {@code JsonSyntaxException}**（上游原话：一个写错的 loader 名是制品缺陷，不许静默当成没有）。
 *
 * <p>点名核对过的名字：{@code Resource#metadata()} = {@code class_3298.method_14481}，
 * {@code ResourceMetadata#getSection(serializer)} = {@code class_7368.method_43041}，
 * {@code MetadataSectionSerializer} = {@code class_3270}（两参：{@code getMetadataSectionName}/{@code fromJson}），
 * {@code GsonHelper.getAsString} = {@code class_3518.method_15265}。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class ForgeTextureMetadata {

    public static final ForgeTextureMetadata EMPTY = new ForgeTextureMetadata(null);

    public static final class_3270<ForgeTextureMetadata> SERIALIZER = new Serializer();

    public static ForgeTextureMetadata forResource(class_3298 resource) throws IOException {
        Optional<ForgeTextureMetadata> metadata = resource.method_14481().method_43041(SERIALIZER);
        return metadata.isEmpty() ? EMPTY : metadata.get();
    }

    private final ITextureAtlasSpriteLoader loader;

    public ForgeTextureMetadata(ITextureAtlasSpriteLoader loader) {
        this.loader = loader;
    }

    /** 上游 {@code @Nullable}：这个纹理没有指定自定义加载器。 */
    public ITextureAtlasSpriteLoader getLoader() {
        return loader;
    }

    private static final class Serializer implements class_3270<ForgeTextureMetadata> {

        @Override
        public String method_14420() {
            return "forge";
        }

        /** 上游（mojmap 名）的 {@code fromJson}：与 {@link #method_14421(JsonObject)} 是同一个实现。 */
        public ForgeTextureMetadata fromJson(JsonObject json) {
            return method_14421(json);
        }

        @Override
        public ForgeTextureMetadata method_14421(JsonObject json) {
            if (!json.has("loader")) {
                return new ForgeTextureMetadata(null);
            }
            class_2960 loaderName = class_2960.method_60654(class_3518.method_15265(json, "loader"));
            ITextureAtlasSpriteLoader loader = TextureAtlasSpriteLoaderManager.get(loaderName);
            if (loader == null) {
                throw new JsonSyntaxException("Unknown TextureAtlasSpriteLoader " + loaderName);
            }
            return new ForgeTextureMetadata(loader);
        }
            // region forge1211gen net/minecraftforge/client/textures/ForgeTextureMetadata$Serializer
        public java.lang.String getMetadataSectionName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.textures.ForgeTextureMetadata.Serializer#getMetadataSectionName()Ljava/lang/String;");
        }
        // endregion forge1211gen
    }
    // region forge1211gen net/minecraftforge/client/textures/ForgeTextureMetadata
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.textures.ForgeTextureMetadata#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.textures.ForgeTextureMetadata#hashCode()I");
    }
    public net.minecraftforge.client.textures.ITextureAtlasSpriteLoader loader() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.textures.ForgeTextureMetadata#loader()Lnet/minecraftforge/client/textures/ITextureAtlasSpriteLoader;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.textures.ForgeTextureMetadata#toString()Ljava/lang/String;");
    }
    // endregion forge1211gen
}
