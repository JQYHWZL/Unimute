package net.minecraftforge.client.event;

import java.util.Objects;
import net.minecraft.class_3300;
import net.minecraft.class_3302;
import net.minecraft.class_3304;
import net.minecraft.class_3695;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

/**
 * 注册客户端资源重载监听器（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.event.RegisterClientReloadListenersEvent}）。
 *
 * <p>上游形状：构造器 {@code (ReloadableResourceManager)} 与
 * {@code registerReloadListener(PreparableReloadListener)}。模组在客户端 setup 里把纹理图集、语言表一类的
 * 重载器交进来。类型用 intermediary 名（{@code class_3304} / {@code class_3302}）——模组字节码描述符里就是它们。
 *
 * <p><b>监听器交到哪去</b>：{@code dev.unimute.host.builtin.ReloadListeners}。那本登记表由
 * {@code ResourceReloadHook} 在每次重载开始时并进原版 {@code createReload} 的监听器列表，
 * 原版管线随后按上游签名调用每一条。此前这里收进事件自己的字段再没人读，
 * 等于「注册返回成功、运行期永不调用」——那一版已经删掉，登记表是唯一落点（不另写一份）。
 *
 * <p><b>事件本身还没进启动链</b>：我们在客户端 setup 阶段没有一条模组总线的派发路径
 * （{@code IModBusEvent} 的投递器还没接），所以今天没有生产者会 new 出这个事件来。
 * 这枚缺口不藏在这个类里：它由 {@code docs/known-gaps.md} 的 G-37 记着，
 * 接上投递器之后这里一行都不用改——登记表与并入点都已经在重载路径上。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RegisterClientReloadListenersEvent extends Event implements IModBusEvent {

    public RegisterClientReloadListenersEvent(class_3304 resourceManager) {
        // 上游要求构造时就有资源管理器；我们不在事件里留它（没有上游读它的公开面），
        // 监听器拿到的那一份由重载管线在调用时交下来——比一个构造时快照更准。
        Objects.requireNonNull(resourceManager, "resourceManager");
    }

    /**
     * 登记一条重载监听器（上游 {@code registerReloadListener}）。
     *
     * <p>交进来的对象原样进登记表，按上游签名（barrier / 资源管理器 / 两个 profiler / 两个执行器）挂上调用形状；
     * 同一个对象重复登记只算一条（见 {@code ReloadListeners#register}）。
     */
    public void registerReloadListener(class_3302 listener) {
        Objects.requireNonNull(listener, "listener");
        String modId = dev.unimute.host.HostBridge.currentMod();
        dev.unimute.host.builtin.ReloadListeners.register(
                modId == null ? "未归因" : modId,
                listener.getClass().getName(),
                listener,
                call -> listener.method_25931(
                        (class_3302.class_4045) call.barrier(),
                        (class_3300) call.resourceManager(),
                        (class_3695) call.preparationProfiler(),
                        (class_3695) call.reloadProfiler(),
                        call.backgroundExecutor(),
                        call.gameExecutor()));
    }
}
