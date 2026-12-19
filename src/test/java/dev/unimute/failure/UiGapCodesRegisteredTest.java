package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 两个 UI 缺口码必须**在码表里**，而不是只活在 {@code ModsButton} 的裸字符串常量里。
 *
 * <p>为什么单独钉这一条：它们被打印了很久，却从没进过 {@code CapabilityGapCodes}——玩家面永远看不见，
 * 报表里它们是「未登记码」。这是「登记与产出分处两地」的典型（const-drift）：产出点照常打日志，
 * 于是没人发现码表少了它。
 */
class UiGapCodesRegisteredTest {

    private static final List<String> UI_CODES = List.of(
            CapabilityGapCodes.Code.UI_BUTTON_FIXED_BAND.code(),
            CapabilityGapCodes.Code.UI_MODS_FIELD_UNREADABLE.code());

    @Test
    void bothUiCodesAreInTheGapRegistry() {
        for (String code : UI_CODES) {
            assertTrue(CapabilityGapCodes.all().contains(code), "缺口码必须进能力缺口集合: " + code);
            assertEquals(
                    CapabilityGapCodes.Family.HOST_SIDE,
                    CapabilityGapCodes.familyOf(code).orElseThrow(() -> new AssertionError("没有家族: " + code)),
                    "两个 UI 缺口归宿主侧: " + code);
        }
    }

    @Test
    void bothUiCodesHavePlayerFacingCopy() {
        for (String code : UI_CODES) {
            CodeLabels.Label label = CodeLabels.require(code);
            assertEquals(java.util.Optional.of(CodeLabels.Owner.LOADER_DEBT), label.owner(),
                    "读不到屏幕/读不到证据是我们的债: " + code);
            assertFalse(label.player().isBlank(), "必须有给玩家的一句话: " + code);
            assertFalse(label.fix().isBlank(), "必须有指路: " + code);
        }
    }

    @Test
    void modsButtonKeepsNoSecondCopyOfTheLiterals() throws java.io.IOException {
        String source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/dev/unimute/host/builtin/ModsButton.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        for (String code : UI_CODES) {
            assertFalse(source.contains("\"" + code + "\""),
                    "ModsButton 里不许再有同值字面量（同一件事只有一个来源）: " + code);
        }
    }
}
