package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

/**
 * 启动屏「本次启动说明」那一格：{@code ABSENT} 要分两态说。
 *
 * <h2>修的是什么</h2>
 *
 * <p>用户截图里那一行是 {@code status notes: loader wrote no status}。它背后其实是两件事：
 * **本次启动还没走到仲裁那一步**（该等）与**这一版宿主根本不写这个文件**（该换宿主）。
 * 合成一句，玩家既不知道要不要等，也不知道该换谁。判据是 {@link BootProgress#absentShape}：
 * 只看**宿主自己打的**三条台账标记，客户端那三格不算。
 *
 * <h2>两向都钉</h2>
 *
 * <p>第一族用例造「宿主打过了台账却没有文件」；第二族造「只走到第 1 格」；第三条专门钉住
 * 「客户端起来了 ≠ 加载器跑了」——原版直通时 {@code Datafixer Bootstrap} / {@code Setting user:} /
 * {@code Backend library} 照样出现，拿它当宿主证据就会把「没接管」误说成「宿主旧」。
 * 另一条钉住两句话在两张表里都真的存在且彼此不同（未知键在 {@link SplashText#get} 里是直接暴露的）。
 */
class SplashAbsentShapeTest {

    /** 宿主自己打的台账（stdout 三条）：任何一条都说明「接缝跑过了」。 */
    private static final EnumSet<SplashStep> HOST_LEDGER =
            EnumSet.of(SplashStep.CLASS_TABLE, SplashStep.INJECT, SplashStep.ENTRYPOINT);

    /** 客户端日志那三格：客户端起来了，不等于加载器跑过了。 */
    private static final EnumSet<SplashStep> CLIENT_ONLY =
            EnumSet.of(SplashStep.GAME_MAIN, SplashStep.IGNITION, SplashStep.WINDOW);

    @Test
    void aHostThatPrintedItsOwnLedgerIsSaidToHaveNoWriter() {
        for (SplashStep host : HOST_LEDGER) {
            EnumSet<SplashStep> observed = EnumSet.of(SplashStep.ARGUMENTS, host);
            assertEquals(BootProgress.AbsentShape.NO_WRITER, BootProgress.absentShape(observed),
                    "宿主打了自己的台账（" + host + "）却仍没有说明文件 → 这一版宿主不写它");
        }
    }

    @Test
    void aLaunchThatOnlyHasItsOwnArgumentStepIsSaidToBeUnreached() {
        assertEquals(BootProgress.AbsentShape.UNREACHED,
                BootProgress.absentShape(EnumSet.of(SplashStep.ARGUMENTS)),
                "只有第 1 格证据时，本次启动还没走到仲裁那一步");
    }

    @Test
    void clientSideStagesAreNotEvidenceThatTheHostRan() {
        EnumSet<SplashStep> observed = EnumSet.of(SplashStep.ARGUMENTS);
        observed.addAll(CLIENT_ONLY);
        assertEquals(BootProgress.AbsentShape.UNREACHED, BootProgress.absentShape(observed),
                "原版直通也会让客户端那三格出现；拿它当宿主证据会把「没接管」说成「宿主旧」");
    }

    @Test
    void theTwoSentencesExistInBothTablesAndSayDifferentThings() {
        SplashText early = SplashText.forGlyphs(false);
        SplashText chinese = SplashText.forGlyphs(true);
        String unreached = early.get("notesAbsentUnreached");
        String noWriter = early.get("notesAbsentNoWriter");
        assertNotEquals(unreached, noWriter, "两态必须说两句不同的话，否则屏幕上还是分不出来");
        assertTrue(unreached.toLowerCase(java.util.Locale.ROOT).contains("not reached"),
                "「没走到那一步」那句要说出 not reached: " + unreached);
        assertTrue(noWriter.toLowerCase(java.util.Locale.ROOT).contains("writes no status"),
                "「这一版宿主不写」那句要说出 writes no status: " + noWriter);
        assertNotEquals(chinese.get("notesAbsentUnreached"), chinese.get("notesAbsentNoWriter"),
                "中文表同样要两句（字库就绪那天直接换表，不改逻辑）");
        // 早期界面只许 ASCII：这一条与启动时的闸门同源，加一条中文进 EN 表当场红在这里。
        SplashText.requireAsciiEarly();
    }
}
