package net.neoforged.neoforge.attachment;

/** NeoForge 1.21.1 的 {@code IAttachmentCopyHandler}：实体复制（clone）时附件的拷贝语义。 */
public interface IAttachmentCopyHandler<T> {

    T copy(IAttachmentHolder holder, T attachment, boolean wasDeath);
}
