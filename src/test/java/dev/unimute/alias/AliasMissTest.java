package dev.unimute.alias;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「认不出来」的三档必须分得开，而且每一档都要留一行。
 *
 * <p>三个方向各一条用例，另外各加一条反方向：
 * <ol>
 *   <li>写法非法 → {@code reason=写法非法}，<b>必须拒绝</b>（不许落进「表里没有」，更不许落进「不在范围内」）；</li>
 *   <li>表里没有 → {@code reason=表里没有}（写法合法，是我们没收录）；</li>
 *   <li>目标体系没有对应写法 → {@code reason=没有对应写法}（两种写法都知道，就是有一侧没登记）；</li>
 *   <li>不在别名范围 → <b>不留未命中行</b>，只计数（原版命名空间与模组自有包名，不能被算成我们的失败）。</li>
 * </ol>
 *
 * <p>还有一条硬判据：<b>命中率必须同时给无条件分母与被排除件数</b>。缺一个的读数一律按不完整处理，
 * 因为「只报在范围内的分母」等于自己划分母。
 */
class AliasMissTest {

    /** 每条用例一张新台账：计数是实例状态，共用一个会让用例互相踩。 */
    private static AliasLedger ledger() {
        return AliasLedger.catalog();
    }

    @Test
    void malformedTagSpellingIsRefusedAndNeverTreatedAsAbsent() {
        AliasResolution.Miss miss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.TAG, "items", "c:Iron_Ingots"),
                "大写不是合法的标签写法");
        assertEquals(AliasMissReason.MALFORMED, miss.miss().reason(),
                "写法坏了必须记「写法非法」，不许当成「表里没有」");
        String line = miss.miss().line();
        assertTrue(line.startsWith("alias-miss kind=tag name=c:Iron_Ingots reason=写法非法 "),
                "未命中行的字段顺序与原文必须照 brief：" + line);
        assertTrue(line.contains("code=" + AliasCodes.MISS_MALFORMED), "行里要带码：" + line);
        assertTrue(line.contains("scope=items"), "标签的未命中行要带注册表：" + line);
        assertTrue(line.contains("detail="), "非法在哪一格要写出来：" + line);
    }

    @Test
    void malformedClassAndMemberSpellingsAreRefusedToo() {
        AliasResolution.Miss classMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.CLASS, "net.minecraftforge.common.Tags$Items;"));
        assertEquals(AliasMissReason.MALFORMED, classMiss.miss().reason(), classMiss.miss().line());

        AliasResolution.Miss memberMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.MEMBER, "INGOTS_IRON"));
        assertEquals(AliasMissReason.MALFORMED, memberMiss.miss().reason(),
                "成员不带 owner# 定位不了，必须拒绝：" + memberMiss.miss().line());
    }

    @Test
    void validButUnknownSpellingIsNotInTable() {
        AliasResolution.Miss miss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.TAG, "items", "c:iron_ingot"));
        assertEquals(AliasMissReason.NOT_IN_TABLE, miss.miss().reason(),
                "写法合法、我们没收录 —— 这才是「表里没有」");
        assertTrue(miss.miss().line().contains("reason=表里没有"), miss.miss().line());

        AliasResolution.Miss classMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.CLASS, "net/minecraftforge/common/NoSuchShim"));
        assertEquals(AliasMissReason.NOT_IN_TABLE, classMiss.miss().reason(), classMiss.miss().line());

        AliasResolution.Miss memberMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().resolve(SemanticKind.MEMBER, "net/minecraftforge/common/Tags$Items#NO_SUCH_FIELD"));
        assertEquals(AliasMissReason.NOT_IN_TABLE, memberMiss.miss().reason(), memberMiss.miss().line());
    }

    @Test
    void knownSemanticWithoutCounterpartInTheOtherNotationIsItsOwnReason() {
        AliasResolution.Miss tagMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().translate(SemanticKind.TAG, "items", "forge:nuggets/iron", AliasNotation.FABRIC),
                "Forge 的 nuggets/iron 在 Fabric 常量面里没有对应写法");
        assertEquals(AliasMissReason.NO_COUNTERPART, tagMiss.miss().reason(), tagMiss.miss().line());
        assertTrue(tagMiss.miss().line().contains("reason=没有对应写法"), tagMiss.miss().line());

        AliasResolution.Miss classMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().translate(SemanticKind.CLASS,
                        "net/fabricmc/fabric/api/tag/convention/v1/ConventionalEnchantmentTags",
                        AliasNotation.FORGE),
                "Forge 的 Tags 里没有 Enchantments 内部类");
        assertEquals(AliasMissReason.NO_COUNTERPART, classMiss.miss().reason(), classMiss.miss().line());

        AliasResolution.Miss memberMiss = assertInstanceOf(AliasResolution.Miss.class,
                ledger().translate(SemanticKind.MEMBER,
                        "net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags#POTIONS",
                        AliasNotation.FORGE));
        assertEquals(AliasMissReason.NO_COUNTERPART, memberMiss.miss().reason(), memberMiss.miss().line());
    }

    @Test
    void outOfScopeNotationLeavesNoMissLineButIsCountedAsExcluded() {
        AliasLedger ledger = ledger();
        AliasResolution.NotAliased none = assertInstanceOf(AliasResolution.NotAliased.class,
                ledger.resolve(SemanticKind.TAG, "items", "minecraft:planks"));
        assertEquals("namespace-not-cross-loader", none.because());

        assertTrue(ledger.lines().isEmpty(), "原版命名空间不是未命中，不该占一行：" + ledger.lines());
        assertEquals(1, ledger.excluded(), "但要算进被排除件数");
        assertEquals(1, ledger.considered(), "无条件分母里必须有它——不然就是我们自己挑了分母");
    }

    @Test
    void tallyAlwaysReportsTheUnconditionalDenominatorAndTheExcludedCount() {
        AliasLedger ledger = AliasLedger.catalog();
        ledger.resolve(SemanticKind.TAG, "items", "c:iron_ingots");
        ledger.resolve(SemanticKind.TAG, "items", "minecraft:planks");
        ledger.resolve(SemanticKind.TAG, "items", "c:no_such_tag");
        ledger.resolve(SemanticKind.TAG, "items", "c:Bad_Tag");
        ledger.translate(SemanticKind.TAG, "items", "forge:nuggets/iron", AliasNotation.FABRIC);

        String tally = ledger.tally();
        assertTrue(tally.contains("considered=5"), "无条件分母是 5 次查询：" + tally);
        assertTrue(tally.contains("hit=1"), tally);
        assertTrue(tally.contains("miss=3"), tally);
        assertTrue(tally.contains("malformed=1 not_in_table=1 no_counterpart=1"), tally);
        assertTrue(tally.contains("excluded=1"), "被排除件数与理由要一起给：" + tally);
        assertTrue(tally.contains("excluded_reasons:namespace-not-cross-loader=1"), tally);

        String rate = tally.lines().filter(line -> line.startsWith("alias-hit-rate")).findFirst().orElseThrow();
        assertTrue(rate.contains("considered=5"), "命中率行也要给无条件分母（不能只给在范围内的分母）：" + rate);
        assertTrue(rate.contains("rate=20.0%"), "1/5 = 20.0%：" + rate);
        assertTrue(rate.contains("in_scope_denominator=4"), "在范围内分母 = 5 - 1：" + rate);
        assertTrue(rate.contains("in_scope_rate=25.0%"), "1/4 = 25.0%：" + rate);
        assertTrue(rate.contains("excluded=1"), "命中率行要同时给被排除件数：" + rate);
    }

    @Test
    void aLedgerWithNoQuerySaysNahInsteadOfZeroPercent() {
        AliasLedger empty = AliasLedger.catalog();
        String tally = empty.tally();
        assertTrue(tally.contains("considered=0"), tally);
        assertTrue(tally.contains("rate=n/a"), "一条都没查时比率没有意义，不许写 0%：" + tally);
        assertTrue(tally.contains("excluded_reasons:-"), "没排除要自己说 0，读者才分得清「没数」：" + tally);
    }

    @Test
    void theSameMissIsRecordedOnceButCountedEveryTime() {
        AliasLedger ledger = AliasLedger.catalog();
        ledger.resolve(SemanticKind.TAG, "items", "c:no_such_tag");
        ledger.resolve(SemanticKind.TAG, "items", "c:no_such_tag");

        List<String> lines = ledger.lines();
        assertEquals(1, lines.size(), "同一条未命中在台账里只留一行：" + lines);
        assertEquals(2, ledger.considered(), "但计数按次——比率的分母不能因为去重而变小");
    }

    @Test
    void everyMissLineHasKindNameReasonAndCode() {
        AliasLedger ledger = AliasLedger.catalog();
        ledger.resolve(SemanticKind.TAG, "items", "c:no_such_tag");
        ledger.resolve(SemanticKind.TAG, "items", "c:Bad_Tag");
        ledger.translate(SemanticKind.TAG, "items", "forge:nuggets/iron", AliasNotation.FABRIC);

        for (String line : ledger.lines()) {
            assertTrue(line.startsWith("alias-miss kind="), line);
            assertTrue(line.contains(" name="), "原文必须在：" + line);
            assertTrue(line.contains(" reason="), "原因必须在：" + line);
            assertTrue(line.contains(" code="), "码必须在：" + line);
            assertFalse(line.contains("\n"), "一条未命中只占一行：" + line);
        }
        assertEquals(3, ledger.lines().size(), "三条不同的未命中：" + ledger.lines());
    }
}
