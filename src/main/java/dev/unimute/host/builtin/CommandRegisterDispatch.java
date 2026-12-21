package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

import dev.unimute.host.EventDispatch;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * 命令注册的派发点：{@link CommandRegisterHook} 在 {@code Commands#<init>} 的 RETURN 调这里一次。
 *
 * <p><b>为什么必须有一条真调用</b>：{@code ForgeEventFactory#onCommandRegister} 此前**只有定义、零调用**
 * （{@code git grep -n "onCommandRegister" -- src} 只命中定义那一行），于是 {@code RegisterCommandsEvent}
 * 永远不派发——模组在 {@code RegisterCommandsEvent} 里注册的 {@code /} 命令在这个游戏里一条都进不了
 * 分发器，而日志里没有任何一行说明。这正是「注册成功了、永远不会被调用」那一类静默。
 *
 * <p><b>为什么挂在 {@code Commands#<init>} 的 RETURN</b>：上游 Forge 也是在这个构造器的末尾把
 * {@code dispatcher} / {@code environment} / {@code context} 交给事件（三样都是构造完成之后才就绪的成员）。
 * 构造器里 HEAD 在 {@code super()} 之前，{@code this} 还没初始化，取不到这三样——引擎对此有专门
 * 的拒码（{@code INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED}），所以这里只能用 RETURN。
 *
 * <p><b>自证行</b>：每次真的派发都打一行 {@code command-register …}，把「分发器是哪个类、环境是什么、
 * 这一发投出去几条」写在同一行。一次服务端启动（以及每次 {@code /reload} 重建 {@code Commands}）都会经过这里，
 * 条数不多，不需要节流；0 条也是结论（说明没有模组订阅这个事件），不许静默。
 */
public final class CommandRegisterDispatch {

    /** 派发次数：自证行上的 {@code n=}，让「派了几次」与「有没有派」分得开。 */
    private static final AtomicLong FIRED = new AtomicLong();

    /**
     * 已经接过事件的<b>分发器实例</b>（身份判等、弱引用，随分发器一起回收）。
     *
     * <p>为什么需要它：{@code Commands#<init>} 在集成服务器与客户端共用的路径上会被调用两次，
     * 而 {@code /forge} 的安装方对我们重复投同一个事件是**有意**响亮的（它会抛
     * {@code FORGE_COMMAND_ALREADY_REGISTERED}，那是 195 的设计，不是缺陷）。所以「同一件事只做一次」
     * 必须由我们这一侧保证——按分发器实例去重，而不是把安装方那个守卫改软。守卫改软等于回到「先到者胜」。
     */
    private static final java.util.Set<Object> ALREADY_DISPATCHED =
            java.util.Collections.synchronizedSet(
                    java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    private CommandRegisterDispatch() {}

    /**
     * 把一次命令注册交给 Forge 总线；<b>同一个分发器实例只交一次</b>。
     *
     * <p>参数收 {@code Object}：形参类型由 {@link CommandRegisterHook} 那一侧按宿主名声明，
     * 这里只做转发，不需要也不应该再引入一份类型约束。
     *
     * <p>重复投递时不抛、也不改安装方的守卫，只印一行 {@code forge-command already-installed dispatcher=<id>}：
     * 「同一件事只做一次」这件事本身要可追溯，否则第二次被跳过在日志里看不出来。
     *
     * @param dispatcher  即将被填充的命令分发器（{@code Commands#field_9832}）
     * @param environment 命令环境（{@code CommandSelection}：单人 / 专用服务器 / 集成服务器）
     * @param context     命令构建上下文（{@code CommandBuildContext}）
     */
    @SuppressWarnings("unchecked")
    public static void fire(Object dispatcher, Object environment, Object context) {
        if (!ALREADY_DISPATCHED.add(dispatcher)) {
            HostJournal.out().println("forge-command already-installed dispatcher="
                    + Integer.toHexString(System.identityHashCode(dispatcher)));
            return;
        }
        int before = EventDispatch.deliveredCount();
        ForgeEventFactory.onCommandRegister(
                (com.mojang.brigadier.CommandDispatcher<net.minecraft.class_2168>) dispatcher,
                (net.minecraft.class_2170.class_5364) environment,
                (net.minecraft.class_7157) context);
        HostJournal.out().println("command-register point=net.minecraft.class_2170#<init>"
                + " dispatcher=" + dispatcher.getClass().getName()
                + " environment=" + environment
                + " dispatched=" + (EventDispatch.deliveredCount() - before)
                + " n=" + FIRED.incrementAndGet());
    }
}
