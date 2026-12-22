package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.SoftProbe;
import dev.unimute.failure.SoftProbeShapes;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 反向用例（防误用）：<b>真正的「声明了但没实现」不许被 SOFT_PROBE 吞掉</b>。
 *
 * <p>形态是探测、目标却在我们的命名空间里——这类必须回到「我方债」那条老路上。
 * 这条用例和 {@link SoftProbeMixinShapesTest} 是同一变量的两个方向：只做探测那一侧，
 * 判据就会变成「永远记探测」的常量。
 */
class SoftProbeReverseCaseTest {

    private static final String VANILLA_TARGET = "net.minecraft.world.level.Level";
    private static final String VANILLA_MEMBER = "tickWorld()V";

    /**
     * 目标是原版类、上游有它、我们没解析到：{@code @Pseudo} + {@code require=0} 都不构成挡箭牌。
     */
    @Test
    void pseudoOnAVanillaTargetWeLackIsStillADebt() {
        UmIr.Mod mod = IrFixtures.mod("examplemod",
                List.of(IrFixtures.target(VANILLA_TARGET, VANILLA_MEMBER, UmIr.InjectionStrategy.INJECT, 0)),
                true);
        UmIr.Mod optional = new UmIr.Mod(mod.umirVersion(), mod.sourceLoader(), mod.side(), mod.artifact(),
                mod.mod(), mod.entrypoints(),
                mod.mixins().stream()
                        .map(config -> new UmIr.MixinConfig(
                                config.configId(),
                                config.configEntry(),
                                config.packageName(),
                                config.required(),
                                config.ignoredKeys(),
                                config.mixins().stream().map(UmIr.MixinClass::asOptional).toList(),
                                config.origin()))
                        .toList(),
                mod.dependencies(), mod.unmappedDeclarations());

        MixinPreflight.Result result = new MixinPreflight().check(List.of(optional),
                IrFixtures.registryContaining(Set.of()));

        MixinPreflight.Result.Refused refused = assertInstanceOf(MixinPreflight.Result.Refused.class, result,
                "目标原版类上游有它：这是我们没实现/没映射，必须带码拒或记债，不许记成探测");
        assertTrue(refused.refusals().get(0).code().contains("MIXIN_"), refused.refusals().get(0).code());
    }

    /** 判据层的同一条规则：我们的命名空间 + 上游有它 = REAL_GAP，与「摸到一条 @Pseudo」无关。 */
    @Test
    void decisionTableNeverShieldsOurOwnNamespaces() {
        assertEquals(SoftProbeShapes.Decision.REAL_GAP,
                SoftProbeShapes.decideProbe(SoftProbe.Family.GAME, SoftProbeShapes.Upstream.PRESENT));
        assertEquals(SoftProbeShapes.Decision.REAL_GAP,
                SoftProbeShapes.decideProbe(SoftProbe.Family.LOADER_SHIM, SoftProbeShapes.Upstream.PRESENT));
        assertEquals(SoftProbeShapes.Decision.UNKNOWN,
                SoftProbeShapes.decideProbe(SoftProbe.Family.GAME, SoftProbeShapes.Upstream.NO_EVIDENCE),
                "没有上游证据时记 UNKNOWN：既不默认按我方债，也不默认当探测");
    }
}
