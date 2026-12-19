package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 引导链拒绝时的**判决面**：{@code exit=1} 时 stdout 首行必须是 {@code REFUSED}，其下一行是
 * {@code refusal BOOT/<码> clause=… subject=… detail=…}。
 *
 * <h2>修的是什么（严厉审计 H2）</h2>
 *
 * <p>此前 {@link BootMain} 把引导链自己的拒绝<b>只</b>写到 stderr（一行 {@code 码: 证据}）。后果与
 * {@code docs/loader-cli-contract.md} §2 记的那次事故一模一样：按契约写的脚本读 stdout 找不到判决行，
 * 于是把一条<b>带码拒绝</b>记成「<b>没跑起来</b>」——而「没有判决行 = 没跑起来，不许记成被拒绝」这条规矩
 * 的另一面正是「拒绝必须留判决行」。码是对的、证据也在，只有它在错的流上。
 *
 * <h2>三条判据</h2>
 *
 * <ol>
 *   <li><b>判决在 stdout</b>：首行 {@code REFUSED}，第二行四个字段按固定顺序、四个都不空；</li>
 *   <li><b>只看 stdout 也拿得到结论</b>：把 stderr 整个吞掉，读出来的判决与码完全相同
 *       ——stderr 是给人读的副本，不承担判定；</li>
 *   <li><b>用法错误不是判决</b>：{@code exit=2} 时 stdout 里不许出现 {@code REFUSED}，
 *       否则「参数写错」与「拒绝」在脚本眼里又合成了一件事。</li>
 * </ol>
 */
class BootMainJudgementFaceTest {

    /** 脚本那一侧的读法：只认行首 token（契约 §3.1），其余措辞不稳定。 */
    private static String codeFromStdoutAlone(String stdout) {
        List<String> lines = stdout.lines().toList();
        assertFalse(lines.isEmpty(), "stdout 是空的：一条判决都没有");
        assertEquals("REFUSED", lines.get(0).strip(), "首行判决必须是 REFUSED，实际: " + lines.get(0));
        for (String line : lines.subList(1, lines.size())) {
            if (!line.startsWith("refusal ")) {
                continue;
            }
            String head = line.substring("refusal ".length()).trim().split("\\s+", 2)[0];
            int slash = head.indexOf('/');
            assertTrue(slash > 0 && slash + 1 < head.length(),
                    "判决行的行头必须是「桶/码」，实际: " + head);
            return head.substring(slash + 1);
        }
        throw new AssertionError("首行之后没有 refusal 行，脚本读不到码：" + stdout);
    }

    @Test
    void ourOwnRefusalLandsOnStdoutAsOneRefusalLine(@TempDir Path directory)
            throws IOException, InterruptedException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        // 空 meta：版本 json 不存在 —— 走到 BootRefusal(VERSION_JSON_MISSING)。
        int exit = BootMain.run(new String[] {"plan", "--meta", directory.toString()},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        String stdout = out.toString(StandardCharsets.UTF_8);
        assertEquals(BootMain.EXIT_REFUSED, exit, stdout + " // stderr=" + err.toString(StandardCharsets.UTF_8));
        assertEquals("VERSION_JSON_MISSING", codeFromStdoutAlone(stdout));

        String judgement = stdout.lines().toList().get(1);
        // 行头是「桶/码」（与宿主面同形），字段顺序固定（契约 §3.1）：clause → subject → detail。
        // 顺序错，下游切串就会静默读错栏。
        assertTrue(judgement.startsWith("refusal BOOT/VERSION_JSON_MISSING "),
                "行头必须是「refusal BOOT/<码>」，实际: " + judgement);
        int clause = judgement.indexOf("clause=-");
        int subject = judgement.indexOf(" subject=version-json");
        int detail = judgement.indexOf(" detail=");
        assertTrue(clause > 0 && subject > clause && detail > subject,
                "字段必须按 clause → subject → detail 出现，实际: " + judgement);
        assertTrue(judgement.length() > detail + " detail=".length(),
                "detail 是空的——证据缺失与「没有拒绝」在报表里长得一样: " + judgement);
        // stderr 那一份保留（人读更顺），但它是副本：码在同一件事实上。
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("VERSION_JSON_MISSING"),
                "stderr 副本不见了: " + err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void theJudgementIsReadableWithoutStderr(@TempDir Path directory) throws IOException, InterruptedException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int exit = BootMain.run(new String[] {"plan", "--meta", directory.toString()},
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(OutputStream.nullOutputStream()));

        // stderr 全丢掉之后，结论与码一个字都不该变：判定只依赖 stdout。
        assertEquals(BootMain.EXIT_REFUSED, exit);
        assertEquals("VERSION_JSON_MISSING", codeFromStdoutAlone(out.toString(StandardCharsets.UTF_8)));
    }

