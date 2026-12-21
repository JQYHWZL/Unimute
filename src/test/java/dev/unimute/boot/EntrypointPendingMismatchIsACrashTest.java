package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.BootFailure;
import dev.unimute.failure.HostCodes;
import org.junit.jupiter.api.Test;

/**
 * `ENTRYPOINT_PENDING_MISMATCH` 必须走崩溃档，`GAME_MAIN_ABSENT` 必须仍走拒绝档。
 *
 * <p>为什么这两条要钉在一起：同一个码的退出档曾经写在两处——`failure/HostCodes` 的码表写 exit 3，
 * 而入口的 `FATAL_CODES` 没跟上，于是 `kindOf` 判 REFUSED、`verdictExit` 给 1、也不打崩溃首帧。
 * 退出码 1 与 `EXIT_REFUSED` 同码，外部脚本把「已经进运行期、玩家可能都跑完了，只是有入口点没执行」
 * 记成「模组被拒（没进运行期）」——正是「`REFUSED` 严格等于没进运行期」那条不变式要堵的翻转。
 *
 * <p>退出码 3 就是 {@code UnimuteEntry.EXIT_CRASHED}（那一格是 private，用例里写数字并在两处注释点名，
 * 不为测试再放宽第二个成员）。
 *
 * <p>两条用例只改一个变量：码本身。前者抛在 `main.run()` **之后**（我们自己的缺陷），
 * 后者抛在 `main` **之前**（环境或制品侧，REFUSED/1 与不变式一致），所以两条的期望必须相反。
 */
class EntrypointPendingMismatchIsACrashTest {

    @Test
    void pendingEntryMismatchIsACrashEvenThoughItHappensAfterTheGameRan() {
        BootFailure.Kind kind = UnimuteEntry.kindOf(HostCodes.ENTRYPOINT_PENDING_MISMATCH);

        assertEquals(BootFailure.Kind.CRASHED, kind, "抛在 main.run() 之后只说明「游戏跑过」，不说明「模组被拒」");
        assertEquals(
                3,
                UnimuteEntry.verdictExit(kind, HostCodes.ENTRYPOINT_PENDING_MISMATCH),
                "码表把它登记成 exit 3，入口侧不许给 1");
    }

    @Test
    void gameMainAbsentStaysARefusalBecauseItHappensBeforeMain() {
        BootFailure.Kind kind = UnimuteEntry.kindOf(HostCodes.GAME_MAIN_ABSENT);

        assertEquals(BootFailure.Kind.REFUSED, kind, "抛在 main 之前：这一档仍是按条款拒绝，不许连带改");
        assertTrue(
                UnimuteEntry.verdictExit(kind, HostCodes.GAME_MAIN_ABSENT) != 3,
                "拒绝档的退出码不许等于崩溃档");
    }
}
