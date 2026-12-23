package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 手上只有码时，覆盖相关的那几条**不许**判成模组（逻辑审计 D-09）。
 *
 * <p>缺陷形态：{@link AttributionTable#debtOfCode(String)} 曾假设「{@code …_UNRESOLVED} 这一类的原码只可能在
 * 视野完整时产出」，于是凭码就答 {@code MOD_DEFECT}。{@code MixinPreflight} 有一支在**视野不全**时也产出原码，
 * 并按「我们没做到」记 {@code LoaderInternal}——同一条拒绝，报表印 {@code mod_defect}、tally 记我方债。
 *
 * <p>规矩（规则 3）：证据不足归加载器。凭码答不出「视野完整没有」，就不许答「模组的事」。
 */
class AttributionTableDebtOfCodeTest {

    @Test
    void anUnresolvedTargetMemberCountsAsOurDebtWhenOnlyTheCodeIsKnown() {
        assertEquals(
                AttributionTable.Debt.OUR_DEBT,
                AttributionTable.debtOfCode(CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code())
                        .orElseThrow(),
                "凭码答不出覆盖证据：这条只能是我们的债，判模组要带证据走 of(code, true)");
    }

    @Test
    void anUnresolvedTargetClassCountsAsOurDebtWhenOnlyTheCodeIsKnown() {
        assertEquals(
                AttributionTable.Debt.OUR_DEBT,
                AttributionTable.debtOfCode(CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code())
                        .orElseThrow(),
                "同上：类目标也一样");
    }

    @Test
    void aCodeOutsideTheCoverageFamilyKeepsItsRegisteredDebt() {
        assertEquals(
                AttributionTable.Debt.MOD_CONFLICT,
                AttributionTable.debtOfCode(Refusals.MOD_ID_DUPLICATE).orElseThrow(),
                "不依赖视野的那几条照旧按表答，别被这一笔连坐改掉");
    }
}
