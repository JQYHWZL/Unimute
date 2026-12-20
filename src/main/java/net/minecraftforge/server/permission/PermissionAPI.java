package net.minecraftforge.server.permission;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.class_2960;
import net.minecraft.class_3222;
import net.minecraftforge.server.permission.nodes.PermissionDynamicContext;
import net.minecraftforge.server.permission.nodes.PermissionNode;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionAPI}：权限查询的静态入口。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（模组查权限）；形状按基线 MEMBER 行。
 *
 * <p><b>实现了</b>：{@link #getRegisteredNodes()}（真表：本宿主收集到的那批节点）与
 * {@link #getActivePermissionHandler()}（没有处理器时答 {@code null}——上游同样以 null 表示「没有」）。
 *
 * <p><b>没实现</b>：{@code getPermission}/{@code getOfflinePermission}。上游会把查询交给活动处理器；
 * 本宿主**没有权限处理器**（权限实现属服务端装配，本层没有消费点）。这两条**抛
 * {@link UnsupportedOperationException}**：返回节点的 defaultResolver 结果会被当成「玩家的真实权限」，
 * 而这个答案我们其实没有——**给一个看起来像答案的默认值，比报错危险得多**。
 */
public final class PermissionAPI {

    private static final List<PermissionNode<?>> NODES = new java.util.concurrent.CopyOnWriteArrayList<>();

    private PermissionAPI() {
    }

    public static class_2960 getActivePermissionHandler() {
        return null;
    }

    public static Collection<PermissionNode<?>> getRegisteredNodes() {
        return List.copyOf(NODES);
    }

    /** 供节点登记事件把收集结果交给本表（同一节点重复登记被 `PermissionGatherEvent.Nodes` 挡住）。 */
    public static void registerNode(PermissionNode<?> node) {
        if (node == null) {
            throw new IllegalArgumentException("节点不得为空：空节点会让查询表里多一条无法判定的项");
        }
        if (!NODES.contains(node)) {
            NODES.add(node);
        }
    }

    public static void initializePermissionAPI() {
        // 上游在这里装配活动处理器；本宿主没有权限处理器，所以是空动作而不是「假装装好了」。
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主没有权限处理器（见类注释）
     */
    public static <T> T getPermission(class_3222 player, PermissionNode<T> node,
            PermissionDynamicContext... contexts) {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主没有权限处理器（见类注释）
     */
    public static <T> T getOfflinePermission(UUID player, PermissionNode<T> node,
            PermissionDynamicContext... contexts) {
        throw unsupported();
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "net.minecraftforge.server.permission.PermissionAPI: 本宿主没有权限处理器（权限实现属服务端装配），"
                        + "getPermission/getOfflinePermission 不可用；getRegisteredNodes/getActivePermissionHandler 可用");
    }
}
