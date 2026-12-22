package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.RefusalLine;
import dev.unimute.failure.Refusals;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 逐条拒绝明细**只有一套形态**（契约 §3.1）：
 * {@code refusal <桶>/<码> code=… clause=… subject=… reason=… detail=…}。
 *
 * <p>本类存在的原因是一次审计结论：同一个概念原先有三套拼法——宿主面是「桶/码 clause subject detail」
 * （没有 {@code code=}、没有 {@code reason=}）、{@code --strict} 是「STRICT/码 subject detail」、
 * {@code --plan-only} 又是「code clause subject」。三套都能被读成「有判决行」，于是脚本按其中一套写解析，
 * 另外两套静默读出空字段，而闸门把三套各自钉成期望值，等于把「判据改成迎合代码」写进了用例。
 *
 * <p>两条用例各守一个方向：
 *
 * <ol>
 *   <li>码有文案时，五个字段一格不少、顺序固定、值与码表同源（本轮改动的正面）；</li>
 *   <li>码没有文案时，{@code reason} 这一格<b>整格不出现</b>而不是印成空值——「取不到」与「取到了空」
 *       在报表里必须分得开，而空值会让下游把它读成「加载器的理由就是空的」。</li>
 * </ol>
 */
class RefusalLineContractShapeTest {

    /** 有文案的码：条款与人话都在 {@link CodeLabels} 里，行的三段都该由它给出。 */
    private static final String LABELED = Refusals.MOD_METADATA_MISSING;

    /**
     * 没有文案的码：只在码表外出现，用来看「取不到」那一路的形状。
     * 它不是产品会产出的码——正因为如此，才必须证明形状在没有文案时仍然是可解析的。
     */
    private static final String UNLABELED = "SOME_CODE_WITHOUT_LABEL";

    @Test
    void theLineCarriesEveryContractCellInOrder() {
        LoadRefusal refusal = refusal(LABELED, "CLS-006");

        String line = "refusal " + refusal;

        assertEquals(1, line.lines().count(), "判决行必须是一行（detail 里的换行要先折掉）: " + line);
        // 行头 = `refusal ` 之后到**下一个**空格之前。`indexOf(' ')` 单独用会命中 `refusal` 后那个空格
        // （下标 7 < 前缀长度 8），substring 直接抛越界——判据必须从前缀之后开始找分隔。
        int headEnd = line.indexOf(' ', "refusal ".length());
        assertTrue(headEnd > "refusal ".length(), "行头之后必须有空格再接字段: " + line);
        assertEquals("MOD_DEFECT/" + LABELED, line.substring("refusal ".length(), headEnd),
                "行头是「桶/码」，桶与码都由统计与码表定，不许调用点自己编: " + line);

        int code = line.indexOf(" code=");
        int clause = line.indexOf(" clause=");
        int subject = line.indexOf(" subject=");
        int reason = line.indexOf(" reason=");
        int detail = line.indexOf(" detail=");
        assertTrue(code > 0, "缺 code= 这一格: " + line);
        assertTrue(clause > code && subject > clause && reason > subject && detail > reason,
                "字段顺序固定为 code → clause → subject → reason → detail，错位会让按 clause= 切串的脚本读错栏: "
                        + line);

        assertEquals(LABELED, cell(line, "code", " clause"), "code= 与行头必须是同一个码: " + line);
        assertEquals("CLS-006", cell(line, "clause", " subject"), "条款取记录自己的那一格: " + line);
        assertEquals("demo.jar#/version", cell(line, "subject", " reason"), "subject 是受影响对象: " + line);
        assertEquals(CodeLabels.require(LABELED).player(), cell(line, "reason", " detail"),
                "reason 必须与码表里那句同源——两处各写一份，界面上与日志里就会打架: " + line);
        assertFalse(cell(line, "detail", "").isBlank(), "detail 是证据，不许空: " + line);
    }

    @Test
    void aReasonThatCannotBeObtainedIsOmittedInsteadOfPrintedEmpty() {
        assertTrue(CodeLabels.of(UNLABELED).isEmpty(),
                "这条用例要的正是「码表里没有这个码」，否则测的是另一件事");

        String line = "refusal " + refusal(UNLABELED, "CLS-005");

        assertFalse(line.contains(" reason="),
                "取不到文案时这一格整格不出现；印成 reason= 空值会被读成「加载器说了一句空话」: " + line);
        assertFalse(line.matches(".*\\sreason=(\\s.*)?"), "空值形态同样不许: " + line);
        assertTrue(line.contains(" code=" + UNLABELED), "code= 与文案无关，永远在: " + line);
        assertTrue(line.contains(" clause=CLS-005"),
                "条款是记录构造时就校验过的事实，不跟着文案一起缺席: " + line);
        assertTrue(line.contains(" subject=demo.jar"), "subject 与文案无关: " + line);
        assertFalse(cell(line, "detail", "").isBlank(), "证据必须还在——少了它，读者只剩一个码名: " + line);

        // 走唯一出口拼出来的那一行：条款整格换成 `-`（缺席会被读成「不是拒绝行」），reason 仍然不印。
        String canonical = RefusalLine.refusal("STRICT", UNLABELED, "demo.jar", "查过三份描述符，一条都没有");
        assertTrue(canonical.contains(" clause=-"),
                "码没登记条款时写 `-`，不许让这一格缺席: " + canonical);
        assertFalse(canonical.contains(" reason="), "文案取不到就是整格不印: " + canonical);
        assertTrue(canonical.startsWith("refusal STRICT/" + UNLABELED + " code=" + UNLABELED),
                "行头、code= 必须是同一个码: " + canonical);
    }

    /** 一条拒绝记录：码、条款由用例给，证据写成能独立复核的样子（含「查过什么」与条数）。 */
    private static LoadRefusal refusal(String code, String clause) {
        return new LoadRefusal(
                code,
                code.equals(UNLABELED) ? "demo.jar" : "demo.jar#/version",
                clause,
                "fabric.mod.json / mods.toml / neoforge.mods.toml 三份都查过：条目里一份都没有",
                new Attribution.SingleModArtifact("demo.jar", "元数据必须可读", List.of("fabric.mod.json")),
                false);
    }

    /**
     * 取一格的值：从 {@code " <key>="} 之后到下一个 {@code " <next>="} 之前（{@code next} 为空表示取到行尾）。
     *
     * <p>两处下标都先断言再切：缺格或顺序反了的时候，`substring` 会抛一句看不出所以然的越界异常，
     * 而那正好是这条用例最该说清楚的时候。
     */
    private static String cell(String line, String key, String next) {
        int marker = line.indexOf(' ' + key + '=');
        assertTrue(marker >= 0, "缺 " + key + "= 这一格: " + line);
        int start = marker + key.length() + 2;
        int end = next.isEmpty() ? line.length() : line.indexOf(next, start);
        assertTrue(end > start, key + "= 之后接不上 " + next + "=，字段顺序不对: " + line);
        return line.substring(start, end).trim();
    }
}
