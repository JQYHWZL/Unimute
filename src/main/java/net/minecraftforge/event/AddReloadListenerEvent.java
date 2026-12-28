package net.minecraftforge.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.class_3302;
import net.minecraft.class_5350;
import net.minecraft.class_5455;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.eventbus.api.Event;

/**
 * 每次资源重载时派发的事件（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.event.AddReloadListenerEvent}，上游源码
 * {@code MCForge-1.20.1/src/main/java/net/minecraftforge/event/AddReloadListenerEvent.java}）。
 *
 * <p><b>为什么由我们提供</b>：真实制品里有 8 个类注册这个事件的监听器（数据包/配方/语言文件的自定义重载器），
 * 类型不在，它们连链接都过不去。上游 FML/Forge 的 jar 不进运行期（唯一主导原则）。
 *
 * <p><b>与上游的两处差异，都不藏</b>：
 * <ol>
 *   <li>{@code addListener} 上游会把监听器包一层「加载状态无效就跳过」的壳。我们不包：
 *       那层壳的判据是 {@code ModLoader.isLoadingStateValid()}，而我们的答案恒为真（见该类说明），
 *       包一层等价于不包。等加载阶段机接上之后这里要恢复包装。</li>
 *   <li>{@link #getConditionContext()}：上游转发给 {@code ReloadableServerResources#getConditionContext()}
 *       ——那是 Forge 打进原版类的方法，我们改不了原版字节码。所以上下文由**派发方**在构造时给；
 *       没给的时候查标签会**抛**（写明这是我们的能力缺口），而不是给空表：
 *       空表会让标签条件全部判假、配方凭空消失，日志里什么都没有。</li>
 * </ol>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class AddReloadListenerEvent extends Event {

    /** 构造时没给上下文时用的那一个：查标签直接抛，说明缺口在哪儿。 */
    private static final ICondition.IContext CONTEXT_UNWIRED = new ICondition.IContext() {
        @Override
        public <T> java.util.Map<net.minecraft.class_2960, Collection<net.minecraft.class_6880<T>>> getAllTags(
                net.minecraft.class_5321<? extends net.minecraft.class_2378<T>> registry) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                    "AddReloadListenerEvent 的标签上下文还没接（本宿主的能力缺口）："
                            + "上游把它挂在 ReloadableServerResources#getConditionContext() 上，"
                            + "那是 Forge 打进原版类的方法，我们改不了；派发方需要显式传入 ICondition.IContext。"
                            + "这里不返回空表——空表会让所有标签条件判假、配方静默消失。");
        }
    };

    private final List<class_3302> listeners = new ArrayList<>();
    private final class_5350 serverResources;
    private final class_5455 registryAccess;
    private final ICondition.IContext conditionContext;

    /** 上游签名：{@code (ReloadableServerResources, RegistryAccess)}。 */
    public AddReloadListenerEvent(class_5350 serverResources, class_5455 registryAccess) {
        this(serverResources, registryAccess, CONTEXT_UNWIRED);
    }

    /** 我们的派发方用这个：把这一轮重载真实的标签上下文一起传进来。 */
    public AddReloadListenerEvent(class_5350 serverResources, class_5455 registryAccess, ICondition.IContext conditionContext) {
        this.serverResources = serverResources;
        this.registryAccess = registryAccess;
        this.conditionContext = conditionContext == null ? CONTEXT_UNWIRED : conditionContext;
    }

    /** 加一个重载监听器（上游:47）。 */
    public void addListener(class_3302 listener) {
        listeners.add(listener);
    }

    /** 已登记的全部监听器（不可变副本：模组遍历时再登记不会抛并发修改）。 */
    public List<class_3302> getListeners() {
        return List.copyOf(listeners);
    }

    /** 正在重载的那份服务端资源。 */
    public class_5350 getServerResources() {
        return serverResources;
    }

    /** 这一轮重载的条件上下文（见类说明第 2 条差异）。 */
    public ICondition.IContext getConditionContext() {
        return conditionContext;
    }

    /** 已加载并冻结的注册表视图。 */
    public class_5455 getRegistryAccess() {
        return registryAccess;
    }

    /**
     * 上游包内包装：{@code ModLoader.isLoadingStateValid()} 为假时跳过被包的重载器，直接完成。
     */
    private static class WrappedStateAwareListener implements class_3302 {
        private final class_3302 wrapped;

        private WrappedStateAwareListener(class_3302 wrapped) {
            this.wrapped = wrapped;
        }

        public java.util.concurrent.CompletableFuture<Void> method_25931(class_3302.class_4045 stage,
                net.minecraft.class_3300 resourceManager, net.minecraft.class_3695 preparationsProfiler,
                net.minecraft.class_3695 reloadProfiler, java.util.concurrent.Executor backgroundExecutor,
                java.util.concurrent.Executor gameExecutor) {
            if (net.minecraftforge.fml.ModLoader.isLoadingStateValid()) {
                return this.wrapped.method_25931(stage, resourceManager, preparationsProfiler, reloadProfiler,
                        backgroundExecutor, gameExecutor);
            }
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
            // region forge1211gen2 net/minecraftforge/event/AddReloadListenerEvent$WrappedStateAwareListener
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#equals(Ljava/lang/Object;)Z");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#getName()Ljava/lang/String;");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#hashCode()I");
        }
        public java.util.concurrent.CompletableFuture reload(net.minecraft.class_3302.class_4045 a0, net.minecraft.class_3300 a1, net.minecraft.class_3695 a2, net.minecraft.class_3695 a3, java.util.concurrent.Executor a4, java.util.concurrent.Executor a5) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#reload(Lnet/minecraft/class_3302$class_4045;Lnet/minecraft/class_3300;Lnet/minecraft/class_3695;Lnet/minecraft/class_3695;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#toString()Ljava/lang/String;");
        }
        private net.minecraft.class_3302 wrapped() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent.WrappedStateAwareListener#wrapped()Lnet/minecraft/class_3302;");
        }
        // endregion forge1211gen2
    }
    // region forge1211gen2 net/minecraftforge/event/AddReloadListenerEvent
    public AddReloadListenerEvent(net.minecraft.class_5350 a0, net.minecraft.class_7225.class_7874 a1, net.minecraft.class_5455 a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent#<init>(Lnet/minecraft/class_5350;Lnet/minecraft/class_7225$class_7874;Lnet/minecraft/class_5455;)V");
    }
    public net.minecraft.class_7225.class_7874 getRegistries() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.event.AddReloadListenerEvent#getRegistries()Lnet/minecraft/class_7225$class_7874;");
    }
    // endregion forge1211gen2
}
