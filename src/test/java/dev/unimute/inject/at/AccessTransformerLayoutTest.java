package dev.unimute.inject.at;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT 的输入布局只有一处（{@link AccessTransformerLayout}），两套引擎都从它读。
 *
 * <h2>此前</h2>
 *
 * <p>{@code inject.at.AccessTransformerEngine} 与 {@code host.AccessTransformers} 各写一份
 * {@code CONFIG}/{@code BUNDLED_INDEX}/{@code BUNDLED_DIR}/{@code NESTED_PREFIX}/{@code JAR_SUFFIX}，
 * 值逐字相同、注释各一套。两处描述的是同一件外部事实，所以只该有一处定义：任一处单独变一下，
 * 症状是「同一个模组在两套引擎里看到不同的规则集」，而两边日志都正常。
 *
 * <p>为什么读源码判：这两个类的静态常量是编译期内联的，行为测试看不出「值相同但来源不同」，
 * 而这正是要防的形态（下次改动只改一处）。
 */
class AccessTransformerLayoutTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().normalize();

    @Test
    void layoutValuesAreTheUpstreamOnes() {
        assertEquals("META-INF/accesstransformer.cfg", AccessTransformerLayout.CONFIG);
        assertEquals("dev/unimute/host/at/index.txt", AccessTransformerLayout.BUNDLED_INDEX);
        assertEquals("dev/unimute/host/at/", AccessTransformerLayout.BUNDLED_DIR);
        assertEquals("META-INF/jarjar/", AccessTransformerLayout.NESTED_PREFIX);
        assertEquals(".jar", AccessTransformerLayout.JAR_SUFFIX);
    }

    @Test
    void neitherEngineKeepsItsOwnCopy() throws IOException {
        for (String relative : List.of(
                "src/main/java/dev/unimute/inject/at/AccessTransformerEngine.java",
                "src/main/java/dev/unimute/host/AccessTransformers.java")) {
            Path file = ROOT.resolve(relative);
            assertTrue(Files.isRegularFile(file), "找不到 " + relative);
            StringBuilder code = new StringBuilder();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    continue;
                }
                code.append(line).append('\n');
            }
            String text = code.toString();
            assertFalse(text.contains("\"META-INF/accesstransformer.cfg\""),
                    relative + " 里还留着自己那份 AT 配置路径");
            assertFalse(text.contains("\"dev/unimute/host/at/index.txt\""),
                    relative + " 里还留着自己那份 widening 清单路径");
            assertTrue(text.contains("AccessTransformerLayout"), relative + " 必须从唯一处取布局");
        }
    }
}
