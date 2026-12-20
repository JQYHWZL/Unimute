package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 「A 改 B」（B 是另一个模组）的五条处置：R1 扩展、R2 单方改写、R3 同落点两家改 → 拒绝、R4 不同落点 → 通知、
 * R5 不硬崩也不静默。
 *
 * <p>这一层是纯判据：不读字节、不认识制品，输入是装配层交上来的「谁在哪个落点上改」。
 * 所以每条用例只换一个变量，断言的是<b>判据本身</b>——字节层面的证据在
 * {@code host/CrossModPatchWiringTest} 里，走的是产品那条装配入口。
 */
class CrossModPatchRulesTest {

    private static final String B_CLASS = "com/example/owner/Widget";
    private static final String OWNER = "owner";
    private static final String OWNER_NAME = "Owner Mod";

    private static CrossModPatch.Facts facts() {
        return new CrossModPatch.Facts(
                Map.of(B_CLASS, OWNER),
                Map.of(
                        "com.example.a.FirstMixin", "first",
                        "com.example.b.SecondMixin", "second",
                        "com.example.owner.OwnMixin", OWNER),
                Map.of(
                        "first", "First Mod",
                        "second", "Second Mod",
                        OWNER, OWNER_NAME));
    }

    private static CrossModPatch.Landing landing(String member) {
        return new CrossModPatch.Landing(B_CLASS, member, "()V");
    }

    private static CrossModPatch.Claim claim(CrossModPatch.Landing landing, String mixinClass, String modId,
            String annotation, InjectionKind kind) {
        return new CrossModPatch.Claim(landing, mixinClass, modId, "", annotation, kind.name(),
                "@" + annotation + "(method=\"" + landing.member() + landing.descriptor() + "\")");
    }

    @Test
    void anExtensionAloneIsAllowedAndCounted() {
        CrossModPatch.Report report = CrossModPatch.decide(facts(),
                List.of(claim(landing("addedAccessor"), "com.example.a.FirstMixin", "first", "Accessor",
                        InjectionKind.ACCESSOR)), List.of());

        assertEquals(1, report.verdicts().size(), "一个落点一条结论");
        assertEquals(CrossModPatch.Rule.R1_EXTENSION, report.verdicts().get(0).rule(),
                "给 B 加成员是扩展（R1），允许并正常记账");
        assertTrue(report.collisions().isEmpty(), "加成员不构成冲突（落点不同）");
        assertTrue(report.noticeLines().isEmpty(), "只有一家改 B 时不该有通知行");
        assertTrue(report.evidenceLine().contains("r1-extend=1"), report.evidenceLine());
    }

    @Test
    void aSingleWriterOnAnExistingMemberIsAllowed() {
        CrossModPatch.Report report = CrossModPatch.decide(facts(),
                List.of(claim(landing("tick"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT)),
                List.of());

        assertEquals(CrossModPatch.Rule.R2_REWRITE_SOLE, report.verdicts().get(0).rule(),
                "只有一个模组改这个落点是改写（R2），允许并留痕");
        assertFalse(report.refused(), "单方改写不许被拒");
        assertTrue(report.evidenceLine().contains("r2-rewrite=1"), report.evidenceLine());
    }

    @Test
    void twoModsOnTheSameLandingAreRefusedWithLandingSourcesAndReadings() {
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                claim(landing("tick"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT),
                claim(landing("tick"), "com.example.b.SecondMixin", "second", "Overwrite", InjectionKind.OVERWRITE)),
                List.of());

        assertTrue(report.refused(), "两个模组改 B 的同一落点必须拒绝并停止（R3）");
        assertEquals(1, report.collisions().size());
        CrossModPatch.Collision collision = report.collisions().get(0);
        assertEquals(2, report.refusedClaims().size(), "被拒落点上的两方都不许落地（零 APPLIED 的前提）");

        String witness = collision.witness();
        assertTrue(witness.contains("落点=com.example.owner.Widget#tick()V"),
                "见证必须给出解析后的 (host, name, descriptor): " + witness);
        assertTrue(witness.contains("来源1=com.example.a.FirstMixin（first）"), witness);
        assertTrue(witness.contains("来源2=com.example.b.SecondMixin（second）"), witness);
        assertTrue(witness.contains("注解读法=@Inject(method=\"tick()V\")"), witness);
        assertTrue(witness.contains("注解读法=@Overwrite(method=\"tick()V\")"), witness);

        CrossModPatch.Refusal refusal = report.refusal().orElseThrow();
        assertEquals(dev.unimute.failure.Refusals.CROSS_MOD_PATCH_COLLISION, refusal.code(),
                "拒绝码要用登记过的那一枚，不许在产出点写裸串");
        assertTrue(refusal.why().contains("witness="), "拒绝那一行既有人话也有见证: " + refusal.why());
    }

    @Test
    void twoModsOnDifferentLandingsOfTheSameHostProduceOneNotice() {
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                claim(landing("tick"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT),
                claim(landing("spin"), "com.example.b.SecondMixin", "second", "Inject", InjectionKind.INJECT)),
                List.of());

