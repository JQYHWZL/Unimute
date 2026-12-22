package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

/**
 * {@link MixinPluginHost#onLoad} 的返回约定：插件不可用（取不到 / 建不起来）时返回 {@code false}。
 *
 * <p><b>这条用例在证什么</b>（审④ R4-A3）：此前不可用时走 {@code LENIENT} 的空 {@code onLoad} 返回 true，
 * 与 javadoc 写的约定相反。今天两条调用点都先判 {@code available()} 所以没炸，但约定是写给下一个调用方的——
 * 只读 {@code onLoad} 返回值的调用方会把「没有插件」读成「插件同意了」。这条用例把约定钉在实现上。
 */
class MixinPluginHostOnLoadContractTest {

    @Test
    void anUnavailableHostReportsOnLoadFailureInsteadOfSuccess() {
        MixinPluginHost host = MixinPluginHost.openMissing("a.jar", "com.example.Missing", "插件类取不到");
        try {
            assertFalse(host.available(), "夹具就是不可用的插件宿主");
            assertFalse(
                    host.onLoad("cfg.mixins.json"),
                    "插件不可用时 onLoad 必须返回 false——不许经 LENIENT 空实现把「没有插件」报成「同意了」");
            assertNotNull(host.failureCode(), "不可用的原因仍由 failureCode 单独给出（不许被这个约定吞掉）");
            assertEquals(
                    MixinPluginHost.UNRESOLVED,
                    host.failureCode(),
                    "取不到的插件记 UNRESOLVED，与「插件抛出」那一档分开");
        } finally {
            host.close();
        }
    }
}
