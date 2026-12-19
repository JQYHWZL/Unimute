package dev.unimute.inject.at;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 随加载器发布的 AT 清单按版本选组：只加载当前版本那一组，选不到时**带码**、不静默少加载。
 *
 * <p>为什么必须有版本键：清单以前是扁平的，第二份 cfg 一落仓，两个版本的 widening 会每次启动一起加载，
 * 1.20.1 的规则去打 1.21.1 的表（实测形态：47.4.28 的 457 条在 1.21.1 上产 282 条
 * {@code ACCESS_TRANSFORMER_TARGET_ABSENT}）。
 */
class AccessTransformerBundledSelectionTest {

    private static final String INDEX = """
            # 一行一组：版本键 文件名
            1.20.1-forge-47.4.28 forge-47.4.28.cfg
            1.21.1-forge-57.0.1 forge-57.0.1.cfg
            """;

    @Test
    void onlyTheSelectedVersionGroupIsLoaded() {
        AccessTransformerEngine.BundledSelection selection =
                AccessTransformerEngine.selectBundledFiles(INDEX, "1.20.1-forge-47.4.28");

        assertEquals(
                List.of("forge-47.4.28.cfg"),
                selection.files(),
                "选 1.20.1 时另一版本的 cfg 一条都不许进来——两份一起加载会让 1.20.1 的规则去打 1.21.1 的表");
        assertTrue(selection.problems().isEmpty(), "清单形态正确时不该有缺口：" + selection.problems());
    }

    @Test
    void theOtherVersionIsNotSelected() {
        AccessTransformerEngine.BundledSelection selection =
                AccessTransformerEngine.selectBundledFiles(INDEX, "1.21.1-forge-57.0.1");

        assertEquals(List.of("forge-57.0.1.cfg"), selection.files());
        assertFalse(
                selection.files().contains("forge-47.4.28.cfg"),
                "反向也要成立：只验一个方向等于另一个方向没验");
    }

    @Test
    void aMissingGroupIsReportedWithTheKeyAndWhatIsAvailable() {
        AccessTransformerEngine.BundledSelection selection =
                AccessTransformerEngine.selectBundledFiles(INDEX, "1.19.2-forge-43.2.0");

        assertTrue(selection.files().isEmpty(), "没有这个版本那一组就是不加载，不许退回「全部加载」");
        assertEquals(1, selection.problems().size(), "必须带出一条缺口，否则就是静默少加载");
        String problem = selection.problems().get(0);
        assertTrue(problem.contains("reason=group-absent"), "两处缺口复用同一个码，可辨识性只能靠 detail：" + problem);
        assertTrue(problem.contains("versionKey=1.19.2-forge-43.2.0"), "缺口要报出请求的键：" + problem);
        assertTrue(problem.contains("1.20.1-forge-47.4.28"), "还要说出清单里有什么，否则读者没法修：" + problem);
    }

    @Test
    void aFlatEntryWithoutVersionKeyIsReportedAndNotLoaded() {
        String flat = """
                # 旧扁平清单
                forge-47.4.28.cfg
                """;

        AccessTransformerEngine.BundledSelection selection =
                AccessTransformerEngine.selectBundledFiles(flat, "1.20.1-forge-47.4.28");

        assertTrue(selection.files().isEmpty(), "没有版本键的条目不知道属于哪个版本，不许当成「适用于全部」");
        assertTrue(
                selection.problems().stream().anyMatch(text -> text.contains("forge-47.4.28.cfg")),
                "那条文件名要出现在缺口里，否则看不出是哪一行：" + selection.problems());
        assertTrue(
                selection.problems().stream().anyMatch(text -> text.contains("reason=flat-entry")),
                "扁平条目要能与「版本组没配」分开（同一个码，靠 detail 区分）：" + selection.problems());
        assertTrue(
                selection.problems().stream().anyMatch(text -> text.contains("reason=group-absent")),
                "同时要报「本版本那一组不存在」：" + selection.problems());
    }
}
