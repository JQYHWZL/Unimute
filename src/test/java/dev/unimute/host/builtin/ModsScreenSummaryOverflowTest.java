package dev.unimute.host.builtin;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.failure.LoadReport;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 摘要视图（{@code selected == -1}）时，溢出报告不许去取「选中的那一行」（逻辑审计 D-01）。
 *
 * <p>缺陷形态：{@code ModsScreen#reportDetailOverflow} 用 {@code rows.get(Math.min(selected, rows.size()-1))}，
 * 而摘要视图里 {@code selected == -1}，{@code Math.min(-1, size-1)} 仍是 {@code -1} → {@code rows.get(-1)}
 * 抛 {@link IndexOutOfBoundsException}。这个方法在**每帧渲染回调**里，等于每帧一次异常，模组列表屏打不开。
 * 同文件另两处取行（{@code :1114}、{@code :1186}）都在前面挡了 {@code selected < 0}，只有这一处漏了。
 *
 * <p>能红的读法：把守卫里的 {@code || selected < 0} 去掉，
 * {@link #summaryViewWithMoreRowsThanOneScreenDoesNotTouchTheSelectedRow()} 立刻抛越界。
 */
class ModsScreenSummaryOverflowTest {

    /** 三个制品、一屏一行（{@code visibleRows} 默认 1）→ 必然进入溢出分支。 */
    private static final List<LoadOutcomeModel.Row> THREE_ROWS = List.of(
            row("a.jar", "alpha"), row("b.jar", "beta"), row("c.jar", "gamma"));

    @Test
    void summaryViewWithMoreRowsThanOneScreenDoesNotTouchTheSelectedRow() throws Exception {
        setSelected(-1);

        assertDoesNotThrow(
                () -> overflow(THREE_ROWS, 40, 10),
                "摘要视图（selected=-1）没有选中行：越界异常会每帧一次，屏直接打不开");
    }

    @Test
    void aRealSelectionStillReachesTheOverflowReport() throws Exception {
        setSelected(1);
        reported().clear();

        overflow(THREE_ROWS, 40, 10);

        // 反例一侧：守卫加上之后，真正的选中行仍要走这条分支（不许把整条路一起关掉）。
        assertEquals(1, reported().size(), "选中一行且有溢出时必须照旧记一条溢出报告");
    }

    /** 溢出报告的「每 (制品,行数,一屏行数) 只打一次」记账集合：只用来看这条分支有没有走到。 */
    @SuppressWarnings("unchecked")
    private static java.util.Set<String> reported() throws Exception {
        Field field = ModsScreen.class.getDeclaredField("reportedOverflow");
        field.setAccessible(true);
        return (java.util.Set<String>) field.get(null);
    }

    private static LoadOutcomeModel.Row row(String artifact, String modId) {
        return new LoadOutcomeModel.Row(
                artifact, "FABRIC", "FULLY_EFFECTIVE", List.of(), LoadReport.Identity.of(modId, "1.0.0", List.of()));
    }

    private static void setSelected(int value) throws Exception {
        Field field = ModsScreen.class.getDeclaredField("selected");
        field.setAccessible(true);
        field.setInt(null, value);
    }

    private static void overflow(List<LoadOutcomeModel.Row> rows, int lines, int pitch) throws Exception {
        Method method = ModsScreen.class.getDeclaredMethod(
                "reportDetailOverflow", List.class, int.class, int.class);
        method.setAccessible(true);
        try {
            method.invoke(null, rows, lines, pitch);
        } catch (InvocationTargetException thrown) {
            Throwable cause = thrown.getCause();
            if (cause instanceof Exception failure) {
                throw failure;
            }
            throw thrown;
        }
    }
}
