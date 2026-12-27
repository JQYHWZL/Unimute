package net.minecraftforge.server.permission.nodes;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_3222;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionNode}：一个权限节点（名字 + 类型 + 缺省解析器 + 动态上下文键）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（模组在 {@code PermissionGatherEvent} 里登记节点）；形状按基线 MEMBER 行。
 *
 * <p><b>实现了</b>：两个构造器、{@code getNodeName}/{@code getType}/{@code getDynamics}/
 * {@code getDefaultResolver}/{@code setInformation}/{@code getDescription}/{@code getReadableName}、
 * 按 (name, type, dynamics) 的 equals/hashCode。{@code getDescription}/{@code getReadableName} 在
 * 没有设置时返回 {@code null}（上游同样以 null 表示「没有可读名/描述」，不编一个空组件）。
 *
 * <p><b>没实现</b>：无（本类是纯数据；真正的权限判定在处理器那一层）。
 */
public final class PermissionNode<T> {

    private final String nodeName;

    private final PermissionType<T> type;

    private final PermissionResolver<T> defaultResolver;

    private final PermissionDynamicContextKey<?>[] dynamics;

    private class_2561 readableName;

    private class_2561 description;

    public PermissionNode(String nodeName, String modId, PermissionType<T> type, PermissionResolver<T> defaultResolver,
            PermissionDynamicContextKey<?>... dynamics) {
        this(class_2960.method_60655(modId, nodeName), type, defaultResolver, dynamics);
    }

    public PermissionNode(class_2960 nodeName, PermissionType<T> type, PermissionResolver<T> defaultResolver,
            PermissionDynamicContextKey<?>... dynamics) {
        if (nodeName == null || type == null || defaultResolver == null) {
            throw new IllegalArgumentException("权限节点要有名字、类型与缺省解析器：缺一件它就无法被判定");
        }
        this.nodeName = nodeName.toString();
        this.type = type;
        this.defaultResolver = defaultResolver;
        this.dynamics = dynamics == null ? new PermissionDynamicContextKey<?>[0] : dynamics.clone();
    }

    public String getNodeName() {
        return nodeName;
    }

    public PermissionType<T> getType() {
        return type;
    }

    public PermissionDynamicContextKey<?>[] getDynamics() {
        return dynamics.clone();
    }

    public PermissionResolver<T> getDefaultResolver() {
        return defaultResolver;
    }

    /** 上游语义：把可读名与描述挂上去（可读名缺省就是节点名本身）。 */
    public PermissionNode<T> setInformation(class_2561 description, class_2561 readableName) {
        this.description = description;
        this.readableName = readableName;
        return this;
    }

    public class_2561 getDescription() {
        return description;
    }

    public class_2561 getReadableName() {
        return readableName;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PermissionNode<?> that
                && that.nodeName.equals(nodeName)
                && that.type.equals(type)
                && Arrays.equals(that.dynamics, dynamics);
    }

    @Override
    public int hashCode() {
        int hash = nodeName.hashCode() * 31 + type.hashCode();
        return hash * 31 + Arrays.hashCode(dynamics);
    }

    @Override
    public String toString() {
        return nodeName;
    }

    /** 上游的缺省解析器：没有处理器时按它给出答案。 */
    @FunctionalInterface
    public interface PermissionResolver<T> {

        T resolve(class_3222 player, UUID playerUUID, PermissionDynamicContext[] contexts);
    }
}
