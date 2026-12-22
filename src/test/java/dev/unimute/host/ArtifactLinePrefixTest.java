package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        String script = Files.readString(JUDGE, StandardCharsets.UTF_8);
        Pattern pattern = Pattern.compile("ARTIFACT_LINE_RE\\s*=\\s*re\\.compile\\(r\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(script);
        assertTrue(matcher.find(), "判分脚本里找不到 ARTIFACT_LINE_RE（判据的对象变了，先确认它还在）");
        String regex = matcher.group(1);

        assertTrue(regex.startsWith("^artifact-summary mod="),
                "判分脚本必须认启动摘要那条（`artifact-summary`），否则它永远匹配 0 件: " + regex);
        assertTrue(
                Pattern.compile(regex).matcher(
                                "artifact-summary mod=c2me gaps=3 verdict=PARTIALLY_EFFECTIVE")
                        .find(),
                "正则要真的能匹配启动摘要行: " + regex);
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
                    found.add(MAIN.relativize(file).toString().replace('\\', '/'));
                }
            }
        }
        found.sort(String::compareTo);
        return found;
    }
}
