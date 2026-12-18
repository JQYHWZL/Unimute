package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 标题栏不许把 {@code unknown} 说两遍。
 *
 * <p>dev 形态下版本与来源都答不到，拼出来是 {@code Unimute unknown (1.20.1) - unknown / no packaged
 * version or build stamp}——两个 unknown 叠着，读者第一眼只会以为是两件不同的缺失。判据：只保留第一个
 * unknown，后半段保留**原因**（那是玩家唯一能据此行动的信息）。
 *
 * <p>两向：真版本（带戳）的串必须**一字不动**；重复 unknown 的串才折叠。
 */
class WindowTitleUnknownOnceTest {

    /** 产品真实形态：`versionString` 已经把 `- unknown` 折掉，标题里只剩一个 unknown 与原因段。 */
    @Test
    void theProductFormCarriesExactlyOneUnknownAndKeepsTheReason() {
        String productForm = "Unimute unknown (1.20.1) / no packaged version or build stamp";

        String title = BootProgress.windowTitle(productForm);

        assertEquals(productForm, title, "已折好的形态不许再被改写");
        assertEquals(1, countUnknown(title), "unknown 只许出现一次：" + title);
        assertTrue(title.contains("no packaged version or build stamp"), "原因段不许被折掉：" + title);
    }

    /** 兜底：万一哪条路径仍带着重复的那半截，窗口标题这一层也要把它折成一个。 */
    @Test
    void duplicatedUnknownIsFoldedToOneAndKeepsTheReason() {
        String title = BootProgress.windowTitle(
                "Unimute unknown (1.20.1) - unknown / no packaged version or build stamp");

        assertEquals(1, countUnknown(title), "unknown 只许出现一次：" + title);
        assertTrue(title.contains("no packaged version or build stamp"), "原因不许被折掉：" + title);
    }

    @Test
    void aRealVersionTitleIsLeftUntouched() {
        String original = "Unimute 0.1.0-beta1 (1.20.1) - manifest";

        assertEquals(original, BootProgress.windowTitle(original), "带真版本的标题不许被改写");
        assertEquals(0, countUnknown(original));
    }

    @Test
    void aTitleWithoutADashIsLeftUntouched() {
        assertEquals("Unimute unknown", BootProgress.windowTitle("Unimute unknown"));
    }

    @Test
    void theFoldKeepsTheVersionHalfIntact() {
        String title = BootProgress.windowTitle("Unimute unknown (1.20.1) - unknown / stamp absent");

        assertTrue(title.startsWith("Unimute unknown (1.20.1) - "), "版本那一半必须原样：" + title);
        assertFalse(title.contains("unknown / "), "第二个 unknown 不带原因一起走掉：" + title);
    }

    private static int countUnknown(String text) {
        int count = 0;
        for (String token : text.split("\\s+")) {
            if (token.equals("unknown")) {
                count++;
            }
        }
        return count;
    }
}
