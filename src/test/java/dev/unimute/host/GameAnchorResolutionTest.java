package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 事件锚点表的判据：**同一份模组代码在不同版本上落到不同的原版方法，而且两边都解析得到**。
 *
 * <h2>四条判据，各挡一种坏法</h2>
 *
 * <ol>
 *   <li>{@link #everyDeclaredAnchorResolvesOnTheIdentityVersionToTheNameTheCodeUsedToHardcode()}：
 *       1.20.1 下解析出的中转名与**改前写死的那批常量**逐字相同——换成表之后答案不许变；</li>
 *   <li>{@link #theSameEventResolvesToDifferentTargetsOnTwoVersions()}：同一个事件在 1.20.1 与 1.21.1
 *       上解析出**不同**的落点、两边都非空（这正是「不能硬编码」的理由，也是主导者要的那条正例）；</li>
 *   <li>{@link #aVersionOutsideTheTableIsRefusedWithACode()}：表里没有的版本必须带码报「未覆盖」，
 *       不许按名字猜、也不许拿邻近版本顶上（反例）；</li>
 *   <li>{@link #everyResolvedRowCarriesUpstreamEvidence()}：每一行的证据列都必须指回上游表的某一行
 *       （{@code 文件@L行号 sha256=…}）——没有证据的锚点等于凭印象写的。</li>
 * </ol>
 */
class GameAnchorResolutionTest {

    /** 改前写死的常量（逐字抄录）。1.20.1 的判决就是这张表，换成表解析之后一个字都不许变。 */
    private static final Map<String, String> HARDCODED_BEFORE = hardcodedBefore();

    /** 跨版本证人：同一个事件、两版落点不同。 */
    private static final String TOOLTIP_EVENT = "net/minecraftforge/event/entity/player/ItemTooltipEvent";

    @Test
    void everyDeclaredAnchorResolvesOnTheIdentityVersionToTheNameTheCodeUsedToHardcode() {
        Map<String, GameAnchors.Key> declared = GameAnchors.declared();
        assertEquals(HARDCODED_BEFORE.keySet(), declared.keySet(),
                "锚点表的名字集合变了：改前快照与现在声明的锚点必须一一对应，否则这条比对就不完整");
        Map<String, String> mismatched = new LinkedHashMap<>();
        for (Map.Entry<String, String> expected : HARDCODED_BEFORE.entrySet()) {
            GameAnchors.Answer answer = GameAnchors.of("1.20.1", declared.get(expected.getKey()));
            GameAnchors.Answer.Resolved resolved = assertInstanceOf(GameAnchors.Answer.Resolved.class, answer,
                    expected.getKey() + " 在 1.20.1 上解析不出来（" + describe(answer) + "）："
                            + "改前它是写死的常量，现在必须由表解析出同一个名字");
            if (!expected.getValue().equals(resolved.target().text())) {
                mismatched.put(expected.getKey(), expected.getValue() + " → " + resolved.target().text());
            }
        }
        assertTrue(mismatched.isEmpty(), "1.20.1 上解析出的中转名与改前常量不一致（这会让已经通过的注入点静默挪位置）："
                + mismatched);
    }

    @Test
    void theSameEventResolvesToDifferentTargetsOnTwoVersions() {
        GameAnchors.Target before = GameAnchors.requireEvent("1.20.1", TOOLTIP_EVENT);
        GameAnchors.Target after = GameAnchors.requireEvent("1.21.1", TOOLTIP_EVENT);

        assertFalse(before.member().isBlank(), "1.20.1 上解析出的成员名是空的：" + before.text());
        assertFalse(after.member().isBlank(), "1.21.1 上解析出的成员名是空的：" + after.text());
        assertTrue(before.descriptor().startsWith("("), "1.20.1 的解析结果没有描述符：" + before.text());
        assertTrue(after.descriptor().startsWith("("), "1.21.1 的解析结果没有描述符：" + after.text());
        assertEquals(before.owner(), after.owner(),
                "同一个事件在两版上应该挂在同一个类上（" + before.text() + " / " + after.text() + "）");
        assertNotEquals(before.text(), after.text(),
                "两版解析出同一个落点：那这条判据证明不了「同一份模组代码在换版本时要换落点」");
        assertEquals("net/minecraft/class_1799#method_7950(Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)"
                + "Ljava/util/List;", before.text(), "1.20.1 的提示行落点变了");
        assertEquals("net/minecraft/class_1799#method_7950(Lnet/minecraft/class_1792$class_9635;"
                + "Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)Ljava/util/List;", after.text(),
                "1.21.1 的提示行落点变了（该版本多了一个 Item$TooltipContext 形参）");
    }

    @Test
    void aVersionOutsideTheTableIsRefusedWithACode() {
        // 反例：1.13.1 在表里没有——必须报「未覆盖」，不许按名字猜，也不许拿 1.20.1 顶上。
        for (String version : List.of("1.13.1", "1.16.5", "1.18.2")) {
            GameAnchors.Answer answer = GameAnchors.eventTarget(version, TOOLTIP_EVENT);
            GameAnchors.Answer.Uncovered uncovered = assertInstanceOf(GameAnchors.Answer.Uncovered.class, answer,
                    version + " 不在锚点表里，必须报「未覆盖」而不是「这个事件不存在」（" + describe(answer) + "）");
            assertEquals(GameAnchors.VERSION_NOT_IN_TABLE, uncovered.code(),
                    version + " 的「没有这一版」码必须是 " + GameAnchors.VERSION_NOT_IN_TABLE);
        }
        // 同一条判据也要落在产品真正用的入口上：requireEvent 带码抛，不返回一个猜出来的名字。
        IllegalStateException refused = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> GameAnchors.requireEvent("1.13.1", TOOLTIP_EVENT));
        assertTrue(refused.getMessage().contains(GameAnchors.VERSION_NOT_IN_TABLE),
                "拒绝消息里要带码：" + refused.getMessage());
    }

    @Test
    void theSecondVersionGapIsReportedRatherThanSilentlySkipped() {
        List<String> lines = GameAnchors.selfEvidence("1.21.1");
        assertEquals("anchors version=1.21.1 events=12 resolved=10 unresolved=2", lines.get(0),
                "自证汇总行变了：先说清这一版解析出几条、缺几条，再逐条说缺的是谁");
        assertTrue(lines.stream().anyMatch(line -> line.contains("name=chunk-watch") && line.contains("code=")),
                "自证里没有 chunk-watch 的缺口行：" + lines);
        assertTrue(HostBridge.gaps().stream().anyMatch(gap ->
                        gap.subject().equals("anchor:chunk-watch")
                                && gap.code().equals(GameAnchors.NO_TARGET)
                                && gap.attribution().equals(HostBridge.ATTRIBUTION_OURS)),
                "chunk-watch 的失败没有记成加载器自己的缺口（归因必须是「" + HostBridge.ATTRIBUTION_OURS + "」）："
                        + HostBridge.gaps().stream().map(HostBridge.FacadeGap::line).toList());
    }

    @Test
    void everyResolvedRowCarriesUpstreamEvidence() {
        for (String version : List.of("1.20.1", "1.21.1")) {
            for (String event : GameAnchors.declaredEvents().keySet()) {
                GameAnchors.Answer answer = GameAnchors.eventTarget(version, event);
                if (answer instanceof GameAnchors.Answer.Resolved resolved) {
                    assertFalse(resolved.evidence().isBlank(),
                            version + " / " + event + " 落点没有证据列：锚点必须有出处");
                    assertTrue(resolved.evidence().contains("@L"),
                            version + " / " + event + " 的证据没有行号：" + resolved.evidence());
                    assertTrue(resolved.evidence().contains("sha256="),
                            version + " / " + event + " 的证据没有内容指纹：" + resolved.evidence());
                }
            }
        }
    }

    private static String describe(GameAnchors.Answer answer) {
        return switch (answer) {
            case GameAnchors.Answer.Resolved resolved -> "解析成功：" + resolved.target().text();
            case GameAnchors.Answer.Uncovered uncovered -> uncovered.code() + "：" + uncovered.detail();
            case GameAnchors.Answer.Absent absent -> absent.code() + "：" + absent.detail();
        };
    }

    private static Map<String, String> hardcodedBefore() {
        Map<String, String> table = new LinkedHashMap<>();
        table.put("key-press", "net/minecraft/class_309#method_1466(JIIII)V");
        table.put("entity-join-level", "net/minecraft/class_5579#method_31820(Lnet/minecraft/class_5568;Z)Z");
        table.put("item-tooltip",
                "net/minecraft/class_1799#method_7950(Lnet/minecraft/class_1657;Lnet/minecraft/class_1836;)"
                        + "Ljava/util/List;");
        table.put("living-attack", "net/minecraft/class_1309#method_5643(Lnet/minecraft/class_1282;F)Z");
        table.put("level-unload", "net/minecraft/class_310#method_1481(Lnet/minecraft/class_638;)V");
        table.put("level-clear", "net/minecraft/class_310#method_18096(Lnet/minecraft/class_437;)V");
        table.put("explosion-start",
                "net/minecraft/class_1937#method_46668(Lnet/minecraft/class_1297;Lnet/minecraft/class_1282;"
                        + "Lnet/minecraft/class_5362;DDDFZLnet/minecraft/class_1937$class_7867;Z)"
                        + "Lnet/minecraft/class_1927;");
        table.put("player-respawn",
                "net/minecraft/class_3324#method_14556(Lnet/minecraft/class_3222;Z)Lnet/minecraft/class_3222;");
        table.put("player-logged-in",
                "net/minecraft/class_3324#method_14570(Lnet/minecraft/class_2535;Lnet/minecraft/class_3222;)V");
        table.put("gui-render", "net/minecraft/class_329#method_1753(Lnet/minecraft/class_332;F)V");
        table.put("chunk-watch",
                "net/minecraft/class_3898#method_18715(Lnet/minecraft/class_3222;"
                        + "Lorg/apache/commons/lang3/mutable/MutableObject;Lnet/minecraft/class_2818;)V");
        table.put("chunk-unwatch",
                "net/minecraft/class_3898#method_17241(Lnet/minecraft/class_3222;Lnet/minecraft/class_1923;"
                        + "Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V");
        table.put("vanilla-entity", "net/minecraft/class_1297");
        table.put("vanilla-pose", "net/minecraft/class_4050");
        table.put("vanilla-dimensions", "net/minecraft/class_4048");
        table.put("eye-height",
                "net/minecraft/class_1297#method_18378(Lnet/minecraft/class_4050;Lnet/minecraft/class_4048;)F");
        return table;
    }
}
