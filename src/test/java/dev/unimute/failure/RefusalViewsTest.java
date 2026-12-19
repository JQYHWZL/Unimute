package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.report.RefusalViews;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 一份拒绝、两种渲染：<b>同源</b>、三段顺序固定、用户视图里没有码与类名。
 *
 * <p>为什么同源要由用例钉死：用户投诉的形态是「屏上只有给开发者的信息」，而随手补一段文案很容易
 * 变成两处各写一份——那时会出现「屏上说装 X、报告里说是 Y」，谁都不知道该信哪个。判据取最硬的一条：
 * 同一个输入渲染两遍，两视图的 {@code code} 与 {@code subject} 必须相等，且用户视图的三段全部来自
 * {@link CodeLabels#of} 那一份表，渲染器不产出任何一句自己的面向玩家的文案。
 *
 * <p>真实输入取自 2026-12-18 的 solmaid 沙箱那一发（用户点名的那条）：
 * {@code 模组 solmaid 声明必需依赖 touhou_little_maid…}。
 */
class RefusalViewsTest {

    /** 沙箱日志里原样抄下来的明细（用户点名要能看懂的那一条）。 */
    private static final String SOLMAID_DETAIL =
            "DEPENDENCY_MISSING: 模组 solmaid 声明必需依赖 touhou_little_maid，"
                    + "但本次加载集合里没有任何制品提供 touhou_little_maid"
                    + "（安装侧：它必须和这个模组装进同一个加载集合），声明范围 \"[1.5.3,)\"";

    @Test
    void bothViewsComeFromTheSameObject() {
        RefusalViews.Both views = RefusalViews.of(
                Refusals.DEPENDENCY_MISSING, "maid__solmaid-1.1.1-1.20.1.jar", SOLMAID_DETAIL, "查过加载集合 1 件");

        assertEquals(Refusals.DEPENDENCY_MISSING, views.developer().code(), "开发者视图里的码必须就是这份对象的码");
        RefusalViews.User user = views.user().orElseThrow(() -> new AssertionError("已登记的码必须有用户视图"));
        assertTrue(user.where().contains("maid__solmaid-1.1.1-1.20.1.jar"),
                "用户视图的「定位」要指向具体那一件制品，实际：" + user.where());
        assertEquals(CodeLabels.require(Refusals.DEPENDENCY_MISSING).player(), user.reason(),
                "用户视图的「原因」原文必须来自码表，不是渲染器自己写的");
        assertEquals(CodeLabels.require(Refusals.DEPENDENCY_MISSING).fix(), user.action(),
                "用户视图的「动作」原文必须来自码表");
    }

    @Test
    void userViewKeepsTheThreeSectionsInOrder() {
        RefusalViews.Both views = RefusalViews.of(
                Refusals.DEPENDENCY_MISSING, "maid__solmaid-1.1.1-1.20.1.jar", SOLMAID_DETAIL, "查过加载集合 1 件");

        List<String> lines = views.user().orElseThrow().lines();
        assertEquals(3, lines.size(), "用户视图固定三段");
        assertTrue(lines.get(0).startsWith("原因："), lines.toString());
        assertTrue(lines.get(1).startsWith("定位："), lines.toString());
        assertTrue(lines.get(2).startsWith("动作："), lines.toString());
    }

    @Test
    void userViewCarriesNoCodesAndNoInternalNames() {
        RefusalViews.User user = RefusalViews.of(
                        Refusals.DEPENDENCY_MISSING, "maid__solmaid-1.1.1-1.20.1.jar", SOLMAID_DETAIL, "查过加载集合 1 件")
                .user()
                .orElseThrow();

        String text = String.join("\n", user.lines());
        assertFalse(text.contains(Refusals.DEPENDENCY_MISSING), "用户视图里不许出现码：" + text);
        assertFalse(text.matches("(?s).*class_\\d+.*"), "用户视图里不许出现内部类名：" + text);
        assertTrue(user.reason().length() <= CodeLabels.PLAYER_LIMIT,
                "「原因」要能在屏上一行读完（≤ " + CodeLabels.PLAYER_LIMIT + " 字），实际 " + user.reason().length());
    }

    @Test
    void developerViewCarriesEverythingPlusOneSuggestion() {
        RefusalViews.Developer developer = RefusalViews.of(
                        Refusals.DEPENDENCY_MISSING, "maid__solmaid-1.1.1-1.20.1.jar", SOLMAID_DETAIL, "查过加载集合 1 件")
                .developer();

        assertTrue(developer.detail().contains("touhou_little_maid"), "明细原文要完整保留");
        assertFalse(developer.clause().isBlank(), "条款号不许空");
        assertFalse(developer.evidence().isBlank(), "证据不许空");
        assertFalse(developer.suggestion().isBlank(), "开发者视图要额外给一句修法建议");
        assertTrue(developer.lines().stream().anyMatch(line -> line.startsWith("suggestion: ")),
                "修法建议要以可读的一行出现在开发者视图里：" + developer.lines());
    }

    @Test
    void anInternalSubjectIsDroppedInsteadOfLeaked() {
        RefusalViews.User user = RefusalViews.of(
                        Refusals.DEPENDENCY_MISSING, "class_1297#method_5864", SOLMAID_DETAIL, "查过加载集合 1 件")
                .user()
                .orElseThrow();

        String text = String.join("\n", user.lines());
        assertFalse(text.contains("class_"), "定位里不许出现内部类名：" + text);
        assertFalse(text.contains("#"), "定位里不许出现「类#成员」定位：" + text);
        assertEquals(3, user.lines().size(), "丢掉对象之后三段仍在：" + text);
    }

    @Test
    void anUnregisteredCodeGetsNoInventedCopy() {
        RefusalViews.Both views = RefusalViews.of("NO_SUCH_CODE_XYZ", "some.jar", "明细至少十六个字符才能过校验", "");

        assertEquals(Optional.empty(), views.user(), "码表里没有的码不许编一句人话——「未知错误」正是码表禁止的词");
        assertEquals("NO_SUCH_CODE_XYZ", views.developer().code(), "开发者视图仍要把码交出来");
        // 未登记是**账没记全**，不是「按定义算不出归属」：两档必须分开写，
        // 否则读日志的人分不清「该补一行标签」与「这条码本来就没有唯一归属」。
        assertEquals(RefusalViews.UNREGISTERED_OWNER, views.developer().owner(),
                "未登记的码要显式写成 UNREGISTERED: " + views.developer().lines());
        assertTrue(views.developer().suggestion().contains("没有登记人话"),
                "开发者视图要直接说清缺的是什么: " + views.developer().suggestion());
        assertTrue(views.developer().lines().size() >= 7, "开发者视图必须仍然可读（七行齐全）");
    }
}
