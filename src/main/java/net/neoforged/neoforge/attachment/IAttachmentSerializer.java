package net.neoforged.neoforge.attachment;

import net.minecraft.class_2487;

/** NeoForge 1.21.1 的 {@code IAttachmentSerializer}：附件与 NBT 之间的存取。 */
public interface IAttachmentSerializer<T> {

    T read(IAttachmentHolder holder, class_2487 tag);

    class_2487 write(T attachment);
}
