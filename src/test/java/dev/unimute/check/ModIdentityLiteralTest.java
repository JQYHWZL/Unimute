package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * SC011 的可执行证据：产品匹配路径里的模组身份字面量红、带来源指纹的数据表绿。
 *
 * <p>四种形态各一条样本：①匹配位置上的身份字面量（Set 名单 / equals / switch case）；
 * ②{@code @ExplicitAbstain} <b>不能</b>让它沉默（「不许开第二条豁免通道」）；
 * ③数据表条目缺指纹（sha256 或证据）红；④表条目之外再按名字判红。
 *
 * <p>反例必须放在与真表<b>同相对路径</b>下（{@code …/dev/unimute/plan/ModIdentityBranch.java}），
 * 因为放行条件是路径而不是文件内容——换了路径的样本验不到真正生效的那条判据。
 */
class ModIdentityLiteralTest {

    private static final Path FIXTURES = Path.of("src/test/resources/staticcheck/sc011");
    private static final Pattern MARKER = Pattern.compile("// expect: (SC0[0-9]{2})");

    @Test
    void identityLiteralInAMatchPositionIsReported() throws IOException {
        Path fixture = FIXTURES.resolve("violating/IdentityBranchViolation.java");
        List<Finding> findings = StaticCheckRunner.check(List.of(fixture));

        assertEquals(expectedMarkers(fixture), markersOf(findings), "命中行必须与样本标记逐条一致: " + findings);
        assertTrue(findings.stream().allMatch(finding -> finding.rule() == RuleId.SC011),
                "SC011 的样本只许命中 SC011: " + findings);
        assertEquals(4, findings.size(), () -> "Set 名单两条 + equals 一条 + switch case 一条: " + findings);
    }

    @Test
    void abstainAnnotationDoesNotSilenceIt() throws IOException {
        Path fixture = FIXTURES.resolve("abstain/AbstainedIdentityBranch.java");
        List<Finding> findings = StaticCheckRunner.check(List.of(fixture));

        assertEquals(expectedMarkers(fixture), markersOf(findings), "弃权注解不得让身份字面量放行: " + findings);
        assertEquals(1, findings.size(), () -> "重复的豁免通道会让人以为身份分支有了新写法: " + findings);
    }

    @Test
    void fingerprintedTableEntryIsAccepted() throws IOException {
        Path fixture = tableFixture("table");
        assertEquals(List.of(), StaticCheckRunner.check(List.of(fixture)),
                "带指纹的数据表条目是唯一合法形态，必须放行: " + fixture);
    }

    @Test
    void tableEntryWithoutFingerprintIsReported() throws IOException {
        Path fixture = tableFixture("table-bad");
        List<Finding> findings = StaticCheckRunner.check(List.of(fixture));

        assertEquals(expectedMarkers(fixture), markersOf(findings),
                "缺指纹的条目与表外引用都要红: " + findings);
        assertEquals(3, findings.size(), () -> "两个缺指纹条目 + 一处表外引用: " + findings);
        assertTrue(findings.stream().anyMatch(finding -> finding.message().contains("sha256")),
                "缺 sha256 必须在消息里点出来: " + findings);
    }

    @Test
    void vocabularyIsTheCorpusAndNotAnEmptyList() {
        assertTrue(Files.isRegularFile(Path.of("rules/mod-identity.tsv")),
                "SC011 的判据词表必须是仓库里的文件（空词表会让规则永远不命中）");
        assertTrue(dev.unimute.plan.ModIdentityBranch.size() >= 5,
                "渲染管线的已知名单至少要有语料里的那五条登记");
    }

    /**
     * 反例样本要落在与真表同形的相对路径上。`StaticCheckRunner` 的显示名在文件位于工作目录内时
     * 是相对路径，所以这里从仓库根取相对名，规则才看得到 `src/main/java/dev/unimute/plan/ModIdentityBranch.java`。
     */
    private static Path tableFixture(String directory) {
        return FIXTURES.resolve(directory).resolve(
                "src/main/java/dev/unimute/plan/ModIdentityBranch.java");
    }

    private static Set<String> markersOf(List<Finding> findings) {
        return findings.stream()
                .map(finding -> finding.rule().name() + "@" + finding.line())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<String> expectedMarkers(Path fixture) throws IOException {
        Set<String> expected = new LinkedHashSet<>();
        List<String> lines;
        try (Stream<String> stream = Files.lines(fixture, StandardCharsets.UTF_8)) {
            lines = stream.toList();
        }
        for (int index = 0; index < lines.size(); index++) {
            Matcher matcher = MARKER.matcher(lines.get(index));
            if (matcher.find()) {
                expected.add(matcher.group(1) + "@" + (index + 1));
            }
        }
        assertTrue(!expected.isEmpty(), "样本里必须有命中标记，否则这个测试等于没检查");
        return expected;
    }
}
