package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * SC010 的可执行证据：<b>本包存在同名类型且本文件确实 import 了另一个包的同名类型</b>才判红；其余一律不红。
 *
 * <p>为什么判据收窄到「本包也有同名类型」：第一版把「另一个包里有同名 public 类」本身当成红，
 * 于是在垫片包上炸出一片噪音（{@code ILaunchPluginService} 里那些裸 {@code Phase} 是**上游自己的**嵌套类型，
 * 与 {@code dev.unimute.host.Phase} 无关）。误报会把规则变成噪音源，而噪音源的结局是被关掉——
 * 那比没有这条规则更糟。三条不判的形态各有一条正向用例，缺一条就是单向偏置。
 */
class CrossPackageBareNameTest {

    private static final Path ROOT = Path.of("src/test/resources/staticcheck/sc010");

    private static List<Finding> scanAll() throws IOException {
        return StaticCheckRunner.check(List.of(
                ROOT.resolve("other/PublicType.java"),
                ROOT.resolve("violating/PublicType.java"),
                ROOT.resolve("violating/BareUse.java"),
                ROOT.resolve("violating/SelfOnly.java"),
                ROOT.resolve("clean/ImportedUse.java"),
                ROOT.resolve("clean/QualifiedUse.java"),
                ROOT.resolve("net/minecraftforge/sc010/ShimBare.java")));
    }

    @Test
    void bareNameWithASameNamedTypeInTheSamePackageIsReported() throws IOException {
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
    void importFullyQualifiedNameAndShimPackagesAreNeverReported() throws IOException {
        List<Finding> quiet = scanAll().stream()
                .filter(finding -> finding.rule() == RuleId.SC010)
                .filter(finding -> !finding.file().endsWith("BareUse.java"))
                .toList();

        assertEquals(List.of(), quiet, () -> "import / 全限定名 / 垫片包都是合法写法，不许报：" + quiet);
    }

    @Test
    void aPackageWithoutItsOwnSameNamedTypeIsNeverReported() throws IOException {
        // clean/ 下两个文件所在的包没有同名类型：裸名与 import 都不该被判。
        List<Finding> clean = scanAll().stream()
                .filter(finding -> finding.file().contains("/clean/"))
                .toList();

        assertEquals(List.of(), clean, () -> "本包无同名类型时没有遮蔽风险，不许报：" + clean);
    }
}
