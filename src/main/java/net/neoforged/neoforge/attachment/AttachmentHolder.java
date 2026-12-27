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
 * upstream: NeoForge 1.21.1 net.neoforged.neoforge.attachment.AttachmentHolder（官方 1.21.1 分支源码 87-172 行逐行核对）：(1) getExistingDataOrNull 与 removeData 在 attachments 为 null 时上游原样返回 null；(2) serializeAttachments 在上游 attachments == null 时返回 null，且上游对每条附件执行 type.serializer != null 检查、write 结果为 null 跳过，并把单条 serializer.write 包在 try/catch (Exception) 里、失败时 LOGGER.error("Failed to serialize data attachment {}. Skipping.", ...) 后跳过该条继续处理其它附件（上游无附件写出时返回 null，本实现用 wrote 标记等价实现）；(3) 上游 deserializeAttachments 对 type == null || type.serializer == null 记日志跳过，并把单条 serializer.read 包在 try/catch (Exception) 里、失败时 LOGGER.error("Failed to deserialize data attachment {}. Skipping.", ...) 跳过。因此本类 writeType/readType 内的单条 catch 记录日志并返回/跳过是上游容错契约本身，不是吞异常降级。本仓 1.20.1 自研桥接差异（非上游原文，显式声明）：反序列化类型查表走本仓 AttachmentType.BY_NAME；deserializeAttachments 对入参 tag == null 做防御性返回（上游由调用方保证非 null）；上游 write/read 末参 provider 在本仓 IAttachmentSerializer 接口签名中不含；validateAttachmentType dev 校验与 setData/removeData 后的即时 syncData 按类注释声明不在此层触发。
 */
public abstract class AttachmentHolder implements IAttachmentHolder {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger();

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
        try {
            class_2487 tag = serializer.write(value);
            if (tag == null) {
                return false;
            }
            root.method_10566(type.name(), tag);
            return true;
        } catch (Exception failure) {
            // 上游契约：单条附件序列化异常只记 error 跳过该条，不影响同宿主其它附件（见类 javadoc upstream: 凭据）。
            LOGGER.error("Failed to serialize data attachment {}. Skipping.", type.name(), failure);
            return false;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void readType(class_2487 tag, AttachmentType<?> type) {
        if (type.serializer == null) {
            return;
        }
        IAttachmentSerializer serializer = type.serializer;
        try {
            Object value = serializer.read(getExposedHolder(), tag);
            if (value != null) {
                getAttachmentMap().put(type, value);
            }
        } catch (Exception failure) {
            // 上游契约：单条附件反序列化异常只记 error 跳过该条，不使整表反序列化失败（见类 javadoc upstream: 凭据）。
            LOGGER.error("Failed to deserialize data attachment {}. Skipping.", type.name(), failure);
        }
    }
}
