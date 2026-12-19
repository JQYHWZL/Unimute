package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.report.RefusalViews;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 三种真实拒绝走同一份渲染：依赖缺失 / 缺类 / 版本不匹配。
 *
 * <p>为什么三种一起测：单看一条码容易把「这条文案恰好合格」当成「渲染器合格」。三条要同时成立的判据是
 * ——<b>用户视图三段齐全且顺序固定、动作是祈使句、用户视图里既没有码也没有内部类名、码只出现在开发者视图</b>。
 * 任何一条在某个码上不成立，就说明那段文案还在用开发者语言跟玩家说话（用户原话：「只看到给开发者的信息」）。
 *
 * <p>拒绝记录用真的 {@link LoadRefusal} 构造（不是字符串拼装）：它是报告里那一份对象，
 * 渲染器吃的必须就是它，否则「两视图同源」只在测试里成立。
 */
class RefusalViewsThreeKindsTest {

    /** 码形态：`DEPENDENCY_MISSING` 这类全大写加下划线——用户视图里出现它，就是在跟开发者说话。 */
    private static final Pattern CODE_SHAPE = Pattern.compile("[A-Z][A-Z0-9]*_[A-Z0-9_]+");

    /** 动作必须是祈使句：以这些动词开头。 */
    private static final List<String> IMPERATIVE_VERBS = List.of(
            "把", "去掉", "删除", "装上", "装", "升级", "换成", "换", "改", "补", "对齐", "检查", "运行", "打开");

    private static LoadRefusal refusalOf(String code, String subject, String detail) {
        return new LoadRefusal(
                code,
                subject,
                CodeLabels.require(code).clause(),
                detail,
                new Attribution.SingleModArtifact("solmaid", "fabric.mod.json", List.of("fabric.mod.json#/depends")),
                false);
    }

    private static List<LoadRefusal> threeKinds() {
        return List.of(
                refusalOf(
                        Refusals.DEPENDENCY_MISSING,
                        "maid__solmaid-1.1.1-1.20.1.jar",
                        "DEPENDENCY_MISSING: 模组 solmaid 声明必需依赖 touhou_little_maid，但本次加载集合里"
                                + "没有任何制品提供 touhou_little_maid，声明范围 \"[1.5.3,)\""),
                refusalOf(
                        Refusals.MIXIN_CLASS_ABSENT,
                        "example__broken-mixins-1.0.jar",
                        "注入配置 example.mixins.json 指向 com.example.mixin.MissingMixin，制品条目里没有这个类"),
                refusalOf(
                        Refusals.TARGET_VERSION_MISMATCH,
                        "example__wrong-version-2.0.jar",
                        "制品声明 minecraft=[1.19.2]，本加载器答的版本是 1.20.1，两者不相交"));
    }

    @Test
    void everyKindKeepsTheThreeUserSectionsInOrder() {
        for (LoadRefusal refusal : threeKinds()) {
            RefusalViews.User user = RefusalViews.of(refusal, "查过加载集合与制品条目")
                    .user()
                    .orElseThrow(() -> new AssertionError("已登记的码必须有用户视图：" + refusal.code()));
            List<String> lines = user.lines();
            assertEquals(3, lines.size(), refusal.code() + " 的用户视图必须恰好三段：" + lines);
            assertTrue(lines.get(0).startsWith("原因："), refusal.code() + " 第一段是原因：" + lines);
            assertTrue(lines.get(1).startsWith("定位："), refusal.code() + " 第二段是定位：" + lines);
            assertTrue(lines.get(2).startsWith("动作："), refusal.code() + " 第三段是动作：" + lines);
        }
    }

    @Test
    void everyKindSpeaksImperativelyInTheAction() {
        for (LoadRefusal refusal : threeKinds()) {
            RefusalViews.User user = RefusalViews.of(refusal, "查过加载集合与制品条目").user().orElseThrow();
            boolean imperative = IMPERATIVE_VERBS.stream().anyMatch(verb -> user.action().startsWith(verb));
            assertTrue(imperative, refusal.code() + " 的动作必须是祈使句（现在：" + user.action() + "）");
            assertTrue(user.action().endsWith("。") || user.action().endsWith("！"),
                    refusal.code() + " 的动作应当是一句完整的话：" + user.action());
        }
    }

    @Test
    void noKindLeaksTheCodeOrInternalNamesIntoTheUserView() {
        for (LoadRefusal refusal : threeKinds()) {
            RefusalViews.Both views = RefusalViews.of(refusal, "查过加载集合与制品条目");
            String userText = String.join("\n", views.user().orElseThrow().lines());
            assertFalse(CODE_SHAPE.matcher(userText).find(), refusal.code() + " 的用户视图里出现了码：" + userText);
            assertFalse(userText.matches("(?s).*class_\\d+.*"), refusal.code() + " 的用户视图里出现了内部类名：" + userText);
            assertFalse(userText.contains("fabric.mod.json#/depends"),
                    refusal.code() + " 的用户视图里不许出现制品内部定位（那是证据段的东西）：" + userText);
        }
    }

    @Test
    void theCodeLivesOnlyInTheDeveloperView() {
        for (LoadRefusal refusal : threeKinds()) {
            RefusalViews.Both views = RefusalViews.of(refusal, "查过加载集合与制品条目");
            assertTrue(views.developer().lines().stream().anyMatch(line -> line.contains(refusal.code())),
                    refusal.code() + " 的码必须在开发者视图里：" + views.developer().lines());
            assertEquals(refusal.code(), views.developer().code(), "两视图同源：码取自同一份对象");
            assertEquals(refusal.subject(), views.developer().subject(), "两视图同源：对象取自同一份对象");
        }
    }
}