    @Test
    void usageErrorsCarryNoJudgementLine() throws IOException, InterruptedException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int exit = BootMain.run(new String[] {}, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        assertEquals(BootMain.EXIT_USAGE, exit);
        String stdout = out.toString(StandardCharsets.UTF_8);
        assertFalse(stdout.contains("REFUSED"),
                "用法错误是参数错、不是判决：给出 REFUSED 会让脚本把它记成「被拒绝」: " + stdout);
        assertFalse(stdout.contains("refusal "), "用法错误不许有逐条明细行: " + stdout);
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("用法"),
                "用法错误仍然要被人读得到（stderr）: " + err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void theChildRefusalLineCarriesTheChildsOwnCode() {
        Deque<String> empty = new ArrayDeque<>();
        assertEquals("GAME_MAIN_THREW",
                BootMain.codeOfChildRefusal(
                        "UNIMUTE_LAUNCH_REFUSED code=GAME_MAIN_THREW detail=首帧=Main.main(Main.java:1)",
                        empty),
                "我们入口的判决行里 code= 那一格就是码，不许另编一个");

        Deque<String> loaderTail = new ArrayDeque<>(
                List.of("PASS nothing", "REFUSED sodium.jar", "refusal MOD_CONFLICT/REGISTRY_DUPLICATE clause=CLS-022"));
        assertEquals("REGISTRY_DUPLICATE",
                BootMain.codeOfChildRefusal("REFUSED sodium.jar", loaderTail),
                "宿主面的 REFUSED 行后面那条 refusal 的码就是它");

        assertEquals(BootJudgement.CHILD_CODE_UNREADABLE, BootMain.codeOfChildRefusal("REFUSED sodium.jar", empty),
                "读不出码就明说读不出，不替子进程编一个");
    }

    @Test
    void theChildJudgementIsAlsoWrittenToStdout() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BootJudgement.print(new PrintStream(out, true, StandardCharsets.UTF_8),
                BootJudgement.CHILD_OWNER, "GAME_MAIN_THREW", "child:RUN_COMMAND",
                "UNIMUTE_LAUNCH_REFUSED code=GAME_MAIN_THREW detail=首帧=Main.main(Main.java:1)");

        String stdout = out.toString(StandardCharsets.UTF_8);
        // 子进程的判决原本只活在它的 stdout 上、我们只留末尾若干行；不补这一条，外层脚本仍是「没跑起来」。
        assertEquals("GAME_MAIN_THREW", codeFromStdoutAlone(stdout));
        assertTrue(stdout.contains("subject=child:RUN_COMMAND"), stdout);
    }

    /**
     * H3：拒绝明细一多，判决行会被挤出末尾窗口——**旧实现的死法就是这样**。
     *
     * <p>这条用例把那个场景造出来（前提先断言：窗口里确实已经没有判决行），再断言判决仍读得到。
     * 走的是泵里那条同一个函数 {@code emitChildLine}，窗口常量也是产品自己的 {@code DECISION_TAIL_LINES}，
     * 所以「窗口够不够长」这件事由产品决定，用例只负责把条目堆到足够多。
     */
    @Test
    void aLongRefusalListStillLeavesTheJudgementReadable() {
        Deque<String> tail = new ArrayDeque<>();
        BootMain.DecisionWatch decisions = new BootMain.DecisionWatch();
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());

