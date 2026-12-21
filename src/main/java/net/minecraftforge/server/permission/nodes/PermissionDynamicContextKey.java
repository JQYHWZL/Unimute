package net.minecraftforge.server.permission.nodes;

import java.util.function.Function;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionDynamicContextKey}：权限节点的「动态上下文键」
 * （例如「针对哪个方块/哪个玩家」）。
 *
 * <h2>形状：上游是 record，我们是同组件表</h2>
 *
 * <p>{@code javap -p} 原文：{@code public final class ...PermissionDynamicContextKey<T> extends
 * java.lang.Record}，规范构造器 {@code (Class, String, Function)}，访问器 {@code typeToken()}/{@code name()}/
 * {@code serializer()}，另有 {@code createContext(Object)} 与 {@code equals}/{@code hashCode}/{@code toString}。
 * 成员面对齐的前提下，唯一差的就是 {@code extends java.lang.Record}——模组按 {@code Record} 判型/序列化时落空。
 * 这里改成同组件的 record，成员描述符逐条不变。
 *
 * <p><b>实现了</b>：构造校验、{@link #createContext(Object)}（真按序列化函数产出上下文）。
 * <b>没实现</b>：无（纯数据）。
 */
public record PermissionDynamicContextKey<T>(Class<T> typeToken, String name, Function<T, String> serializer) {

    public PermissionDynamicContextKey {
        if (typeToken == null || name == null || name.isBlank() || serializer == null) {
            throw new IllegalArgumentException("动态上下文键要有类型、名字与序列化函数：缺一件它就无法被索引或序列化");
        }
    }

    /** 上游语义：用这个键把值包成一个上下文（值类型必须与 typeToken 相容）。 */
    public PermissionDynamicContext createContext(T value) {
        if (value != null && !typeToken.isInstance(value)) {
            throw new IllegalArgumentException("值的类型与键声明不符：" + value.getClass().getName()
                    + " 不能作为 " + typeToken.getName() + " 的上下文");
        }
        return new PermissionDynamicContext(this, value, serializer.apply(value));
    }
}
