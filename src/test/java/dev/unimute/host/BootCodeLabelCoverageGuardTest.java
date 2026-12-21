package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.BootCode;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.RefusalLine;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 引导链的每一枚码都必须带玩家文案（T5-01）。
 *
 * <p>缺陷形态：负责"有产出点必须有文案"的那条判据，候选集只装 {@code Refusals} 与
 * {@code CapabilityGapCodes}——{@code BootCode} 不在其中；而反方向那条（文案表里不许出现码表外的码）
 * 却把 {@code BootCode} 算作已声明。只做反向不做正向，等于只守了"别多写"、没守"别漏写"。
 * 后果是 26 枚引导链码至今一条文案都没有：指引它们的拒绝行里 {@code reason=} 永远整格缺席，
 * 玩家读到的是一串大写码名，而本该兜住这一点的用例只断言"不许写 reason=未知/null"——
 * 整段缺失的时候它恒绿。
 *
 * <p>两条用例各守一个方向：①每一枚 {@link BootCode} 都能在文案表里查到；
 * ②同一条判据在一枚确实没登记的码名上必须点名。只有①的用例，绿的原因可能是"什么都没扫到"。
 */
class BootCodeLabelCoverageGuardTest {

    @Test
    void everyBootCodeHasAPlayerSentence() {
        List<String> missing = unlabelled(namesOf());

        assertEquals(List.of(), missing,
                () -> "这些引导链码在产品里有产出点（BootJudgement#print 递进拒绝行），却没有玩家文案："
                        + "拒绝行里 reason= 会整格缺席，玩家只看到一串大写码名 → " + missing);
        assertFalse(namesOf().isEmpty(), "一枚引导链码都没扫到：这条用例会替缺席假绿");
    }

    /** 判据的正例：拿一枚确实没登记的码名走同一条判据，它必须被点名。 */
    @Test
    void theGuardReportsACodeThatNobodyLabelled() {
        String fresh = "A_BOOT_CODE_ADDED_WITHOUT_A_LABEL";

        assertTrue(CodeLabels.of(fresh).isEmpty(), "这条用例要的正是「文案表里没有这个码」");

        assertEquals(List.of(fresh), unlabelled(List.of(fresh)),
                "判据在没登记的码名上必须点名；点不出来说明它恒绿");
    }

    /** 文案要真的走到行上：引导链那一行必须带 reason=，且与码表同一句。 */
    @Test
    void theLabelReachesTheBootRefusalLineAsReason() {
        BootCode code = BootCode.GAME_DIRECTORY_MISSING;

        String line = RefusalLine.refusal(
                "BOOT", code.name(), "game-directory", "查过 --gameDir 与启动档案：目录不存在，条目数 0");

        assertTrue(line.contains(" reason="), "引导链拒绝行缺 reason=，玩家只看到码名: " + line);
        assertTrue(line.contains("reason=" + CodeLabels.require(code.name()).player()),
                "行上的 reason= 必须与码表里那句同源，两处各写一份迟早打架: " + line);
        assertTrue(line.contains(" code=" + code.name()), "码也在行上（契约 §3.1 的五格）: " + line);
    }

    private static List<String> namesOf() {
        List<String> names = new ArrayList<>();
        for (BootCode code : BootCode.values()) {
            names.add(code.name());
        }
        return names;
    }

    private static List<String> unlabelled(List<String> codes) {
        List<String> missing = new ArrayList<>();
        for (String code : codes) {
            if (CodeLabels.of(code).isEmpty()) {
                missing.add(code);
            }
        }
        return missing;
    }
}
