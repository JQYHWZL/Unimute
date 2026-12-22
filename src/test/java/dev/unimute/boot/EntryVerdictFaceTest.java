package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.BootFailure;
import dev.unimute.failure.CrashDiagnostic;
import dev.unimute.failure.HostCodes;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * D3：入口的拒绝必须产出**契约判决行**（{@code docs/loader-cli-contract.md} §2／§3.1）。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>入口曾经只打一句 {@code UNIMUTE_LAUNCH_REFUSED code=… detail=…}，{@code REFUSED} 判决行与
 * {@code refusal …} 字段行<b>一条都没有</b>——而全仓唯一正确的拼法就在 {@link BootJudgement#print}，
 * 入口从来没引用过它。按契约 §2 写的脚本看到「exit=1 且 stdout 没有判决行」，会把一条带码拒绝
 * 记成「没跑起来」，结论整个反过来。
 */
class EntryVerdictFaceTest {

    private static List<String> verdictLines(BootFailure.Kind kind, String code, String detail) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        UnimuteEntry.printVerdict(new PrintStream(buffer, true, StandardCharsets.UTF_8), kind, code, detail);
        return buffer.toString(StandardCharsets.UTF_8).lines().toList();
    }

    /** 一次拒绝只出**一个码、一条判决、一句机器行**：旧写法同一件事打三行、两个码。 */
    @Test
    void oneRefusalPrintsOneCodeExactlyOnce() {
        List<String> lines = verdictLines(BootFailure.Kind.REFUSED,
                BootCode.MODS_DIRECTORY_UNREADABLE.text(), "mods 目录存在但列不出来");

        assertEquals("REFUSED", lines.get(0), "首行必须是 REFUSED（契约 §2）: " + lines);
        List<String> refusals = lines.stream().filter(line -> line.startsWith("refusal ")).toList();
        assertEquals(1, refusals.size(), "判决行只该有一条: " + lines);
        assertTrue(refusals.get(0).startsWith("refusal BOOT/MODS_DIRECTORY_UNREADABLE "),
                "行头是「桶/码」，与宿主面同形: " + refusals.get(0));

        List<String> machine = lines.stream().filter(line -> line.startsWith("UNIMUTE_LAUNCH_REFUSED")).toList();
        assertEquals(1, machine.size(),
                "脚本按这句取码，所以它必须还在——但只许一条（旧写法一次失败三条）: " + lines);

        assertEquals(3, lines.size(), "一次拒绝的总行数就是这三行: " + lines);
        assertTrue(machine.get(0).contains("code=" + BootCode.MODS_DIRECTORY_UNREADABLE.text()),
                "两句的码必须同源: " + machine.get(0));
    }

    /**
     * 字段顺序由 {@code RefusalLine} 独占（{@code code → clause → subject → reason → detail}）。
     *
     * <p>顺序错，下游按 {@code clause=} 切串的脚本会静默读错栏；这也是「两处各拼一遍」最容易踩的一格。
     */
    @Test
    void theRefusalLineKeepsTheContractFieldOrder() {
        String line = verdictLines(BootFailure.Kind.REFUSED, HostCodes.GAME_MAIN_THREW, "主类 main 抛出")
                .stream().filter(text -> text.startsWith("refusal ")).findFirst().orElseThrow();

        int clause = line.indexOf(" clause=-");
        int subject = line.indexOf(" subject=");
        int reason = line.indexOf(" reason=");
        int detail = line.indexOf(" detail=");
        assertTrue(clause > 0 && subject > clause && detail > subject,
                "clause → subject → detail 的顺序不许变: " + line);
        assertTrue(reason > subject && reason < detail,
                "reason 夹在 subject 与 detail 之间（契约 §3.1 的固定顺序）: " + line);
        assertTrue(line.length() > detail + " detail=".length(), "detail 是空的: " + line);
    }

    /** 崩溃不是拒绝：契约 §2 给崩溃的是 {@code UNIMUTE_CRASH} 与栈，不是 {@code REFUSED}。 */
    @Test
    void aCrashNeverClaimsARefusal() {
        List<String> lines = verdictLines(BootFailure.Kind.CRASHED, CrashDiagnostic.CODE, "我们自己的前提被破坏");
        assertTrue(lines.stream().noneMatch(line -> line.equals("REFUSED")),
                "崩溃打 REFUSED 等于把「我们崩了」写成「我们按条款拒了」: " + lines);
        assertTrue(lines.stream().noneMatch(line -> line.startsWith("refusal ")),
                "崩溃没有逐条拒绝明细: " + lines);
        // D-03（2026-12-22 审计）：这一格原来断言「脚本认的 UNIMUTE_LAUNCH_REFUSED 那句还要留着」，
        // 而那正是缺陷本身——父进程与外部脚本都优先认这一行，一次 exit=3 的崩溃就被报成 exit=1 的拒绝。
        // 现在断言反过来：崩溃档**不许**出现拒绝标记；崩溃行由 refuse 那一侧产出（带首帧），
        // printVerdict 的职责只有「别印拒绝标记」。
        assertTrue(lines.stream().noneMatch(line -> line.startsWith("UNIMUTE_LAUNCH_REFUSED")),
                "崩溃档不许印拒绝标记（父进程会据此把 exit=3 报成 exit=1）: " + lines);
    }

    /**
     * {@code subject=} 不许空、不许带空格、不许把码名抄一遍——码表外的码（宿主那一侧来的）
     * 按「属于哪一层」作答，与 {@code UNIMUTE_CRASH source=} 同一张三分表。
     */
    @Test
    void everyRefusedCodeNamesTheObjectItRefuses() {
        List<String> problems = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        for (BootCode code : BootCode.values()) {
            codes.add(code.text());
        }
        codes.add(HostCodes.GAME_MAIN_THREW);
        codes.add(CrashDiagnostic.CODE);
        codes.add("MAPPINGS_ABSENT");

        for (String code : codes) {
            String subject = BootJudgement.subjectOf(code);
            if (subject.isBlank()) {
                problems.add(code + ": subject 为空");
            }
            if (subject.indexOf(' ') >= 0) {
                problems.add(code + ": subject 里有空格（机器字段会被切错栏）: " + subject);
            }
            if (subject.equals(code) || subject.contains(code)) {
                problems.add(code + ": subject 把码名抄了一遍: " + subject);
            }
        }
        assertTrue(problems.isEmpty(), problems.toString());
    }

    /** 码表外的码走层归属：三档与崩溃行同源，不另立一份。 */
    @Test
    void codesOutsideTheBootTableAnswerWithTheirLayer() {
        assertEquals("command-line", BootJudgement.subjectOf(BootCode.USAGE.text()));
        assertEquals("game-main", BootJudgement.subjectOf(HostCodes.GAME_MAIN_THREW));
        assertEquals("boot", BootJudgement.subjectOf(CrashDiagnostic.CODE));
        assertEquals("host-loader", BootJudgement.subjectOf("MAPPINGS_ABSENT"),
                "认不出的码按宿主装配那一层答，不许空着");
    }

    /** 退出码的码名形态与枚举形态必须同一张表：多出来的一份就是下一次分叉的起点。 */
    @Test
    void theNamedExitCodeTableMatchesTheEnumOne() {
        for (BootCode code : BootCode.values()) {
            assertEquals(BootJudgement.exitCodeOf(code), BootJudgement.exitCodeOf(code.text()),
                    "码名与枚举必须给出同一个退出码: " + code);
        }
        assertEquals(BootMain.EXIT_REFUSED, BootJudgement.exitCodeOf("MAPPINGS_ABSENT"),
                "码表外的码按拒绝（1）");
    }

    /** 取不到文案时整格让位：不许编一句「未知」冒充加载器的说法（契约 §4）。 */
    @Test
    void anUnlabelledCodePrintsNoInventedReason() {
        String line = verdictLines(BootFailure.Kind.REFUSED, BootCode.MODS_DIRECTORY_UNREADABLE.text(),
                "mods 目录存在但列不出来")
                .stream().filter(text -> text.startsWith("refusal ")).findFirst().orElseThrow();
        assertFalse(line.contains("reason=未知"), "不许编一句「未知」: " + line);
        assertFalse(line.contains("reason=null"), "不许把 null 当文案: " + line);
    }
}
