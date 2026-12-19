package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/**
 * `install()` 的三档结局——**它们是这一整族缺陷的判据**，所以做成纯函数单测。
 *
 * <p>修的是什么：旧判据是「这次拿到的屏幕对象是不是上次那个」，而 `Screen#init()` 重建会清空 children
 * 却**不换对象**——于是重建之后命中 skip，日志写着「已装」，玩家看到的是没有按钮、Realms 也回到整行。
 * 现在的判据是「**当前** children 里到底有没有我们那个按钮」，三档由 {@code installPhase} 回答。
 *
 * <p>三档互斥且都必须可达：`installed`（第一次）/ `reinstalled after re-init`（装过但这次不在）/
 * `skip=present`（当前就在）。**没有 `skip=already-installed` 这一档**——它就是那个 bug 的名字。
 */
class ModsButtonInstallPhaseTest {

    @Test
    void theFirstInstallIsCalledPlainInstalled() {
        assertEquals("installed", ModsButton.installPhase(false, false));
    }

    @Test
    void aRebuiltScreenIsReinstalledNotSkipped() {
        assertEquals("reinstalled after re-init", ModsButton.installPhase(false, true),
                "装过、但当前 children 里没有 → 必须补装（旧的按对象判会误报成 skip）");
    }

    @Test
    void anAlreadyPresentButtonIsSkipped() {
        assertEquals("skip=present", ModsButton.installPhase(true, true));
        assertEquals("skip=present", ModsButton.installPhase(true, false),
                "当前 children 里已经有，就是跳过——与「以前装过没有」无关");
    }

    /** 三档两两不同：任何两档同形都会让「看不见」与「跳过」在日志里分不开。 */
    @Test
    void theThreePhasesArePairwiseDistinct() {
        String installed = ModsButton.installPhase(false, false);
        String reinstalled = ModsButton.installPhase(false, true);
        String skipped = ModsButton.installPhase(true, true);

        assertNotEquals(installed, reinstalled);
        assertNotEquals(installed, skipped);
        assertNotEquals(reinstalled, skipped);
    }
}
