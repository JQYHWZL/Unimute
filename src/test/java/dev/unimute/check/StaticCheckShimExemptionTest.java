package dev.unimute.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 钉住 SC003 的**垫片范围豁免**判据（此前仓库里没有任何用例覆盖它，只有实现）。
 *
 * <p>这条豁免的规则（{@code RuleScanner#shimExempt}）：上游包名前缀目录（{@code net/fabricmc/}、
 * {@code net/minecraftforge/} 等）下的类，若 javadoc 里有一行 {@code upstream:} 写明对标版本，
 * 则「null 守卫直接返回」不再是静默降级——因为**上游的契约就是返回 null / false**，改成抛异常会改变模组看到的行为。
 * 产品代码（{@code dev/unimute/}）永远不享受这条。
 *
 * <h2>为什么要三条（两正一反）</h2>
 *
 * <p>只做正向（有 {@code upstream:} 就放行）会得到一个永远为真的判据：只要有人写一行注释，闸门就对这一类形态失效。
 * 所以这里同时钉住两个反方向——**没有凭据必须照旧报**、**凭据在非垫片目录不生效**。
 */
class StaticCheckShimExemptionTest {

    private static final String SHIM_BODY = """
            package net.fabricmc.demo;

            %s
            public class ShimSample {

                public String nullGuardReturnNull(String input) {
                    if (input == null) {
                        return null;
                    }
                    return input.trim();
                }
            }
            """;

    private static final String UPSTREAM_LINE =
            " * upstream: fabric-loader 0.15.11 net/fabricmc/demo/ShimSample.java（上游原样：取不到即返回 null）";

    @Test
    void shimFileWithUpstreamLineIsExemptFromTheNullGuardRule(@TempDir Path directory) throws IOException {
        Path file = write(directory, "net/fabricmc/demo/ShimSample.java",
                SHIM_BODY.formatted("/**\n" + UPSTREAM_LINE + "\n */"));

        List<Finding> findings = StaticCheckRunner.check(List.of(file));

        assertEquals(List.of(), findings,
                () -> "垫片目录 + upstream: 行必须豁免 SC003（上游返回 null 就是契约），实际: " + findings);
    }

    @Test
    void shimFileWithoutUpstreamLineIsStillReported(@TempDir Path directory) throws IOException {
        Path file = write(directory, "net/fabricmc/demo/ShimSample.java",
                SHIM_BODY.formatted("/** 没有 upstream: 行——按判据这不是「我们看过上游」，是「没看就返回」。 */"));

        List<Finding> findings = StaticCheckRunner.check(List.of(file));

        Optional<Finding> sc003 = findings.stream().filter(finding -> finding.rule() == RuleId.SC003).findFirst();
        assertTrue(sc003.isPresent(),
                () -> "垫片目录但缺 upstream: 行时必须照旧报 SC003，实际: " + findings);
    }

    @Test
    void upstreamLineDoesNotExemptProductCode(@TempDir Path directory) throws IOException {
        String body = """
                package dev.unimute.demo;

                %s
                public class ProductSample {

                    public String nullGuardReturnNull(String input) {
                        if (input == null) {
                            return null;
                        }
                        return input.trim();
                    }
                }
                """;
        Path file = write(directory, "dev/unimute/demo/ProductSample.java",
                body.formatted("/**\n * upstream: fabric-loader 0.15.11（产品代码不享受这条豁免）\n */"));

        List<Finding> findings = StaticCheckRunner.check(List.of(file));

        assertTrue(findings.stream().anyMatch(finding -> finding.rule() == RuleId.SC003),
                () -> "dev/unimute/** 不享受垫片豁免，写了 upstream: 也要报 SC003，实际: " + findings);
    }

    private static Path write(Path directory, String relative, String content) throws IOException {
        Path file = directory.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }
}
