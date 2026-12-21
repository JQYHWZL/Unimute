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
 * <h2>一个事实，四个入口（口径由一处派生）</h2>
 *
 * <p>「本宿主没有活动权限处理器」是**一个**事实。此前它被两处各判一次：{@code getActivePermissionHandler()}
 * 答 {@code null}，而 {@code getPermission} 带码抛——同一件事两种口径，读代码的人分不清哪个才算数。
 * 现在两者都从 {@link #HAS_ACTIVE_HANDLER} 派生，并且**两种结局各自是上游语义允许的**：
 *
 * <ul>
 *   <li>{@link #getActivePermissionHandler()} 答 {@code null}：上游用 null 表示「没有处理器」，
 *       模组据此走「没有权限系统」分支——这是真话，不是假值；</li>
 *   <li>{@link #getPermission}/{@link #getOfflinePermission} 抛 {@link UnsupportedOperationException}：
 *       查询权限时没有处理器可问，返回节点的 defaultResolver 结果会被当成「玩家的真实权限」——
 *       **给一个看起来像答案的默认值，比报错危险得多**。</li>
 * </ul>
 *
 * <p>两次「没有处理器」都要在缺口表里留一行（{@code SHIM_MEMBER_UNIMPLEMENTED}）：玩家该知道权限这块没做。
 */
public final class PermissionAPI {

    private static final List<PermissionNode<?>> NODES = new java.util.concurrent.CopyOnWriteArrayList<>();

    private PermissionAPI() {
    }

    /**
     * 「本宿主有没有活动权限处理器」。**唯一判据点**：本类所有入口的结局都从它派生，
     * 不许在别处再判一次（同一事实两处判据 = 两处会分叉的口径）。
     */
    private static final boolean HAS_ACTIVE_HANDLER = false;

    /**
     * 上游: 活动处理器的实现 id；没有处理器时答 {@code null}（上游同一表示）。
     *
     * @return 恒为 {@code null}：{@link #HAS_ACTIVE_HANDLER} 是 false
     */
    public static class_2960 getActivePermissionHandler() {
        if (HAS_ACTIVE_HANDLER) {
            throw new IllegalStateException("HAS_ACTIVE_HANDLER 是常量 false：走到这一支说明有人改了那个常量"
                    + "却没有同时给出处理器的实现");
        }
        dev.unimute.host.RegistryBridge.shimCapabilityAbsent("forge",
                "PermissionAPI#getActivePermissionHandler", "服务端权限处理器");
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
        if (HAS_ACTIVE_HANDLER) {
            throw new IllegalStateException("HAS_ACTIVE_HANDLER 是常量 false：这里不该再走「没有处理器」那一条");
        }
        dev.unimute.host.RegistryBridge.shimCapabilityAbsent("forge",
                "PermissionAPI#getPermission", "服务端权限处理器（查询要有处理器可问）");
        return new UnsupportedOperationException(
                "net.minecraftforge.server.permission.PermissionAPI: 本宿主没有权限处理器（权限实现属服务端装配），"
                        + "getPermission/getOfflinePermission 不可用；getRegisteredNodes/getActivePermissionHandler 可用");
    }
}
