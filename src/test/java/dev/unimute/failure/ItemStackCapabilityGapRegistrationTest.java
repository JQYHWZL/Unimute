package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * {@code ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM} 的登记与产出点必须同时在场。
 *
 * <p>为什么这条要单独钉：{@code IForgeItem#initCapabilities} 的默认实现里，潜影盒那一档打的是
 * <b>裸字符串</b> {@code "GAP ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM …"}。码表里没有它时，报表按码聚合
 * 会把它算成「未登记码」，一条真实缺口就这么消失在「其它」里；反过来，只在码表里登记、产出点仍是裸串，
 * 则是同一种病换个方向（{@code registered-only}）。所以两个方向各钉一条。
 *
 * <p><b>这条用例能验什么、不能验什么</b>：它能验「常量存在、被登记、有家族、有玩家文案」与「产出点引用的是常量
 * 而不是裸串」。它<b>不能</b>验「真拿一个潜影盒 {@code ItemStack} 问能力会打出这一行」——那要
 * {@code class_1799} / {@code class_1802} 的静态初始化，也就是要 bootstrap 过的原版注册表，
 * {@code src/test} 里起不来（{@code classInitProbe} 把这一族记作 REQUIRES-GAME）。运行期那一条留在
 * {@code src/gameTest}，本类不假装自己覆盖了它。
 */
class ItemStackCapabilityGapRegistrationTest {

    private static final String CODE = "ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM";

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));

    @Test
    void theCodeIsRegisteredAsOurOwnDebtWithAPlayerFacingLabel() {
        assertEquals(
                CODE,
                CapabilityGapCodes.Code.ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM.code(),
                "码文本由枚举名给出，不允许两套写法");

        assertTrue(CapabilityGapCodes.all().contains(CODE), "码必须在缺口登记表里：" + CODE);
        assertTrue(CapabilityGapCodes.isCapabilityGap(CODE), "它是缺口（我方债），不是拒绝：" + CODE);
        assertEquals(
                CapabilityGapCodes.Family.HOST_SIDE,
                CapabilityGapCodes.familyOf(CODE).orElseThrow(),
                "家族决定这笔债归哪一栏修：这条是宿主侧的能力缺失");
        assertEquals(
                CodeLabels.Owner.LOADER_DEBT,
                CodeLabels.require(CODE).owner().orElseThrow(),
                "归因必须是加载器自己的债——归成模组的债会让玩家去删一个正确的模组");
    }

    /**
     * 产出点方向：{@code IForgeItem} 里那一行必须引用常量，且源码里不许再出现裸串。
     *
     * <p>红在什么输入上：把 {@code initCapabilities} 里那行改回字面量（或新加一处字面量）——本用例立刻红。
     */
    @Test
    void theProductionPointReferencesTheConstantAndKeepsNoBareLiteral() throws IOException {
        Path source = ROOT.resolve("src/main/java/net/minecraftforge/common/extensions/IForgeItem.java");
        assertTrue(Files.isRegularFile(source), "产出点文件必须在：若不在了，本判据无从谈起 " + source);
        String text = Files.readString(source, StandardCharsets.UTF_8);

        assertTrue(
                text.contains("CapabilityGapCodes.Code.ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM.code()"),
                "产出点必须引用 CapabilityGapCodes 的常量，而不是自己写一遍码文本");
        assertFalse(
                text.contains("\"GAP " + CODE),
                "源码里不许再出现裸串（\"" + "GAP " + CODE + "…\"）：裸串在报表里会被算成未登记码");
    }
}
