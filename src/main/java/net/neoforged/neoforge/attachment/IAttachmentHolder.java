package net.neoforged.neoforge.attachment;

import net.minecraft.class_2487;

/** NeoForge 1.21.1 的 {@code IAttachmentHolder}：可挂附件的宿主（实体 / 方块实体 / 区块 / 关卡）。 */
public interface IAttachmentHolder {

    boolean hasAttachments();

    boolean hasData(AttachmentType<?> type);

    <T> T getData(AttachmentType<T> type);

    <T> T getExistingDataOrNull(AttachmentType<T> type);

    <T> T setData(AttachmentType<T> type, T data);

    <T> T removeData(AttachmentType<T> type);

    class_2487 serializeAttachments(net.minecraft.class_7225.class_7874 provider);

    void deserializeAttachments(net.minecraft.class_7225.class_7874 provider, class_2487 tag);
}
