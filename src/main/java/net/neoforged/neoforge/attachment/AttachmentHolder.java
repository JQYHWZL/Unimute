package net.neoforged.neoforge.attachment;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.class_2487;

/**
 * NeoForge 1.21.1 的 {@code AttachmentHolder}：附件表的公共实现。
 *
 * <p>已实现（与上游原文一致）：{@code hasAttachments} / {@code hasData} / {@code getData}（缺省值懒建）/
 * {@code getExistingDataOrNull} / {@code setData} / {@code removeData}。
 * 未实现：上游「只许注册过的附件类型」那条 dev 校验（我们没有 NeoForgeRegistries 的附件注册表），
 * 以及「改附件后立刻同步」的触发（等 1.20.1 的同步链路）。
 *
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.attachment.AttachmentHolder（上游原文同逻辑）：getExistingDataOrNull/removeData 在 attachments 为 null（从未设置任何附件）时返回 null；serializeAttachments 无表返回 null、writeType 在无 serializer（不可序列化附件）或 serializer 写出 null 时返回 false 跳过；deserializeAttachments/readType 对 tag 为 null 或 type.serializer 为 null 跳过。这些返回是上游契约而非降级，抛异常会让未使用附件的实体正常路径报错。
 */
public abstract class AttachmentHolder implements IAttachmentHolder {

    public static final String ATTACHMENTS_NBT_KEY = "neoforge:attachments";

    Map<AttachmentType<?>, Object> attachments = null;

    final Map<AttachmentType<?>, Object> getAttachmentMap() {
        if (attachments == null) {
            attachments = new IdentityHashMap<>(4);
        }
        return attachments;
    }

    IAttachmentHolder getExposedHolder() {
        return this;
    }

    @Override
    public final boolean hasAttachments() {
        return attachments != null && !attachments.isEmpty();
    }

    @Override
    public final boolean hasData(AttachmentType<?> type) {
        Objects.requireNonNull(type);
        return attachments != null && attachments.containsKey(type);
    }

    @Override
    @SuppressWarnings("unchecked")
    public final <T> T getData(AttachmentType<T> type) {
        Objects.requireNonNull(type);
        T ret = (T) getAttachmentMap().get(type);
        if (ret == null) {
            ret = type.defaultValueSupplier.apply(getExposedHolder());
            attachments.put(type, ret);
        }
        return ret;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getExistingDataOrNull(AttachmentType<T> type) {
        Objects.requireNonNull(type);
        if (attachments == null) {
            return null;
        }
        return (T) this.attachments.get(type);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T setData(AttachmentType<T> type, T data) {
        Objects.requireNonNull(type);
        Objects.requireNonNull(data);
        return (T) getAttachmentMap().put(type, data);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T removeData(AttachmentType<T> type) {
        Objects.requireNonNull(type);
        if (attachments == null) {
            return null;
        }
        return (T) attachments.remove(type);
    }

    @Override
    public class_2487 serializeAttachments(net.minecraft.class_7225.class_7874 provider) {
        if (attachments == null) {
            return null;
        }
        class_2487 root = new class_2487();
        boolean wrote = false;
        for (Map.Entry<AttachmentType<?>, Object> entry : attachments.entrySet()) {
            wrote |= writeType(root, entry.getKey(), entry.getValue());
        }
        return wrote ? root : null;
    }

    @Override
    public void deserializeAttachments(net.minecraft.class_7225.class_7874 provider, class_2487 tag) {
        if (tag == null) {
            return;
        }
        for (String key : tag.method_10541()) {
            class_2487 value = tag.method_10562(key);
            AttachmentType<?> type = AttachmentType.BY_NAME.get(key);
            if (type != null) {
                readType(value, type);
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean writeType(class_2487 root, AttachmentType<?> type, Object value) {
        if (type.serializer == null) {
            return false;
        }
        IAttachmentSerializer serializer = type.serializer;
        class_2487 tag = serializer.write(value);
        if (tag == null) {
            return false;
        }
        root.method_10566(type.name(), tag);
        return true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void readType(class_2487 tag, AttachmentType<?> type) {
        if (type.serializer == null) {
            return;
        }
        IAttachmentSerializer serializer = type.serializer;
        Object value = serializer.read(getExposedHolder(), tag);
        if (value != null) {
            getAttachmentMap().put(type, value);
        }
    }
}
