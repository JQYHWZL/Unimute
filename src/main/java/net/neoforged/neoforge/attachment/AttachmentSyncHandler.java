package net.neoforged.neoforge.attachment;

import io.netty.buffer.ByteBuf;

/**
 * NeoForge 1.21.1 的 {@code AttachmentSyncHandler}：把附件写进网络缓冲。
 *
 * <p>1.20.1 没有 1.21 的 {@code StreamCodec} / {@code RegistryFriendlyByteBuf}，这里用 netty {@code ByteBuf}
 * 与 {@link #sendToPlayer} 的默认实现替代。
 */
public interface AttachmentSyncHandler<T> {

    void write(ByteBuf buf, T attachment, boolean initialSync);

    T read(IAttachmentHolder holder, ByteBuf buf, T previousValue);

    default boolean sendToPlayer(AttachmentHolder holder, net.minecraft.class_3222 to) {
        return true;
    }
}
