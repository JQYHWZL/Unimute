package net.minecraftforge.server.permission.nodes;

import java.util.Objects;
import java.util.function.Function;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionDynamicContextKey}：权限节点的「动态上下文键」
 * （例如「针对哪个方块/哪个玩家」）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**；形状按基线 MEMBER 行。
 *
 * <p><b>实现了</b>：上表全部——构造器校验、{@code name()}/{@code typeToken()}/{@code serializer()}、
 * {@link #createContext(Object)}（真按序列化函数产出上下文）、按 (name, type) 的 equals/hashCode。
 *
 * <p><b>没实现</b>：无（纯数据）。
 */
public final class PermissionDynamicContextKey<T> {

    private final Class<T> typeToken;

    private final String name;

    private final Function<T, String> serializer;

    public PermissionDynamicContextKey(Class<T> typeToken, String name, Function<T, String> serializer) {
        if (typeToken == null || name == null || name.isBlank() || serializer == null) {
            throw new IllegalArgumentException("动态上下文键要有类型、名字与序列化函数：缺一件它就无法被索引或序列化");
        }
        this.typeToken = typeToken;
        this.name = name;
        this.serializer = serializer;
    }

    public String name() {
        return name;
    }

    public Class<T> typeToken() {
        return typeToken;
    }

    public Function<T, String> serializer() {
        return serializer;
    }

    /** 上游语义：用这个键把值包成一个上下文（值类型必须与 typeToken 相容）。 */
    public PermissionDynamicContext createContext(T value) {
        if (value != null && !typeToken.isInstance(value)) {
            throw new IllegalArgumentException("值的类型与键声明不符：" + value.getClass().getName()
                    + " 不能作为 " + typeToken.getName() + " 的上下文");
        }
        return new PermissionDynamicContext(this, value, serializer.apply(value));
    }

    @Override
    public final boolean equals(Object other) {
        return other instanceof PermissionDynamicContextKey<?> that
                && that.name.equals(name) && that.typeToken == typeToken;
    }

    @Override
    public final int hashCode() {
        return name.hashCode() * 31 + typeToken.hashCode();
    }

    @Override
    public final String toString() {
        return name + ":" + typeToken.getSimpleName();
    }
}