        feedLine(sink, tail, decisions, "REFUSED sodium.jar");
        int entries = BootMain.DECISION_TAIL_LINES * 2;
        for (int index = 0; index < entries; index++) {
            feedLine(sink, tail, decisions, "refusal MOD_CONFLICT/REGISTRY_DUPLICATE clause=CLS-022 "
                    + "subject=item:" + index + " reason=注册项重名 detail=两边都登记了 minecraft:item:" + index);
        }

        assertTrue(tail.stream().noneMatch(line -> line.startsWith("REFUSED")),
                "场景没造出来：判决行仍在窗口里（条目数 " + entries + " 少于窗口？）");
        assertEquals("REFUSED sodium.jar", decisions.judgementLine(),
                "判决行被挤出窗口之后必须仍然读得到，否则真实拒绝会被判成「没有判决」");
        assertEquals("REGISTRY_DUPLICATE",
                BootMain.codeOfChildRefusal(decisions.judgementLine(), decisions.refusalLines()),
                "码要从流式记下的明细里取");
        assertEquals(entries, decisions.refusalTotal(), "条目总数要数全");
        assertEquals(BootMain.DecisionWatch.KEEP_REFUSALS, decisions.refusalLines().size(),
                "明细只留前若干条：判读只要一条，内存不许随制品数增长");
    }

    /**
     * H3 的端到端那一半：真的起一个子进程，让它打出 {@code REFUSED} 之后再说 {@code 3×窗口} 条明细。
     *
     * <p>旧实现只会看到末尾窗口，判决行必然被挤出 → {@code EXIT_NO_DECISION}（「没跑起来」）。
     * 这条用例要的是 {@code EXIT_REFUSED}，并且我们这一面把码补在 stdout 上。
     */
    @Test
    void aChildWhoseRefusalsExceedTheWindowIsStillJudgedRefused(@TempDir Path directory)
            throws IOException, InterruptedException, java.net.URISyntaxException {
        LaunchLayout layout = layout(directory);
        Path testClasses = Path.of(BootMainJudgementFaceTest.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int exit = BootMain.run(new String[] {
                "run", "--meta", layout.metaRoot().toString(),
                "--game-dir", layout.gameDirectory().toString(),
                "--java", layout.javaExecutable().toString(),
                "--version", "1.20.1",
                "--entry", RefusalFloodChild.class.getName(),
                "--entry-jar", testClasses.toString(),
                "--timeout", "90"},
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));

        String stdout = out.toString(StandardCharsets.UTF_8);
        assertEquals(BootMain.EXIT_REFUSED, exit,
                "判决行被挤出窗口之后必须仍判成拒绝，不许落成「没跑起来」: " + err.toString(StandardCharsets.UTF_8));
        long emitted = stdout.lines().count();
        assertTrue(emitted > BootMain.DECISION_TAIL_LINES,
                "场景没造出来：输出只有 " + emitted + " 行（窗口 " + BootMain.DECISION_TAIL_LINES + "），头几行="
                        + stdout.lines().limit(5).toList() + " stderr=" + err.toString(StandardCharsets.UTF_8));
        assertTrue(stdout.contains("refusal CHILD/REGISTRY_DUPLICATE "),
                "码要从流式记下的明细里取，并补到我们这一面的 stdout 上: " + stdout.lines().reduce((a, b) -> b));
    }

    /** 一个最小 meta 布局：版本 json 里 mainClass 是原版，子 JVM 的入口由 {@code --entry} 换掉。 */
    private static LaunchLayout layout(Path directory) throws IOException {
        Path meta = directory.resolve("meta");
        Path versionDirectory = Files.createDirectories(meta.resolve("versions/1.20.1"));
        Files.writeString(versionDirectory.resolve("1.20.1.json"), """
                {
                  "id": "1.20.1",
                  "mainClass": "net.minecraft.client.main.Main",
                  "assetIndex": { "id": "5" },
                  "javaVersion": { "component": "java-runtime-test", "majorVersion": 17 },
                  "libraries": [],
                  "arguments": {
                    "jvm": [ "-cp", "${classpath}" ],
                    "game": [ "--username", "${auth_player_name}" ]
                  }
                }
                """);
        Files.writeString(versionDirectory.resolve("1.20.1.jar"), "version-jar");
        Path natives = Files.createDirectories(meta.resolve("natives/1.20.1"));
        Files.writeString(natives.resolve("lwjgl.dll"), "native");
        Path assets = Files.createDirectories(meta.resolve("assets"));
        Path gameDirectory = Files.createDirectories(directory.resolve("run"));
        // 真的 java：这一条用例要起的是真进程，不是替身。
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path javaExecutable = Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
        return new LaunchLayout(meta, javaExecutable, gameDirectory, assets, LaunchLayout.Auth.offlinePlaceholder());
    }

    private static void feedLine(
            PrintStream echo, Deque<String> tail, BootMain.DecisionWatch decisions, String line) {
        // 泵按 '\n' 切行之后才交给 emitChildLine，所以这里给的是**不带行尾**的那一段字节。
        BootMain.emitChildLine(echo, tail, decisions, line.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 四个可执行入口（{@code BootMain} / {@code Pcl2VersionJson} / {@code MainClassProbe} / {@code AliasAudit}）
     * 共用同一个拒绝汇：这一条钉住汇本身的两档语义，免得哪个入口接错了档。
     */
    @Test
    void theSharedFunnelKeepsUsageOutOfTheJudgementFace() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int exit = BootJudgement.report(new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                BootRefusal.refuse(BootCode.USAGE, "用法: 缺 --meta"));

        assertEquals(BootMain.EXIT_USAGE, exit, "用法错误是参数错（2），不是拒绝（1）");
        assertEquals("", out.toString(StandardCharsets.UTF_8), "用法错误不许在 stdout 上冒充判决");
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("缺 --meta"), "人读那一份要留着");
    }

    @Test
    void theSharedFunnelPrintsJudgementForRefusals() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int exit = BootJudgement.report(new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(OutputStream.nullOutputStream()),
                BootRefusal.refuse(BootCode.LAUNCHER_ALIAS_INCOMPLETE, "继承链没写、入口不是我们的"));

        assertEquals(BootMain.EXIT_REFUSED, exit);
        String stdout = out.toString(StandardCharsets.UTF_8);
        assertEquals("LAUNCHER_ALIAS_INCOMPLETE", codeFromStdoutAlone(stdout));
        assertTrue(stdout.contains("subject=launcher-alias"), stdout);
    }

    /** 每一枚码都要说清它管哪个对象：空 subject、或把码名抄进 subject，都是「登记了但没写」。 */
    @Test
    void everyBootCodeNamesTheObjectItRefuses() {
        List<String> problems = new ArrayList<>();
        for (BootCode code : BootCode.values()) {
            String subject = BootJudgement.subjectOf(code);
            if (subject.isBlank()) {
                problems.add(code + ": subject 为空");
            }
            if (subject.indexOf(' ') >= 0) {
                problems.add(code + ": subject 里有空格（机器字段会被切错栏）: " + subject);
            }
            if (subject.equals(code.text()) || subject.contains(code.text())) {
                problems.add(code + ": subject 把码名抄了一遍，没说自己管哪个对象: " + subject);
            }
        }
        assertTrue(problems.isEmpty(), problems.toString());
    }

    /** 夹具：一个空 meta 目录就够——版本 json 不存在正是第一条用例要的那条拒绝。 */
    @Test
    void theFixtureDirectoryIsEmpty(@TempDir Path directory) throws IOException {
        assertTrue(Files.isDirectory(directory), "临时目录必须存在");
        assertEquals(0, Files.list(directory).count(), "夹具里不许有版本 json，否则走不到 VERSION_JSON_MISSING");
    }
}
