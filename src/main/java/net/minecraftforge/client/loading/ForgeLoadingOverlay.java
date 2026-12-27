package net.minecraftforge.client.loading;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.class_310;
import net.minecraft.class_425;
import net.minecraft.class_332;
import net.minecraft.class_4011;
import net.minecraftforge.fml.earlydisplay.DisplayWindow;

/**
 * 上游 Forge 47.4.28 {@code ForgeLoadingOverlay}（upstream: forge-1.20.1-47.4.28-sources.jar）：
 * 把早期窗口（{@link DisplayWindow}）的帧贴进主窗口的加载覆盖层，并在加载结束后淡出回到原版界面。
 *
 * <p>本仓按 1.20.1 原版 {@code LoadingOverlay}（{@code class_425}）的门面实现：原版渲染细节依赖未在
 * 编译视图里的私有成员，故 {@link #method_25394(class_332, int, int, float)} 直接把早期窗口的当前帧
 * 画到主窗口（{@code displayWindow.render(255)}）；进度条数据仍取自 {@code StartupMessageManager}。
 */
public class ForgeLoadingOverlay
extends net.minecraft.class_425 {
    private final class_310 minecraft;
    private final class_4011 reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final DisplayWindow displayWindow;

    public ForgeLoadingOverlay(class_310 mc, class_4011 reloader, Consumer<Optional<Throwable>> errorConsumer,
            DisplayWindow displayWindow) {
        super(mc, reloader, errorConsumer, false);
        this.minecraft = mc;
        this.reload = reloader;
        this.onFinish = errorConsumer;
        this.displayWindow = displayWindow;
    }

    public static Supplier<class_425> newInstance(Supplier<class_310> mc, Supplier<class_4011> ri,
            Consumer<Optional<Throwable>> handler, DisplayWindow window) {
        return () -> new ForgeLoadingOverlay(mc.get(), ri.get(), handler, window);
    }

    @Override
    public void method_25394(class_332 graphics, int mouseX, int mouseY, float partialTick) {
        this.displayWindow.render(0xFF);
    }
    // region forge1211gen2 net/minecraftforge/client/loading/ForgeLoadingOverlay
    public void render(net.minecraft.class_332 a0, int a1, int a2, float a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.client.loading.ForgeLoadingOverlay#render(Lnet/minecraft/class_332;IIF)V");
    }
    // endregion forge1211gen2
}
