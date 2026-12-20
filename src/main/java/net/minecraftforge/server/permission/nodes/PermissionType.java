package net.minecraftforge.server.permission.nodes;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionType}：权限节点的值类型（布尔/字符串/整数/文本组件）。
 *
 * <h2>实现了什么</h2>
 *
 * <p>类型名、类型令牌与按 (typeName, typeToken) 的 equals/hashCode——纯数据。<b>没实现</b>：无。
 */
public final class PermissionType<T> {

    private final String typeName;

    private final Class<T> typeToken;

    PermissionType(String typeName, Class<T> typeToken) {
        this.typeName = typeName;
        this.typeToken = typeToken;
    }

    public String typeName() {
        return typeName;
    }

    public Class<T> typeToken() {
        return typeToken;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PermissionType<?> that
                && that.typeName.equals(typeName) && that.typeToken == typeToken;
    }

    @Override
    public int hashCode() {
        return typeName.hashCode() * 31 + typeToken.hashCode();
    }

    @Override
    public String toString() {
        return typeName;
    }
}
