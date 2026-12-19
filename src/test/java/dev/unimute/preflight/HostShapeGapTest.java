package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 「成员只存在于补丁后的宿主」必须记我方的债，不许落回「目标成员未解析」。
 *
 * <p><b>这一档为什么危险</b>：模组的字节码是按打过 Forge 补丁的客户端编的，{@code getCapability} 这类成员
 * 只存在于补丁后的宿主；我们的宿主是原版加垫片。它解析不到时的形态，与「模组把成员名写错了」一模一样，
 * 而两者的归因相反——按 {@code MIXIN_TARGET_MEMBER_UNRESOLVED} 记账，等于把我们的债记到模组头上。
 *
 * <p><b>判据在哪</b>：{@code inject/patch/ForgeVanillaPatchTable} 逐行带着「上游补丁段」与「原版字节里没有它」
 * 两份证据；本用例用的是它表里真实存在的两条（{@code class_1297#getCapability}）。
 *
 * <p><b>反例（唯一变量是成员名）</b>：同一个类上另一个既不在宿主、也不在补丁表里的成员，必须照旧走
 * 「成员未解析」——只做正例等于把判据钉成常量，那样任何名字都会被我们揽成自己的债。
 */
class HostShapeGapTest {

    private static final String ENTITY = "net.minecraft.class_1297";
    private static final String CAPABILITY = "getCapability"
            + "(Lnet/minecraftforge/common/capabilities/Capability;)"
            + "Lnet/minecraftforge/common/util/LazyOptional;";

    @Test
    void aMemberThatOnlyThePatchedHostCarriesIsOurDebtAndSaysWhichShapeWasGivenUp() {
        LoadRefusal refusal = refusalOf(CAPABILITY);

        assertEquals(CapabilityGapCodes.Code.MIXIN_TARGET_HOST_SHAPE_ABSENT.code(), refusal.code(),
                "补丁后宿主才有的成员必须换成专属码，不许留在「目标成员未解析」那一档");
        assertTrue(CapabilityGapCodes.isCapabilityGap(refusal.code()),
                "这是我们的债：它要进缺口桶，而不是被记成模组缺陷");
        String detail = refusal.detail();
        assertTrue(detail.contains(ENTITY + "#getCapability"),
                "理由要点名目标类与成员原文：" + detail);
        assertTrue(detail.contains("@Overwrite") || detail.contains("Forge"),
                "理由要说明这是补丁后的宿主形状，读的人才知道该去装什么：" + detail);
        assertTrue(detail.contains("ICapabilityProvider") || detail.contains("补丁"),
                "理由要带上游补丁来源（哪一层补上了它）：" + detail);
    }

    @Test
    void aMemberThatIsInNeitherTheHostNorThePatchTableKeepsTheMemberCode() {
        LoadRefusal refusal = refusalOf("definitelyNotAForgeMember()V");

        // 夹具注册表的覆盖度是 UNKNOWN，所以这里是成员级的「我们没证」那一档而不是「成员不存在」——
        // 要断言的是「它留在成员级那一族」，不是哪一个具体值（具体值由覆盖度决定，与本题无关）。
        assertTrue(refusal.code().startsWith("MIXIN_TARGET_MEMBER"),
                "补丁表里没有的名字仍走成员级那一档，不许被我们揽成「宿主形状差异」：" + refusal.code()
                        + " / " + refusal.detail());
        assertFalse(detailMentionsHostShape(refusal),
                "只有补丁表命中的成员才许进这一档：" + refusal.detail());
    }

    private static boolean detailMentionsHostShape(LoadRefusal refusal) {
        return refusal.detail().contains(CapabilityGapCodes.Code.MIXIN_TARGET_HOST_SHAPE_ABSENT.code());
    }

    private static LoadRefusal refusalOf(String member) {
        UmIr.Mod mod = IrFixtures.mod("shapeGapMod",
                List.of(IrFixtures.target(ENTITY, member, UmIr.InjectionStrategy.INJECT)));
        MixinPreflight.Result result = new MixinPreflight().check(
                List.of(mod), IrFixtures.registryContaining(IrFixtures.slot(IrFixtures.MINECRAFT, IrFixtures.TICK)));
        MixinPreflight.Result.Refused refused = assertInstanceOf(MixinPreflight.Result.Refused.class, result,
                "目标解析不到时必须带码拒绝，实际 " + result);
        assertEquals(1, refused.refusals().size(), "一处目标只该产出一条拒绝：" + refused.refusals());
        return refused.refusals().get(0);
    }
}
