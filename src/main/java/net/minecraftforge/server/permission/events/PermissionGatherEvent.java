package net.minecraftforge.server.permission.events;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.server.permission.nodes.PermissionNode;

/**
 * 上游 Forge 47.4.28 的 {@code PermissionGatherEvent}：权限节点登记事件（模组在这里把自己的节点交上来）。
 *
 * <h2>实现了什么</h2>
 *
 * <p>{@link Nodes} 的构造器、{@code addNodes(Iterable)}/{@code addNodes(PermissionNode[])} 与
 * {@code getNodes()}——**真的**收集，重复登记同一节点立刻拒绝（后到者覆盖会让先登记的节点静默消失，
 * 而玩家看到的只是「这个权限不生效」）。<b>没实现</b>：无。
 */
public class PermissionGatherEvent extends Event {

    /** 节点登记档：模组把自己的一批节点交给本宿主。 */
    public static class Nodes extends PermissionGatherEvent {

        private final List<PermissionNode<?>> nodes = new ArrayList<>();

        public Nodes() {
        }

        public void addNodes(Iterable<PermissionNode<?>> toAdd) {
            if (toAdd == null) {
                throw new IllegalArgumentException("节点集合不得为空：空的 Iterable 与「没登记」在网络与配置里长得一样");
            }
            for (PermissionNode<?> node : toAdd) {
                add(node);
            }
        }

        public void addNodes(PermissionNode<?>... toAdd) {
            if (toAdd == null) {
                throw new IllegalArgumentException("节点数组不得为空：调用方要登记就得给出节点");
            }
            for (PermissionNode<?> node : toAdd) {
                add(node);
            }
        }

        public Collection<PermissionNode<?>> getNodes() {
            return List.copyOf(nodes);
        }

        private void add(PermissionNode<?> node) {
            if (node == null) {
                throw new IllegalArgumentException("节点不得为空：空节点会让收集表里多一条无法判定的项");
            }
            if (nodes.contains(node)) {
                throw new IllegalStateException("权限节点重复登记：" + node.getNodeName()
                        + "（后到者覆盖会让先登记的节点静默消失）");
            }
            nodes.add(node);
        }
    }
// ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游构造器 {@code <init>()V}；未实现，调用即抛。 */
    public PermissionGatherEvent() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.permission.events.PermissionGatherEvent member=<init>()V capability=stub");
    }
    public static class Handler extends net.minecraftforge.server.permission.events.PermissionGatherEvent {

        public Handler() {
            throw new UnsupportedOperationException(
                    "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.permission.events.PermissionGatherEvent$Handler member=<init>()V capability=stub");
        }

        /** 上游成员 {@code getAvailablePermissionHandlerFactories()Ljava/util/Map;}；未实现，调用即抛。 */
        public java.util.Map getAvailablePermissionHandlerFactories() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.permission.events.PermissionGatherEvent$Handler member=getAvailablePermissionHandlerFactories capability=stub");
        }

        /** 上游成员 {@code addPermissionHandler(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraftforge/server/permission/handler/IPermissionHandlerFactory;)V}；未实现，调用即抛。 */
        public void addPermissionHandler(net.minecraft.class_2960 a0, net.minecraftforge.server.permission.handler.IPermissionHandlerFactory a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.permission.events.PermissionGatherEvent$Handler member=addPermissionHandler capability=stub");
        }
    }
}
