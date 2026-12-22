package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 归因只有一个问题：「崩在谁家里」。
 *
 * <p>上游包名前缀（{@code net.minecraftforge.**}、{@code org.spongepowered.**} …）下是**我们写的兼容垫片**
 * （唯一主导原则：上游 jar 不进运行期）。崩在那里是我们的实现，不是游戏或模组的：垫片自己的
 * {@code SHIM_MEMBER_UNIMPLEMENTED} 一旦被记成 {@code game-main}，报表就把我们的债印到玩家和模组作者头上。
 *
 * <p>零帧同理（规则 3：证据不足归加载器）——读不出帧时不许默认「是游戏的错」。
 * 两条都配了反向用例：真游戏帧与模组帧必须留在 {@code GAME_MAIN}，不然这条判据等于把所有崩溃都认领成我们的。
 */
class FailureDispositionShimFramesTest {

    @Test
    void aShimFrameIsOurOwnFault() {
        assertEquals(
                FailureDisposition.Layer.HOST_LOADER,
                FailureDisposition.layerOfThrown(thrownIn(
                        "net.minecraftforge.common.extensions.IForgeItemStack", "getCraftingRemainingItem")),
                "Forge 垫片里抛的异常是我们的实现，不是游戏的");
        assertEquals(
                FailureDisposition.Layer.HOST_LOADER,
                FailureDisposition.layerOfThrown(thrownIn(
                        "org.spongepowered.asm.mixin.injection.callback.CallbackInfo", "cancel")),
                "Mixin 垫片同样算我们的");
    }

    @Test
    void aRealGameOrModFrameStaysOnTheGameSide() {
        assertEquals(
                FailureDisposition.Layer.GAME_MAIN,
                FailureDisposition.layerOfThrown(thrownIn("net.minecraft.client.Minecraft", "tick")),
                "真游戏帧不许被我方规则收走——反向误判会把游戏/模组的事记成我们的债");
        assertEquals(
                FailureDisposition.Layer.GAME_MAIN,
                FailureDisposition.layerOfThrown(thrownIn("com.example.mymod.MyMod", "onInitialize")),
                "模组自己的帧归游戏侧，与垫片帧必须分得开");
    }

    @Test
    void aCrashWithoutFramesIsOurOwnFault() {
        IllegalStateException noFrames = new IllegalStateException("probe");
        noFrames.setStackTrace(new StackTraceElement[0]);
        assertEquals(
                FailureDisposition.Layer.HOST_LOADER,
                FailureDisposition.layerOfThrown(noFrames),
                "读不出帧是证据不足，按规则 3 归加载器，不许推给游戏");
    }

    @Test
    void theBootPackageKeepsItsOwnLayer() {
        assertEquals(
                FailureDisposition.Layer.BOOT,
                FailureDisposition.layerOfThrown(thrownIn("dev.unimute.boot.BootMain", "run")),
                "引导链仍然单独一档：它与宿主装配的排查入口不同");
    }

    /** 造一个只有指定首帧的异常：栈是数据，不需要真的抛。 */
    private static Throwable thrownIn(String className, String methodName) {
        IllegalStateException thrown = new IllegalStateException("probe");
        thrown.setStackTrace(new StackTraceElement[] {
                new StackTraceElement(className, methodName, "Probe.java", 7),
                new StackTraceElement("java.lang.Thread", "run", "Thread.java", 1)});
        return thrown;
    }
}
