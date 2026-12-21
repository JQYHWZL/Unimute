package dev.unimute.host.builtin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端资源重载的派发点：原版重载管线入口 `ReloadableResourceManager#createReload`（`class_3304#method_18232`）的头。
 *
 * <p><b>为什么是这个方法</b>：{@code fabric-resource-loader} 的
 * {@code ResourceManagerHelper.get(<type>).registerReloadListener(...)} 在 Fabric 侧就是「每次重载时被调用」，
 * 而重载的唯一入口是这个方法——初次装载与 F3+T 都走它，`Minecraft#reloadResourcePacks` 只是其中一条调用者。
 * 名字取自官方映射：`c aku net/minecraft/server/packs/resources/ReloadableResourceManager net/minecraft/class_3304`
 * 下的 `m (Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;Ljava/util/concurrent/CompletableFuture;Ljava/util/List;)Lakt; a createReload method_18232`。
 *
 * <p><b>为什么必须有一条真注入</b>：这条注册点此前只有登记、没有派发出口——模组的重载器在真游戏里
 * 永远不会被调用，日志里连缺口都不产生（G-31）。派发逻辑全在 {@link ResourceReloadDispatch}，
 * 这里只做一件事：重载开始时报一次。站点解析不到时引擎按缺席记录（`builtin-site … state=absent`），
 * 日志里不会有「看起来派发了」的假象。
 *
 * <p><b>这一处做两件事，第二件才是「并入」</b>：
 *
 * <ol>
 *   <li>把模组登记的重载器调一遍（{@code RESOURCE_RELOAD} 钩子）——那是扫描出来的注册点，不是监听器对象本身；</li>
 *   <li>把 {@link ReloadListeners} 里登记的重载监听器并进<b>本次重载会被原版逐个调用的那张列表</b>
 *       （{@code reloadListeners}，即 {@code createReload} 的第四个参数）。这一件才是「模组加的资源真的被加载」：
 *       原版管线随后会把它们准备/落地，与上游 fabric-resource-loader 在同一个位置追加监听器的手法一致。</li>
 * </ol>
 *
 * <p>并进去之后我们**不再自己调一遍**，否则同一次重载里模组的重载器会跑两次。并了几条写在自证行的
 * {@code listeners=}/{@code merged=} 两栏里；列表不可写时带码记缺口，不静默。
 *
 * <p>体型与 {@link ClientTickHook} 一致：不取消任何东西（取消重载等于让资源停在半路），
 * 所以这里不声明 {@code cancellable}。
 */
@Mixin(targets = "net.minecraft.class_3304")
public final class ResourceReloadHook {

    /** 注入处理器由引擎实例化，因此必须是公开无参构造。 */
    public ResourceReloadHook() {}

    @Inject(
            method = "method_18232(Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;"
                    + "Ljava/util/concurrent/CompletableFuture;Ljava/util/List;)Lnet/minecraft/class_4011;",
            at = @At("HEAD"))
    public void unimuteResourceReload(Executor prepareExecutor, Executor applyExecutor,
            CompletableFuture<?> initialStage, List<?> reloadListeners, CallbackInfo ci) {
        // 先投一次登记事件（只投一次）：模组在这里把监听器交进来，随后同一行把它们并进本次重载的列表。
        ClientReloadListenersEvent.fireOnce(this);
        // fanout 是运行期按名字解析出来的代理（本文件与它都不引用客户端类型：atgen 视图没有客户端 jar）。
        ResourceReloadDispatch.begin(this, reloadListeners, ReloadListenerFanout.forManager(this));
    }
}
