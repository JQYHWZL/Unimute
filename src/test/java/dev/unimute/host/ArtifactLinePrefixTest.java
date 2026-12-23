package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 逐件行只有两条，且**前缀必须不同**（契约 §3.1.1）。
 *
 * <p>缺陷形态（交付包 P8）：`HostLauncher` 产 {@code artifact mod=… gaps=… verdict=…}、
 * `LoaderMain` 产 {@code artifact mod=… gaps=… refused=… surface=… file=… attrib=…}——同一个前缀、
 * 不同的字段集、不同的消费方（`scripts/mod-matrix-judge.py` 与 `docs/acceptance/check-true-pass.py`）。
 * 按行解析的工具只能先猜「这是哪条路打的」，猜错就是把某一列读成另一列。
 *
 * <p>三条判据，缺一条这道闸门就是空的：
 * <ol>
 *   <li>每个前缀**恰好一个**产出点（多于一个 = 又分叉了）；</li>
 *   <li>不许有第三处写 {@code "artifact "}（新形态必须先改契约表，而不是再长一条同前缀的行）；</li>
 *   <li>消费脚本的正则认的是**新前缀**（只改产出点、不改消费者，等于把脚本静默变成「永远 0 件」）。</li>
 * </ol>
 *
 * <p>能红的读法：把 `HostLauncher` 那一行改回 {@code "artifact mod="} → 第一条与第二条同时红。
 */
class ArtifactLinePrefixTest {

    private static final Path MAIN = Path.of("src/main/java");
    private static final Path JUDGE = Path.of("scripts/mod-matrix-judge.py");

    @Test
    void eachPerArtifactPrefixHasExactlyOneProducer() throws IOException {
        assertEquals(
                List.of("src/main/java/dev/unimute/host/HostLauncher.java"),
                producers("artifact-summary mod="),
                "启动摘要面那一行只许有一个产出点");
        assertEquals(
                List.of("src/main/java/dev/unimute/host/LoaderMain.java"),
                producers("artifact mod="),
                "报告面那一行只许有一个产出点");
    }

    @Test
    void noThirdPerArtifactLineSharesTheBarePrefix() throws IOException {
        assertEquals(
                List.of("src/main/java/dev/unimute/host/LoaderMain.java"),
                producers("artifact "),
                "以「`artifact` 加一个空格」开头的逐件行只许报告面那一条；"
                        + "摘要面已经改成 `artifact-summary `，覆盖率工具改成 `xref-artifact `——"
                        + "再长一条同前缀的行，按行解析的人就又要猜「这是哪条路打的」");
        assertEquals(
                List.of("src/main/java/dev/unimute/preflight/host/XrefCoverageMain.java"),
                producers("xref-artifact "),
                "覆盖率工具那一条用自己的前缀，不许与上面两条共用");
    }

    @Test
    void theMatrixJudgeReadsTheNewSummaryPrefix() throws IOException {
        String regex = judgeArtifactLineRegex();

        assertTrue(regex.startsWith("^artifact-summary mod="),
                "判分脚本必须认启动摘要那条（`artifact-summary`），否则它永远匹配 0 件: " + regex);
        assertTrue(
                Pattern.compile(regex).matcher(
                                "artifact-summary mod=c2me gaps=3 verdict=PARTIALLY_EFFECTIVE")
                        .find(),
                "正则要真的能匹配启动摘要行: " + regex);
    }

