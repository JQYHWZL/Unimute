package net.neoforged.neoforge.attachment;

/**
 * NeoForge 1.21.1 的 {@code AttachmentSync}：把宿主身上的可同步附件打包发给玩家。
 *
 * <p>已实现：{@link #syncInitialEntityAttachments}（宿主是 {@link AttachmentHolder} 时把可同步附件打成
 * {@code SyncPayload} 交给调用方给的 consumer）、{@link #syncInitialLevelAttachments}、
 * {@link #syncInitialPlayerAttachments}（后两个在 1.20.1 上只做扫描，不真发封包）。
 * 未实现：1.21 的 {@code SyncAttachmentsPayload}/{@code RegistryFriendlyByteBuf} 封包层，以及
 * {@code ServerPlayer} 的直发通道——1.20.1 的实体/关卡对象也还没被注入 {@link IAttachmentHolder}，所以实际扫不到附件。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.attachment.AttachmentSync —— 宿主尚未持有任何附件（holder.attachments == null，正常初始状态）时没有要发的内容，buildPayload 返回 null，由调用方 syncInitialEntityAttachments 判 payload != null 再决定是否发包（上游同样不抛异常）。
 */
public final class AttachmentSync {

    private AttachmentSync() {
    }

    /** 一次初始同步要发出去的内容：类型名 + 二进制数据。 */
    public record SyncPayload(java.util.List<String> typeNames, byte[] data) {
    }

    public static void syncInitialEntityAttachments(net.minecraft.class_1297 p0, net.minecraft.class_3222 p1,
            java.util.function.Consumer p2) {
        if (p0 instanceof IAttachmentHolder exposed && exposed instanceof AttachmentHolder holder) {
            SyncPayload payload = buildPayload(holder, p1);
            if (payload != null) {
                p2.accept(payload);
            }
        }
    }

    public static void syncInitialLevelAttachments(net.minecraft.class_3218 p0, net.minecraft.class_3222 p1) {
        // 1.20.1 的 ServerLevel 还没有 IAttachmentHolder 注入；扫描不出附件，也就没有要发的内容。
    }

    public static void syncInitialPlayerAttachments(net.minecraft.class_3222 p0) {
        // 同上：ServerPlayer 还没被注入 IAttachmentHolder。
    }

    private static SyncPayload buildPayload(AttachmentHolder holder, net.minecraft.class_3222 to) {
        if (holder.attachments == null) {
            return null;
        }
        java.util.List<String> types = new java.util.ArrayList<>();
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        for (java.util.Map.Entry<AttachmentType<?>, Object> entry : holder.attachments.entrySet()) {
            AttachmentType<?> type = entry.getKey();
            if (type.syncHandler != null && type.syncHandler.sendToPlayer(holder, to)) {
                types.add(type.name());
                writeUnchecked(type, buf, entry.getValue());
            }
        }
        if (types.isEmpty()) {
            buf.release();
            return null;
        }
        byte[] data = new byte[buf.readableBytes()];
        buf.readBytes(data);
        buf.release();
        return new SyncPayload(types, data);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void writeUnchecked(AttachmentType<?> type, io.netty.buffer.ByteBuf buf, Object value) {
        AttachmentSyncHandler handler = type.syncHandler;
        handler.write(buf, value, true);
    }
}
