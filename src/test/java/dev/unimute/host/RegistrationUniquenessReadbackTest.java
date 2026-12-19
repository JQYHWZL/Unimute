package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.adapt.registry.RegistryKind;
import dev.unimute.failure.Attribution;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import dev.unimute.plan.PlanUniqueness;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 唯一性那一档的**事实源**：入口点跑完之后，注册声称与读回差集一起决定「这一档判没判过」。
 *
 * <p>这一档以前在生产默认路径上只能是 {@code not-collected}——注册项 id 在计划期解不出来。
 * 事实源换成运行期读回之后，这一页要能被三条用例钉住：
 *
 * <ol>
 *   <li>两个单元声称同一格 → 一条 {@code REGISTRY_DUPLICATE}，点名**两侧完整 id**；归 {@code MOD_CONFLICT}；</li>
 *   <li>两个单元各要各的格 → 一条重名都不产（不误报），且读数仍是 {@code state=collected}；</li>
 *   <li>绕过桥的注册（只出现在读回里）→ 也算事实，但归属标成推定，不许冒充某个模组去撞别人。</li>
 * </ol>
 */
class RegistrationUniquenessReadbackTest {

    private static final String ITEM = "minecraft:item";
    private static final String BLOCK = "minecraft:block";

    @Test
    void twoUnitsClaimingOneSlotAreRefusedWithBothFullIds() {
        List<RegistryBridge.Claim> claims = List.of(
                new RegistryBridge.Claim(ITEM, "example:ruby", "alpha", "DeferredRegister#example:ruby"),
                new RegistryBridge.Claim(ITEM, "example:ruby", "beta", "RegisterEvent#example:ruby"));

        RegistrationUniqueness.Verdict verdict =
                RegistrationUniqueness.judge("本次加载集", claims, List.of(), Set.of());

        assertTrue(verdict.facts().collected(), () -> "采到了事实就必须写 collected: " + verdict.facts().line());
        assertEquals(2, verdict.facts().facts().size(), verdict.facts().line());
        assertEquals(1, verdict.duplicates().size(), () -> "一格重名只报一条: " + verdict.duplicates());

        RegistryBridge.Conflict duplicate = verdict.duplicates().get(0);
        assertEquals(Refusals.REGISTRY_DUPLICATE, duplicate.code());
        assertEquals("example:ruby", duplicate.identifier());
        assertEquals(Set.of("alpha", "beta"), Set.of(duplicate.firstModId(), duplicate.secondModId()),
                "两个来源都要在记录里");
        assertTrue(duplicate.detail().contains("minecraft:item"),
                () -> "允许 id 与注册表键都要写出来，读的人才找得到那一格: " + duplicate.detail());

        LoadRefusal refusal = RegistrationUniqueness.refusalOf(duplicate);
        assertEquals(Refusals.REGISTRY_DUPLICATE, refusal.code());
        Attribution attribution = refusal.attribution();
        Attribution.ConflictWitness witness = assertInstanceOf(Attribution.ConflictWitness.class, attribution,
                "两件模组抢同一格是模组间冲突，不是我们的债: " + attribution);
        assertEquals(Set.of("alpha", "beta"), Set.copyOf(witness.minimalConflictSet()));
    }

    @Test
    void differentSlotsProduceNoFalseReport() {
        List<RegistryBridge.Claim> claims = List.of(
                new RegistryBridge.Claim(ITEM, "example:ruby", "alpha", "DeferredRegister#example:ruby"),
                new RegistryBridge.Claim(BLOCK, "example:ruby", "beta", "DeferredRegister#example:ruby"));

        RegistrationUniqueness.Verdict verdict =
                RegistrationUniqueness.judge("本次加载集", claims, List.of(), Set.of());

        assertTrue(verdict.duplicates().isEmpty(),
                () -> "同一个 id 落在两张不同的注册表里是合法的，不许判成重名: " + verdict.duplicates());
        assertEquals("collected", verdict.facts().state(), verdict.facts().line());
        assertEquals(2, verdict.facts().facts().size(), "两条声称各算一条事实");
        assertTrue(verdict.facts().line().startsWith(PlanUniqueness.LEDGER_FACTS), verdict.facts().line());
        assertTrue(verdict.lines().stream().anyMatch(line -> line.contains("claimants=1")),
                () -> "逐格台账要写清每一格几个声称者: " + verdict.lines());
    }

