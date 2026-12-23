package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.paths.RepositoryRoot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 「以后谁再在代码里写 {@code class_NNNN} / {@code method_NNNN} 就当场红」这条闸门。
 *
 * <h2>为什么判据要剥注释</h2>
 *
 * <p>锚点的来历几乎都写在注释里（「注入 {@code method_5773} 的 HEAD」），那些是**证据与出处**，
 * 不是判据：把注释一起算进去，闸门只会逼人删掉最有价值的那些行。所以判据是
 * 「去掉注释之后，代码（含字符串字面量）里还剩多少个中转名」——硬编码正好住在字符串里。
 *
 * <h2>两档覆盖，各自说明白</h2>
 *
 * <ol>
 *   <li>{@link #ANCHOR_FACE}：锚点与派发这一面的五个文件，**零容忍**。它们是「名字来源」的地方，
 *       中转名在这里出现就说明又有一次换版本会静默过期。</li>
 *   <li>{@code src/main/java/dev/unimute/host/**} 的其余文件：**棘轮**。基线记着每个文件现有的处数
 *       （{@value #BASELINE}），任何文件变多、或者冒出一个基线里没有的文件带着中转名，都当场红。
 *       只许减不许增——把注入面整体搬去查表是下一批的活，这条棘轮保证这一批不会被后来者一点点还回去。</li>
 * </ol>
 *
 * <h2>判据自己也要能红</h2>
 *
 * <p>{@link #aHardcodedLiteralInCodeIsCaught()} 证明「代码里的字面量会被抓到」，
 * {@link #aCommentOnlyMentionIsNotALiteral()} 证明「注释里的同一串不会被误抓」。
 * 一条只会通过的判据等于没有判据。
 */
class HostIntermediaryLiteralGateTest {

    /** 中转名的书写形态：{@code class_} 或 {@code method_} + 数字。 */
    private static final Pattern LITERAL = Pattern.compile("class_[0-9]+|method_[0-9]+");

    /** 事件与派发面：零容忍。 */
    private static final List<String> ANCHOR_FACE = List.of(
            "GameAnchors.java",
            "GameEventAnchors.java",
            "DispatchSites.java",
            "EntityMetrics.java",
            "PostedForgeEvents.java");

    private static final String HOST_ROOT = "src/main/java/dev/unimute/host";

    /** 棘轮基线：{@code <仓内相对路径>\t<现有处数>}，只许变少。 */
    private static final String BASELINE = "src/test/resources/host/intermediary-literal-baseline.tsv";

    @Test
    void theAnchorFaceCarriesNoIntermediaryLiteralInCode() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (String name : ANCHOR_FACE) {
            Path file = root().resolve(HOST_ROOT).resolve(name);
            assertTrue(Files.isRegularFile(file), "闸门覆盖的文件不在：" + file
                    + "——文件被改名或移走时，这条闸门必须跟着改，不许静默缩小覆盖范围");
            for (String hit : literals(read(file))) {
                offenders.add(name + "：" + hit);
            }
        }
        assertTrue(offenders.isEmpty(), "锚点与派发面里还有硬编码中转名（应改成 GameAnchors 的键 + 按版本解析）：\n"
                + String.join("\n", offenders));
    }

    @Test
    void aHardcodedLiteralInCodeIsCaught() {
        // 反面：注解里的字符串就是「硬编码住在字面量里」的典型形态，必须被抓到。
        assertEquals(2, literals("@Mixin(targets = \"net.minecraft.class_309\")\n"
                + "@Inject(method = \"method_1466(JIIII)V\")\nvoid handler() {}\n").size(),
                "字符串里的中转名没有被抓到——这条闸门没有真的看代码");
    }

    @Test
    void aCommentOnlyMentionIsNotALiteral() throws IOException {
        // 正面一（合成）：行注释与块注释里的中转名都不算。
        assertTrue(literals("// 输入：class_309#method_1466 的 HEAD\n"
                + "/* 旧的锚点 class_1309#method_5773 */\nint value = 1;\n").isEmpty(),
                "注释里的中转名被当成了硬编码——那会逼人删掉最有价值的出处注释");
        // 正面二（真文件）：CompileView 的四处提到全在注释里，剥完必须一处不剩。
        Path compileView = root().resolve(HOST_ROOT).resolve("CompileView.java");
        assertTrue(Files.isRegularFile(compileView), "闸门的正例文件不在：" + compileView);
        String raw = read(compileView);
        assertTrue(LITERAL.matcher(raw).find(), "正例的前提变了：CompileView.java 里已经一处都不提中转名了，"
                + "请换一个仍靠注释引用中转名的文件，或者删掉这条正例");
        assertTrue(literals(raw).isEmpty(), "CompileView.java 的中转名只出现在注释里，剥完却仍有残留："
                + literals(raw));
    }

    @Test
    void noHostFileGainsANewIntermediaryLiteral() throws IOException {
        Map<String, Integer> baseline = baseline();
        Map<String, Integer> current = currentCounts();
        List<String> problems = new ArrayList<>();
        baseline.forEach((file, count) -> {
            Integer now = current.get(file);
            if (now == null) {
                problems.add(file + "：基线登记过它，现在文件不在——迁移完成请把这一行从基线删掉，"
                        + "基线不许停留在已经不存在的文件上");
            } else if (now > count) {
                problems.add(file + "：" + count + " → " + now + " 处（新增了硬编码中转名）");
            }
        });
        current.forEach((file, count) -> {
            if (count > 0 && !baseline.containsKey(file)) {
                problems.add(file + "：基线里没有这个文件，它带着 " + count + " 处硬编码中转名");
            }
        });
        assertTrue(problems.isEmpty(), "host/** 里出现了新的硬编码中转名（该改成 GameAnchors 的键，"
                + "或者按版本从符号表解析）：\n" + String.join("\n", problems));
    }

    // ------------------------------------------------------------------ 判据本体

    /**
     * 剥注释之后剩下的中转名（行注释、块注释、字符串里的转义都要正确跳过）。
     *
     * <p>注释**不**参与判据，字符串**参与**——硬编码正好住在字符串里。
     */
    static List<String> literals(String source) {
        String code = withoutComments(source);
        List<String> hits = new ArrayList<>();
        Matcher matcher = LITERAL.matcher(code);
        while (matcher.find()) {
            hits.add(code.substring(matcher.start(), matcher.end()));
        }
        return hits;
    }

    /**
     * 剥掉注释、原样保留字符串的那份源码：判据只看它。
     *
     * <p>写成状态机而不是几条正则：正则处理不了「字符串里的 {@code //}」与「注释里的引号」，
     * 而那两种恰好会把判据带偏——它会把注释当代码（误红），或者把代码当字符串（漏红）。
     */
    static String withoutComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int index = 0;
        int length = source.length();
        while (index < length) {
            char current = source.charAt(index);
            if (current == '/' && index + 1 < length && source.charAt(index + 1) == '/') {
                while (index < length && source.charAt(index) != '\n') {
                    index++;
                }
            } else if (current == '/' && index + 1 < length && source.charAt(index + 1) == '*') {
                index += 2;
                while (index + 1 < length && !(source.charAt(index) == '*' && source.charAt(index + 1) == '/')) {
                    index++;
                }
                index += 2;
            } else if (current == '"' && index + 2 < length
                    && source.charAt(index + 1) == '"' && source.charAt(index + 2) == '"') {
                // 文本块：整块（含中间的行）都不是注释，但也不许把它当成若干空字符串——
                // 那样跳引号会错位，后面的代码可能被当成字符串。整块原样抄进结果，判据照样看得见里面的字面量。
                int end = source.indexOf("\"\"\"", index + 3);
                int stop = end < 0 ? length : end + 3;
                out.append(source, index, stop);
                index = stop;
            } else if (current == '"' || current == '\'') {
                int stop = quotedEnd(source, index, current);
                out.append(source, index, stop);
                index = stop;
            } else {
                out.append(current);
                index++;
            }
        }
        return out.toString();
    }

    /** 一个引号串的结束位置（含收尾引号）；没有收尾就吃到文件末。 */
    private static int quotedEnd(String source, int start, char quote) {
        int index = start + 1;
        while (index < source.length()) {
            char current = source.charAt(index);
            if (current == '\\') {
                index += 2;
                continue;
            }
            index++;
            if (current == quote) {
                return index;
            }
        }
        return source.length();
    }

    private static Path root() {
        return RepositoryRoot.find(RepositoryRoot.CONTRACT_MARKER)
                .map(RepositoryRoot.Found::root)
                .orElseThrow(() -> new AssertionError("找不到仓库根：" + RepositoryRoot.tried(
                        RepositoryRoot.CONTRACT_MARKER) + "——这条闸门要求从树上读源码，不许在找不到根时静默通过"));
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static Map<String, Integer> baseline() throws IOException {
        Path file = root().resolve(BASELINE);
        assertTrue(Files.isRegularFile(file), "棘轮基线不在：" + file
                + "——没有基线时这条闸门不能「全过」，那等于给自己发了张免检证");
        Map<String, Integer> counts = new TreeMap<>();
        for (String line : read(file).split("\n", -1)) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] parts = trimmed.split("\t", -1);
            if (parts.length != 2) {
                throw new AssertionError("基线每行必须是「路径<TAB>处数」：" + trimmed);
            }
            counts.put(parts[0], Integer.parseInt(parts[1].strip()));
        }
        assertFalse(counts.isEmpty(), "基线是空的：" + file);
        return counts;
    }

    private static Map<String, Integer> currentCounts() throws IOException {
        Map<String, Integer> counts = new TreeMap<>();
        Path root = root();
        Path hostRoot = root.resolve(HOST_ROOT);
        assertTrue(Files.isDirectory(hostRoot), "host 源目录不在：" + hostRoot);
        try (Stream<Path> files = Files.walk(hostRoot)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                int hits = literals(read(file)).size();
                if (hits > 0) {
                    counts.put(root.relativize(file).toString().replace('\\', '/'), hits);
                }
            }
        }
        return counts;
    }
}
