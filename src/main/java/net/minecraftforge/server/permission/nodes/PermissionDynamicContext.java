package net.minecraftforge.server.permission.nodes;

import java.util.Objects;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionDynamicContext}：一个「键 + 值 + 序列化后的值」的三元组。
 *
 * <h2>实现了什么</h2>
 *
 * <p>三个访问器与按内容 equals/hashCode——纯数据。<b>没实现</b>：无。
 */
public final class PermissionDynamicContext {

    private final PermissionDynamicContextKey<?> key;

    private final Object value;

    private final String serializedValue;

    PermissionDynamicContext(PermissionDynamicContextKey<?> key, Object value, String serializedValue) {
        this.key = key;
        this.value = value;
        this.serializedValue = serializedValue;
    }

    public PermissionDynamicContextKey<?> getDynamic() {
        return key;
    }

    public Object getValue() {
        return value;
    }

    public String getSerializedValue() {
        return serializedValue;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PermissionDynamicContext that
                && that.key.equals(key) && Objects.equals(that.serializedValue, serializedValue);
    }

    @Override
    public int hashCode() {
        return key.hashCode() * 31 + Objects.hashCode(serializedValue);
    }

    @Override
    public String toString() {
        return key.name() + "=" + serializedValue;
    }
}
