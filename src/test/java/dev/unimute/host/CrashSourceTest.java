package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/**
 * 崩溃行的 {@code source=} 由**崩在哪**决定，不由异常的类型决定（审④ R4-A5）。
 *
 * <p>缺陷原形：入口的 {@code source=} 走 {@code BootJudgement.layerOf(code)}，而那张表把
 * {@code CrashDiagnostic.CODE} 一律算成 {@code boot}——崩在 {@code dev.unimute.host.**} 的 NPE
 * 于是被写成「引导链崩了」。判据本来就在手里：{@code CrashDiagnostic#of} 抓着首帧。
 *
 * <p>这一条钉三个方向：①同一个异常类型在不同包崩 → 必须给不同 source（这正是「按类型判」的错处）；
 * ②我们的垫片（上游包名前缀）算宿主侧，不算游戏；③外层包装不改变结论——取根因的首帧。
 */
class CrashSourceTest {

    @Test
    void theSameExceptionTypeGetsDifferentSourcesDependingOnWhereItWasThrown() {
        String inBoot = CrashSource.of(thrownIn("dev.unimute.boot.UnimuteEntry"));
        String inHost = CrashSource.of(thrownIn("dev.unimute.host.HostLauncher"));
        String inGame = CrashSource.of(thrownIn("net.minecraft.client.Minecraft"));

        assertEquals("boot", inBoot, "崩在引导链就是引导链");
        assertEquals("host-loader", inHost, "崩在宿主装配不许被写成引导链（R4-A5 的原形）");
        assertEquals("game-main", inGame, "崩在游戏自己的代码里就是 game-main");
        assertNotEquals(inBoot, inHost, "同一个异常类型崩在两个包，结论必须不同");
    }

    @Test
    void ourShimsCountAsHostNotAsGame() {
        assertEquals("host-loader", CrashSource.of("net.minecraftforge.eventbus.api.Event"),
                "上游包名前缀下的类是我们写的垫片（上游 jar 不进运行期），崩在这里是我们的实现");
        assertEquals("host-loader", CrashSource.of("org.spongepowered.asm.mixin.injection.callback.CallbackInfo"),
                "CallbackInfo 也是我们提供的垫片");
    }

    @Test
    void theInnermostFrameDecidesNotTheWrapper() {
        Throwable root = thrownIn("dev.unimute.host.HostRunner");
        Throwable wrapper = new RuntimeException("我们的反射执行器包了一层", root);
        wrapper.setStackTrace(new StackTraceElement[] {frame("dev.unimute.host.HostLauncher")});

        assertEquals("host-loader", CrashSource.of(wrapper), "外层包装是我们自己的执行器，判据要走到根因");

        Throwable gameRoot = thrownIn("net.minecraft.client.Minecraft");
        Throwable gameWrapper = new RuntimeException("we wrapped it", gameRoot);
        gameWrapper.setStackTrace(new StackTraceElement[] {frame("dev.unimute.host.HostLauncher")});
        assertEquals("game-main", CrashSource.of(gameWrapper), "包在里面的游戏崩溃不许被算到我们头上");
    }

    @Test
    void noFramesAtAllIsChargedToOurOwnAssembly() {
        Throwable bare = new IllegalStateException("no frames");
        bare.setStackTrace(new StackTraceElement[0]);

        assertEquals("host-loader", CrashSource.of(bare),
                "读不出帧时按我们自己的装配算——证据不足不许推给游戏（规则 3）");
    }

    private static Throwable thrownIn(String className) {
        Throwable thrown = new IllegalStateException("boom at " + className);
        thrown.setStackTrace(new StackTraceElement[] {frame(className)});
        return thrown;
    }

    private static StackTraceElement frame(String className) {
        return new StackTraceElement(className, "tick", "Source.java", 1);
    }
}
