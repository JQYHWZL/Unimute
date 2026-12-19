package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.ModConfigCodes;
import org.junit.jupiter.api.Test;

/**
 * 配置加载那四个码的**归族与产出**必须同时成立。
 *
 * <p>归族判据只有一条：**会不会单独出现在判决行上**。
 * <ul>
 *   <li>{@code MOD_CONFIG_PARSE_BROKEN} / {@code MOD_CONFIG_LOAD_FAILED} 的产出点是
 *       {@code REFUSED <码> file=… mod=…}（{@code host/ModConfigLoading.java}）⇒ 它们是**拒绝码**，
 *       必须在 {@link Refusals} 里登记、有玩家文案、进导出表；</li>
 *   <li>{@code CONFIG_LOADED} / {@code CONFIG_FILE_ABSENT} 是普通日志行 ⇒ 它们是**观测码**，
 *       在 {@link HostCodes} 里有 describe，但**不许**出现在拒绝码表里（否则「读到了」会被算成一次判决）。</li>
 * </ul>
 *
 * <p><b>两个方向都钉</b>：只钉「拒绝码登记了」会漏掉「观测码被误塞进拒绝表」这一半，
 * 而那正是「把不是判决的东西算成判决」的形态。
 */
class ModConfigCodesFamilyTest {

    private static final String PARSE_BROKEN = "MOD_CONFIG_PARSE_BROKEN";
    private static final String LOAD_FAILED = "MOD_CONFIG_LOAD_FAILED";
    private static final String LOADED = "CONFIG_LOADED";
    private static final String FILE_ABSENT = "CONFIG_FILE_ABSENT";

    @Test
    void theTwoRefusalCodesAreRegisteredRefusalsWithLabels() {
        assertTrue(Refusals.declaredCodes().contains(PARSE_BROKEN), "拒绝码必须在 Refusals 里登记：" + PARSE_BROKEN);
        assertTrue(Refusals.declaredCodes().contains(LOAD_FAILED), "拒绝码必须在 Refusals 里登记：" + LOAD_FAILED);
        assertEquals(java.util.Optional.of(CodeLabels.Owner.MOD_DEFECT),
                CodeLabels.require(PARSE_BROKEN).owner(),
                "归因是过渡处置：Owner 目前没有「玩家/整合包手改坏」这一档，暂记 MOD_DEFECT");
        assertEquals(java.util.Optional.of(CodeLabels.Owner.MOD_DEFECT),
                CodeLabels.require(LOAD_FAILED).owner());
    }

    /**
     * 人话里必须写死「配置文件不是模组提供的」这层事实——**机判，不靠人记得写**。
     *
     * <p>归因档位暂用 {@code MOD_DEFECT}（那是过渡处置），若人话里也不写清「改它的是玩家或整合包」，
     * 玩家读到的就是「这个模组坏了」，而模组什么都没错。
     */
    @Test
    void bothLabelsSayTheConfigIsNotTheModsOwnAndWhoEditsIt() {
        for (String code : new String[] {PARSE_BROKEN, LOAD_FAILED}) {
            String player = CodeLabels.require(code).player();
            assertTrue(player.contains("玩家或整合包"),
                    "人话里必须写明改它的是玩家或整合包（过渡处置的前提），实际：" + player);
            assertTrue(player.contains("不是模组自带"),
                    "人话里必须写明配置文件不是模组自带的，实际：" + player);
        }
    }

    @Test
    void theTwoObservationCodesAreHostCodesAndNotRefusals() {
        assertTrue(HostCodes.all().contains(LOADED), "观测码在 HostCodes 里：" + LOADED);
        assertTrue(HostCodes.all().contains(FILE_ABSENT), "观测码在 HostCodes 里：" + FILE_ABSENT);
        assertTrue(HostCodes.describe(LOADED).orElse("").contains("读进来并挂上"),
                "它的人话要说清配置真的生效了：" + LOADED);
        assertTrue(HostCodes.attribution(LOADED).orElse("").contains("观测"),
                "它必须是观测档（不进拒绝码表、不进缺口桶）：" + LOADED);
        assertTrue(HostCodes.describe(FILE_ABSENT).orElse("").contains("不存在"),
                "「文件不存在」是人话要说清的事实：" + FILE_ABSENT);
        assertTrue(HostCodes.attribution(FILE_ABSENT).orElse("").contains("不是拒绝"),
                "「文件不存在」不是拒绝，归因档位必须说清：" + FILE_ABSENT);
        assertTrue(!Refusals.declaredCodes().contains(LOADED),
                "观测码不许进拒绝码表——那会把「读到了」算成一次判决：" + LOADED);
        assertTrue(!Refusals.declaredCodes().contains(FILE_ABSENT),
                "观测码不许进拒绝码表：" + FILE_ABSENT);
    }

    /** 本模块只做引用：四个常量必须**逐字等于**各自那一族的 L1 常量，不许再持有一份字面量。 */
    @Test
    void theModuleConstantsPointAtTheirFamiliesInsteadOfRepeatingLiterals() {
        assertEquals(Refusals.MOD_CONFIG_PARSE_BROKEN, ModConfigCodes.MOD_CONFIG_PARSE_BROKEN);
        assertEquals(Refusals.MOD_CONFIG_LOAD_FAILED, ModConfigCodes.MOD_CONFIG_LOAD_FAILED);
        assertEquals(HostCodes.CONFIG_LOADED, ModConfigCodes.CONFIG_LOADED);
        assertEquals(HostCodes.CONFIG_FILE_ABSENT, ModConfigCodes.CONFIG_FILE_ABSENT);
    }
}
