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
 * 这里只做一件事：重载开始时报一次。站点解析不到时引擎按缺席记账（`builtin-site … state=absent`），
 * 日志里不会有「看起来派发了」的假象。
 *
 * <p><b>只说做了的事</b>：这一处调用是「重载开始时把登记的重载器调了一遍」，**不是**「模组的资源被并进了
 * 重载结果」。后者要等垫片把监听器接进 reload 列表；在接上之前，玩家的资源包列表里看不到模组加的东西，
 * 这一点由 {@code ResourceManagerHelperImpl#registerReloadListener} 那枚缺口码负责说明，不靠这一行冒充。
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
        ResourceReloadDispatch.begin(this);
    }
}