    @Test
    void aRegistrationThatBypassedTheBridgeCountsButKeepsItsAttributionProvisional() {
        HostRegistry.Registration observed =
                new HostRegistry.Registration(RegistryKind.byKey().get(ITEM), "gamma:tungsten", "TungstenItem", "gamma");

        RegistrationUniqueness.Verdict verdict =
                RegistrationUniqueness.judge("本次加载集", List.of(), List.of(observed), Set.of());

        assertEquals("collected", verdict.facts().state(), "读回有新增就是采到了事实: " + verdict.facts().line());
        assertTrue(verdict.duplicates().isEmpty(), "只有一个声称者，没有重名");
        assertTrue(verdict.facts().facts().get(0).unitId().startsWith(RegistrationUniqueness.READBACK_UNIT_PREFIX),
                () -> "绕过桥的注册只有命名空间，归属必须标成推定: " + verdict.facts().facts());
    }

    @Test
    void anEmptyRunSaysNotCollectedInsteadOfPassingSilently() {
        RegistrationUniqueness.Verdict verdict =
                RegistrationUniqueness.judge("本次加载集", List.of(), List.of(), Set.of());

        assertEquals("not-collected", verdict.facts().state(), verdict.facts().line());
        assertTrue(verdict.facts().line().contains("reason="), verdict.facts().line());
        assertTrue(verdict.facts().line().contains("不是「判过了、结果干净」"),
                () -> "缺席必须带理由，否则它与干净长得一样: " + verdict.facts().line());
    }

    @Test
    void aslotAlreadyRefusedByLandingIsNotReportedTwice() {
        List<RegistryBridge.Claim> claims = List.of(
                new RegistryBridge.Claim(ITEM, "example:ruby", "alpha", "DeferredRegister#example:ruby"),
                new RegistryBridge.Claim(ITEM, "example:ruby", "beta", "RegisterEvent#example:ruby"));
        RegistryBridge.Conflict landed = new RegistryBridge.Conflict(
                Refusals.REGISTRY_DUPLICATE,
                "example:ruby",
                "alpha",
                "beta",
                "落地那一刻就撞了",
                RegistryBridge.Origin.MOD_VS_MOD);

        RegistrationUniqueness.Verdict verdict = RegistrationUniqueness.judge(
                "本次加载集", claims, List.of(), RegistrationUniqueness.slotsOf(List.of(landed)));

        assertTrue(verdict.duplicates().isEmpty(),
                () -> "同一个事实已经有产出点，这里再报一次会让报表把一次重名数成两次: " + verdict.duplicates());
        assertTrue(verdict.facts().collected(), "不重复报，但事实照样采集: " + verdict.facts().line());
    }

    @Test
    void theClaimLedgerRerecordsNothingTwiceAndIsReadable() {
        RegistryBridge.Conflict duplicate = new RegistryBridge.Conflict(
                Refusals.REGISTRY_DUPLICATE, "example:ruby", "alpha", "beta", "detail",
                RegistryBridge.Origin.MOD_VS_MOD);

        assertEquals(Set.of("example:ruby|alpha|beta"), RegistrationUniqueness.slotsOf(List.of(duplicate)),
                "抑制键必须写清是哪两个来源，否则会把它别人重名一起吞掉");
        assertTrue(duplicate.line().contains("CONFLICT " + Refusals.REGISTRY_DUPLICATE), duplicate.line());
    }
}