        assertFalse(report.refused(), "落点不同不构成冲突（R4）");
        assertEquals(2, report.verdicts().size());
        report.verdicts().forEach(verdict -> assertEquals(CrossModPatch.Rule.R2_REWRITE_SOLE, verdict.rule(),
                "每个落点上只有一家，各自是 R2"));
        assertEquals(1, report.noticeLines().size(), "同一个宿主只许一条通知行");
        String notice = report.noticeLines().get(0);
        assertTrue(notice.contains("First Mod") && notice.contains("Second Mod"),
                "通知行要点名两个模组（可读名，不是 id）: " + notice);
        assertTrue(notice.contains("Owner Mod"), "还要点名被改的那个模组: " + notice);
        assertTrue(notice.contains("Widget.tick") && notice.contains("Widget.spin"),
                "改的是哪些成员要说清: " + notice);
        assertTrue(notice.contains("照常加载"), "态度要说出来: " + notice);
        assertTrue(report.evidenceLine().contains("r4-notice=1"), report.evidenceLine());
    }

    @Test
    void theIdentityKeyCarriesTheDescriptorSoOverloadsAreNotOneLanding() {
        CrossModPatch.Landing first = new CrossModPatch.Landing(B_CLASS, "tick", "()V");
        CrossModPatch.Landing second = new CrossModPatch.Landing(B_CLASS, "tick", "(I)V");
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                new CrossModPatch.Claim(first, "com.example.a.FirstMixin", "first", "", "Inject", "INJECT",
                        "@Inject(method=\"tick()V\")"),
                new CrossModPatch.Claim(second, "com.example.b.SecondMixin", "second", "", "Inject", "INJECT",
                        "@Inject(method=\"tick(I)V\")")),
                List.of());

        assertFalse(report.refused(), "同名不同描述符是两个落点，不是同一个（按名字单独定位会判错）");
        assertEquals(2, report.landings(), "两个描述符算两个落点");
    }

    @Test
    void hostOwnedLandingsAreNotJudgedHereAndAreCounted() {
        CrossModPatch.Landing vanilla = new CrossModPatch.Landing("net/minecraft/class_310", "tick", "()V");
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                new CrossModPatch.Claim(vanilla, "com.example.a.FirstMixin", "first", "", "Inject", "INJECT",
                        "@Inject(method=\"tick()V\")"),
                new CrossModPatch.Claim(vanilla, "com.example.b.SecondMixin", "second", "", "Inject", "INJECT",
                        "@Inject(method=\"tick()V\")")),
                List.of());

        assertFalse(report.refused(),
                "宿主类上的同一落点不归这一层判（渲染组两侧注入原版同一个成员是常态），按全序键与优先级处理");
        assertTrue(report.verdicts().isEmpty(), "没有落点进这一层");
        assertEquals(2, report.scopedOut(), "跳过的条数必须落在自证行上，不许静默: " + report.evidenceLine());
        assertTrue(report.evidenceLine().contains("scoped-out=2"), report.evidenceLine());
    }

    @Test
    void anAbsentFactsTableSaysSoInsteadOfPretendingZero() {
        CrossModPatch.Report report = CrossModPatch.decide(CrossModPatch.Facts.absent("assembly-supplied-nothing"),
                List.of(claim(landing("tick"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT)),
                List.of());

        assertFalse(report.refused(), "没有归属事实就不裁定——但也不许装作「算过且没有冲突」");
        assertTrue(report.evidenceLine().contains("facts=absent reason=assembly-supplied-nothing"),
                report.evidenceLine());
        assertTrue(report.evidenceLine().contains("scoped-out=1"),
                "没判的条数也要印出来，否则「没问」与「问了没有」长得一样: " + report.evidenceLine());
    }

    @Test
    void thePlayerLineNamesBothModsWhatChangedAndTheStance() {
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                claim(landing("tick"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT),
                claim(landing("tick"), "com.example.b.SecondMixin", "second", "Overwrite", InjectionKind.OVERWRITE)),
                List.of());

        String line = report.refusal().orElseThrow().why();
        assertTrue(line.contains("「First Mod」") && line.contains("「Second Mod」"),
                "①谁和谁：两个模组的可读名: " + line);
        assertTrue(line.contains("Widget.tick") && line.contains("往方法里插一段逻辑"),
                "②改的是什么：玩家能懂的词（成员 + 动作），不是 owner/member 那种开发者写法: " + line);
        assertTrue(line.contains("不支持这种写法"), "③态度：本加载器不支持这种写法: " + line);
        assertFalse(line.contains("检测到冲突，已禁用一项"), "不许把责任推给玩家（「已禁用一项」那种说法）: " + line);
        assertFalse(line.startsWith("CROSS_MOD_PATCH_COLLISION"),
                "玩家那一行不许以码开头（码在括号里或行尾都行，开头不行）: " + line);
    }

    @Test
    void aClaimWithoutAnOwnerIsCountedInsteadOfSilentlyDropped() {
        CrossModPatch.Claim unknownOwner = new CrossModPatch.Claim(landing("tick"), "com.example.c.UnknownMixin",
                "", "", "Inject", "INJECT", "@Inject(method=\"tick()V\")");
        CrossModPatch.Report report = CrossModPatch.decide(facts(), List.of(
                unknownOwner,
                claim(landing("spin"), "com.example.a.FirstMixin", "first", "Inject", InjectionKind.INJECT)),
                List.of());

        assertEquals(1, report.unattributed().size(), "归不出模组的声称要单独记，不许就近归给谁");
        assertTrue(report.unattributed().get(0).contains("com.example.c.UnknownMixin"), report.unattributed().get(0));
        assertTrue(report.evidenceLine().contains("unattributed=1"), report.evidenceLine());
    }
}