    /**
     * 同一条正则还要**两种方言都编译得通**，且在真实摘要行上取到三个字段。
     *
     * <p>红过一次（ci run 51088096705）：`ARTIFACT_LINE_RE` 写成 `(?P&lt;name&gt;…)`——Python 的具名组方言，
     * Java 只认 `(?&lt;name&gt;…)`，于是这条用例在 `Pattern.compile` 上抛
     * {@code PatternSyntaxException: Unknown inline modifier near index 24}。**这不是笔误，是方言**：
     * 只改一侧永远有一侧红，所以两边都只能用具名组以外的写法（普通捕获组按次序取）。
     *
     * <p>判据分三层，缺一层这道闸门就只验了一半：
     * <ol>
     *   <li>不含任一家的具名组写法（{@code (?P<} 是 Python 的、{@code (?<x} 是 Java 的；Java 的还能用
     *       「Python 认不认」来反证——本仓读它的那一侧正是 Python）；</li>
     *   <li>Java 真的能 `Pattern.compile` 它（方言写错时红在这里）；</li>
     *   <li>在一条真实摘要行上命中，且第 1/2/3 组分别就是 mod / gaps / verdict——只验「能命中」
     *       不验取组，等于放过「组次序被调换」这一类静默错位。</li>
     * </ol>
     * Python 那一侧由 {@code scripts/tests/judge-artifact-regex-portable.sh} 验同一条字面量。
     */
    @Test
    void theJudgeRegexIsPortableAcrossTheTwoDialects() throws IOException {
        String regex = judgeArtifactLineRegex();

        assertFalse(
                regex.contains("(?P<"),
                "不许用 Python 的具名组方言 `(?P<…>`：Java 侧读它必红（这正是那次 CI 红的形态）: " + regex);
        assertFalse(
                Pattern.compile("\\(\\?<[A-Za-z]").matcher(regex).find(),
                "不许用 Java 的具名组方言 `(?<…>`：Python 侧读它必红。"
                        + "（`(?<=` / `(?<!` 是两种方言共有的 lookbehind，不受此限）: " + regex);

        Matcher hit = Pattern.compile(regex)
                .matcher("artifact-summary mod=c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar"
                        + " gaps=3 verdict=PARTIALLY_EFFECTIVE");
        assertTrue(hit.find(), "同一条正则必须能在真实摘要行上命中: " + regex);
        assertEquals("c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar", hit.group(1), "第 1 组是 mod 名");
        assertEquals("3", hit.group(2), "第 2 组是 gaps");
        assertEquals("PARTIALLY_EFFECTIVE", hit.group(3), "第 3 组是 verdict");
    }

    /** 判分脚本里 `ARTIFACT_LINE_RE` 的正则原文（两个方言各编译一次的**同一个**字面量）。 */
    private static String judgeArtifactLineRegex() throws IOException {
        String script = Files.readString(JUDGE, StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("ARTIFACT_LINE_RE\\s*=\\s*re\\.compile\\(r\"([^\"]+)\"")
                .matcher(script);
        assertTrue(matcher.find(), "判分脚本里找不到 ARTIFACT_LINE_RE（判据的对象变了，先确认它还在）");
        return matcher.group(1);
    }

    /**
     * 产出点路径的唯一写法：**相对仓库根**、分隔符一律 {@code /}。
     *
     * <p>此前是 {@code MAIN.relativize(file)}，于是扫出来的是 {@code dev/unimute/host/HostLauncher.java}，
     * 少了 {@code src/main/java/} 前缀，而期望值写的是相对仓库根的全路径——一条「扫描侧与期望值口径不同」
     * 的假红（ci run 51088096705）。**期望值不改**（它写的那个口径才是可复核的：任何人都能拿它去
     * `rg` 一次），改的是扫描侧。
     *
     * <p>不按平台分支：{@code \} 与 {@code /} 都归一成 {@code /}。Windows 与 Linux 必须给出同一个字符串，
     * 否则同一条判据在 runner 上绿、在设备上红，而两次报的「产出点」看起来都是对的。
     */
    static String producePath(Path file) {
        return file.toString().replace('\\', '/');
    }

    /** 两种分隔符都归一化成 `/`（这条钉住上面那个口径本身，而不是钉某台机器的结果）。 */
    @Test
    void producerPathsAreRepositoryRelativeAndUseForwardSlashes() {
        String expected = "src/main/java/dev/unimute/host/HostLauncher.java";
        assertEquals(
                expected,
                producePath(Path.of("src/main/java/dev/unimute/host/HostLauncher.java")),
                "正斜杠原样保留，且必须是相对仓库根的路径（带 src/main/java/ 前缀）");
        assertEquals(
                expected,
                producePath(Path.of("src\\main\\java\\dev\\unimute\\host\\HostLauncher.java")),
                "Windows 形态的反斜杠必须归一成 `/`，否则同一棵树在两台机器上会给出两个不同的字符串");
    }

    /**
     * 哪些文件把「{@code 前缀 + 空格}」当作**一行输出**的第一个 token 打出去。
     *
     * <p>只认 {@code println(} 与 {@code accept(} 两种出口：同一个词在消息文案里出现（例如
     * {@code "artifact 字段不是 sha256"}）不是逐件行，把它算进来会让这条判据从「守前缀」变成「守字符串」。
     */
    private static List<String> producers(String prefix) throws IOException {
        String literal = prefix.replace("\\", "\\\\");
        Pattern emitted = Pattern.compile("(println|accept)\\(\"" + literal);
        List<String> found = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(MAIN)) {
            for (Path file : walk.filter(path -> path.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (emitted.matcher(text).find()) {
                    found.add(producePath(file));
                }
            }
        }
        found.sort(String::compareTo);
        return found;
    }
}
