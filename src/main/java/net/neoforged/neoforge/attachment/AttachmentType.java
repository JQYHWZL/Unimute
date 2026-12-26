package net.neoforged.neoforge.attachment;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * NeoForge 1.21.1 的 {@code AttachmentType}：一种附件的类型声明（缺省值工厂 + 可选序列化器 + 可选同步处理器）。
 *
 * <p>与上游同形：{@link Builder#serializable}、{@link Builder#sync}、{@link #builder}。
 * 1.21 的 {@code StreamCodec}/{@code RegistryFriendlyByteBuf} 换成 netty {@code ByteBuf}（见
 * {@link AttachmentSyncHandler}）。附件类型按 {@link #name()} 进 {@link #BY_NAME}，供反序列化查表。
 */
public final class AttachmentType<T> {

    static final Map<String, AttachmentType<?>> BY_NAME = new HashMap<>();

    final Function<IAttachmentHolder, T> defaultValueSupplier;
    IAttachmentSerializer<T> serializer;
    AttachmentSyncHandler<T> syncHandler;
    private String name;

    private AttachmentType(Function<IAttachmentHolder, T> defaultValueSupplier) {
        this.defaultValueSupplier = defaultValueSupplier;
    }

    public String name() {
        return name;
    }

    public static <T> Builder<T> builder(Supplier<T> defaultValueSupplier) {
        return new Builder<>(holder -> defaultValueSupplier.get());
    }

    public static <T> Builder<T> builder(Function<IAttachmentHolder, T> defaultValueConstructor) {
        return new Builder<>(defaultValueConstructor);
    }

    public static final class Builder<T> {
        private final Function<IAttachmentHolder, T> defaultValueSupplier;
        private IAttachmentSerializer<T> serializer;
        private AttachmentSyncHandler<T> syncHandler;

        private Builder(Function<IAttachmentHolder, T> defaultValueSupplier) {
            this.defaultValueSupplier = defaultValueSupplier;
        }

        public Builder<T> serializable(IAttachmentSerializer<T> serializer) {
            this.serializer = serializer;
            return this;
        }

        public Builder<T> sync(AttachmentSyncHandler<T> syncHandler) {
            this.syncHandler = syncHandler;
            return this;
        }

        public AttachmentType<T> build(String name) {
            AttachmentType<T> type = new AttachmentType<>(defaultValueSupplier);
            type.serializer = serializer;
            type.syncHandler = syncHandler;
            type.name = name;
            BY_NAME.put(name, type);
            return type;
        }
    }
}
