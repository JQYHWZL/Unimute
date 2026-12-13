package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * `declared` 的分母只算**我们要并的那一件 artifact**：平台适用且不是分类器变体。
 *
 * <p>实测（run 49082730654）：vanilla 1.20.1 `libraries[]` 88 条，`-natives` 42 条；旧口径把后者的坐标按 maven
 * 布局拼成 `…-natives-windows.jar` 再计入 `declared`，于是 `coverage=HOST_INCOMPLETE declared=86 resolved=64
 * missing=22`——「这一版不需要它」被写成了「我们缺件」。
 *
 * <p>三条边界：①分类器变体（无 artifact 段、四列坐标）不计；②三列坐标（Forge/PCL 那种没有 downloads 段的）
 * 照旧计；③有 artifact 段的一律计（哪怕拼写带分类器，声明了 artifact 就是我们的目标）。
 */
class LibraryMergeableArtifactTest {

    @Test
    void aNativesClassifierVariantIsNotCountedInTheDenominator() throws Exception {
        assertFalse(
                LibraryApplicability.isMergeableArtifact(json(
                        """
                        {"name":"org.lwjgl:lwjgl:3.3.1:natives-windows",
                         "rules":[{"action":"allow","os":{"name":"windows"}}]}
                        """)),
                "分类器变体（natives）不是我们要并的 artifact：计进 declared 会让 coverage 永远 INCOMPLETE");
    }

    @Test
    void aThreePartCoordinateWithoutDownloadsStillCounts() throws Exception {
        assertTrue(
                LibraryApplicability.isMergeableArtifact(
                        json("{\"name\":\"com.example:lib:1.0\"}")),
                "Forge/PCL 那种不带 downloads 段的三列坐标，就是主 artifact，照旧计入");
    }

    @Test
    void aDeclaredArtifactCountsEvenWithAClassifierInItsName() throws Exception {
        assertTrue(
                LibraryApplicability.isMergeableArtifact(json(
                        """
                        {"name":"com.example:lib:1.0:natives-windows",
                         "downloads":{"artifact":{"path":"com/example/lib/1.0/lib-1.0-natives-windows.jar"}}}
                        """)),
                "只要它自报了 artifact 路径，那就是我们的目标（判据看声明，不看名字猜）");
    }

    @Test
    void aRuleThatExcludesThisPlatformStillWins() throws Exception {
        // 平台名必须**动态**取：写死 linux 会让这条用例在 Linux CI 上反过来（实测就红在那里）。
        String other = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
                ? "linux"
                : "windows";
        assertFalse(
                LibraryApplicability.isMergeableArtifact(json(
                        "{\"name\":\"com.example:lib:1.0\","
                                + "\"rules\":[{\"action\":\"allow\",\"os\":{\"name\":\"" + other + "\"}}]}")),
                "平台规则不适用时一律不计——那是「这一版不需要它」，不是「我们缺件」");
    }

    private static com.fasterxml.jackson.databind.JsonNode json(String text) throws Exception {
        return new ObjectMapper().readTree(text);
    }
}
