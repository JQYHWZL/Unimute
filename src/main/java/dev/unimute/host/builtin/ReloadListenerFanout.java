package dev.unimute.host.builtin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.class_3300;
import net.minecraft.class_3302;
import net.minecraft.class_3695;

/**
 * 模组登记的重载监听器在原版重载管线里的<b>唯一落点</b>：
 * 重载开始时把它并进 {@code createReload} 的监听器列表，原版逐个准备时调到这里，这里再按上游签名转给每条监听器。
 *
 * <h2>为什么是「一个 fanout」而不是把每个监听器直接塞进列表</h2>
 *
 * <ul>
 *   <li>参数一模一样地转发：barrier、资源管理器、两个 {@code ProfilerFiller}、两个执行器，都是原版交给我们的那一份，
 *       不新建、不替换——模组的重载器看到的上下文与上游 fabric-resource-loader 下完全相同；</li>
 *   <li>失败归属要能写清是哪一条模组的监听器：直接塞进去的话，原版只知道「某个监听器炸了」；</li>
 *   <li>登记表本身不引用客户端类型（见 {@link ReloadListeners}），这条判据才能在没有客户端 jar 的测试里跑。</li>
 * </ul>
 *
 * <p>返回的是所有监听器将来的汇总：原版等它，等价于上游「把每条监听器各自塞进列表」之后等所有将来。
 */
public final class ReloadListenerFanout implements class_3302 {

    /** 每次重载都往这张列表里放同一个实例：{@link ReloadListeners#addTo} 按同一性判断「已经并过」。 */
    public static final ReloadListenerFanout INSTANCE = new ReloadListenerFanout();

    /** 列表与日志里认得出的名字（默认实现只有类名，原版日志里会显示成 {@code ReloadListenerFanout}）。 */
    private static final String NAME = "unimute:mod-reload-listeners";

    private ReloadListenerFanout() {
    }

    /**
     * 上游 {@code PreparableReloadListener#reload}（intermediary {@code class_3302#method_25931}）。
     *
     * <p>不取消、不改参数、不吞异常：某一条监听器抛出时由 {@link ReloadListeners} 记码，并让这次重载异常结束。
     */
    @Override
    public CompletableFuture<Void> method_25931(
            class_3302.class_4045 barrier,
            class_3300 resourceManager,
            class_3695 preparationProfiler,
            class_3695 reloadProfiler,
            Executor backgroundExecutor,
            Executor gameExecutor) {
        return ReloadListeners.fire(new ReloadListeners.Call(
                        barrier, resourceManager, preparationProfiler, reloadProfiler, backgroundExecutor, gameExecutor))
                .completed();
    }

    /** 上游 {@code getName}：固定名字，读日志的人一眼看出这一条是加载器替模组并进去的。 */
    @Override
    public String method_22322() {
        return NAME;
    }
}
