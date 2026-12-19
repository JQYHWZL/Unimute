package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureKind;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 同一件制品里的两条 {@code @Overwrite} 打同一个宿主插槽，必须当场拒。
 *
 * <p><b>修的是什么</b>：{@code detectConflicts} 的旧判据数的是「这个插槽上出现了几个不同的模组 id」，
 * 小于 2 就 {@code continue}。于是同一件制品（尤其是一份 jar 展开成几十个内嵌模块、彼此共用同一个 id 的形态）
 * 里两条 {@code @Overwrite} 撞在同一个成员上时，预检放行；字节层 {@code InjectionEngine} 只给第二条记一行
 * {@code OVERWRITE_TARGET_ALREADY_REPLACED} 就继续走——第一条整段落地、第二条静默消失，制品被判成
 * 「部分生效」。项目口径是冲突类一律不降级：显式拒绝 + 停止 + 显示。
 *
 * <p><b>为什么归单制品而不是模组间冲突</b>：最小冲突见证要求两方互不相同且各自单独通过，
 * 同一个 id 写两次拿不出这样的见证（{@code FailureClassifier} 会把单元素集降级成
 * {@code ATTRIBUTION_UNPROVEN}）——那等于把模组写重记成我们的错。两处声明都在这一件制品里，
 * 证据是位置，所以走 {@link Attribution.SingleModArtifact}。
 *
 * <p><b>反例（唯一变量是策略）</b>：两个 Mixin 类各自 {@code @Inject} 同一个成员是合法且常见的写法
 * （appleskin 就有一个成员被两条 Mixin 各注入一次），必须照旧通过——判据只对整段替换成立。
 */
class ExclusiveSlotSelfConflictTest {

    @Test
    void twoOverwriteDeclarationsInsideOneArtifactAreRefusedWithTheSlotAndBothDeclarations() {
        LoadRefusal refusal = refusalOf(twoMixins("acme-tweaks", UmIr.InjectionStrategy.OVERWRITE));

        assertEquals("MIXIN_SLOT_EXCLUSIVE_CONFLICT", refusal.code(),
                "同一插槽两条整段替换必须带这条码，不许只记一行台账继续走");
        assertEquals(FailureKind.MOD_DEFECT, refusal.kind(),
                "两处声明都在同一件制品里：归它自己，不归模组间冲突（单元素集拿不出冲突见证）");
        assertEquals("acme-tweaks", refusal.subject(), "被拒的是这一件制品");

        String detail = refusal.detail();
        assertTrue(detail.contains(IrFixtures.MINECRAFT + "#" + IrFixtures.TICK),
                "理由必须点名槽位（类#成员），否则读的人不知道撞在哪：" + detail);
        assertTrue(detail.contains("acme-tweaksMixinA") && detail.contains("acme-tweaksMixinB"),
                "两侧都要点名（哪个 Mixin 类），不能只说「同一个模组有两条」：" + detail);
        assertTrue(detail.contains("annotation=@Overwrite"), "要点名是哪条注解撞的：" + detail);

        Attribution.SingleModArtifact attribution =
                assertInstanceOf(Attribution.SingleModArtifact.class, refusal.attribution());
        assertEquals(2, attribution.locationsInModArtifact().size(),
                "两处声明的位置都要进证据：" + attribution.locationsInModArtifact());
    }

    @Test
    void twoStackableInjectionsOnTheSameSlotStillPass() {
        MixinPreflight.Result result = new MixinPreflight().check(
                List.of(twoMixins("acme-tweaks", UmIr.InjectionStrategy.INJECT)),
                IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK)));

        MixinPreflight.Plan plan = assertInstanceOf(MixinPreflight.Result.Accepted.class, result,
                "同一个模组的两条 @Inject 打同一个成员是可以依次应用的常态，不许判成冲突").plan();
        assertEquals(2, plan.bySlot().get(IrFixtures.MINECRAFT + "#" + IrFixtures.TICK).size(),
                "两条主张都留在计划里：" + plan.bySlot());
    }

    private static LoadRefusal refusalOf(UmIr.Mod mod) {
        MixinPreflight.Result result = new MixinPreflight().check(
                List.of(mod), IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK)));
        MixinPreflight.Result.Refused refused = assertInstanceOf(MixinPreflight.Result.Refused.class, result,
                "两条排他声明撞在同一个插槽上必须拒绝，实际 " + result);
        assertEquals(1, refused.refusals().size(), "同一处撞车只该产出一条拒绝：" + refused.refusals());
        return refused.refusals().get(0);
    }

    /** 一件制品、两条 Mixin 类，各自对同一个宿主成员声明同一种策略。 */
    private static UmIr.Mod twoMixins(String modId, UmIr.InjectionStrategy strategy) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(modId + ".jar", "0".repeat(64), 128L),
                new UmIr.Identity(modId, "1.0.0", null),
                List.of(),
                List.of(new UmIr.MixinConfig(
                        modId + ".mixins.json",
                        modId + ".mixins.json",
                        "com.example.mixin",
                        true,
                        List.of(),
                        List.of(mixin(modId + "MixinA", strategy), mixin(modId + "MixinB", strategy)),
                        new UmIr.Origin("FABRIC", modId + ".mixins.json", "/mixins/0"))),
                List.of(),
                List.of());
    }

    private static UmIr.MixinClass mixin(String simpleName, UmIr.InjectionStrategy strategy) {
        return new UmIr.MixinClass(
                "com.example.mixin." + simpleName,
                "com/example/mixin/" + simpleName + ".class",
                List.of(IrFixtures.target(IrFixtures.MINECRAFT, IrFixtures.TICK, strategy)),
                new UmIr.Origin("FABRIC", "mod.mixins.json", "/mixins/" + simpleName));
    }
}
