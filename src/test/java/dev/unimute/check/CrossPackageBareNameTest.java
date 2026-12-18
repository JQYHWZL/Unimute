package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * SC010 的可执行证据：跨包裸名要红并点名两处，写 import / 全限定名都不许红。
 *
 * <p>三向都要，因为这条规则的误报面比漏报面更贵：`MappingProfile` 那四处全限定引用是**合法**写法，
 * 一旦被这条规则判红，人就会去改那种写法（或者干脆关掉闸门），而真正要拦的「同包类遮蔽 import」反而没人管了。
 *
 * <p>索引必须一次喂进多个编译单元才成立：单看一个文件看不出「这个名字在别的包里也有一个 public 类」。
 */
class CrossPackageBareNameTest {

    private static final Path ROOT = Path.of("src/test/resources/staticcheck/sc010");

    private static List<Finding> scanAll() throws IOException {
        return StaticCheckRunner.check(List.of(
                ROOT.resolve("other/PublicType.java"),
                ROOT.resolve("violating/BareUse.java"),
                ROOT.resolve("clean/ImportedUse.java"),
                ROOT.resolve("clean/QualifiedUse.java")));
    }

    @Test
    void bareCrossPackageNameIsReportedWithBothPlaces() throws IOException {
        List<Finding> sc010 = scanAll().stream()
                .filter(finding -> finding.rule() == RuleId.SC010)
                .toList();

        assertEquals(1, sc010.size(), () -> "只该有 BareUse 那一条：" + sc010);
        Finding finding = sc010.get(0);
        assertTrue(finding.file().endsWith("BareUse.java"), "命中的是裸名那一处：" + finding.file());
        assertTrue(finding.message().contains("本包裸名引用了另一个包的类：PublicType"), finding.message());
        assertTrue(finding.message().contains("使用处"), "要有使用处：" + finding.message());
        assertTrue(
                finding.message().contains("声明处 staticcheck.sc010.other.PublicType"),
                "要有声明处全名：" + finding.message());
        assertTrue(
                finding.message().contains("import staticcheck.sc010.other.PublicType;"),
                "要给出正确写法：" + finding.message());
        assertTrue(finding.message().contains("location: class PublicType"), "要说明 javac 只会说 location：" + finding.message());
    }

    @Test
    void importAndFullyQualifiedNameAreNeverReported() throws IOException {
        List<Finding> clean = scanAll().stream()
                .filter(finding -> finding.file().contains("/clean/"))
                .toList();

        assertEquals(List.of(), clean, () -> "import 与全限定名都是合法写法，不许报：" + clean);
    }
}
