package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.gametest.BootstrappedGameTest;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.class_1799;
import net.minecraft.class_1802;
import net.minecraftforge.common.extensions.IForgeItem;
import org.junit.jupiter.api.Test;

/**
 * 潜影盒 {@code ItemStack} 问能力时，{@code ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM} 这一行必须真的打出来。
 *
 * <p><b>这条为什么在 {@code src/gameTest} 而不在 {@code src/test}</b>：要构造 {@code class_1799}
 * 就得先初始化 {@code class_1802}（Items）与 {@code class_7923}（Registries），那是 bootstrap 过的原版注册表，
 * {@code src/test} 里起不来（{@code classInitProbe} 把这一族记作 REQUIRES-GAME）。所以：
 *
 * <ul>
 *   <li>{@code src/test/java/dev/unimute/failure/ItemStackCapabilityGapRegistrationTest} 钉<b>登记面</b>与
 *       <b>产出点引用的是常量而非裸串</b>（CI 的 {@code build} 跑它）；</li>
 *   <li>本类钉<b>真机那一行</b>——对象是真原版 {@code ItemStack}，不经过任何桩。它<b>不在</b> CI {@code build}
 *       的任务图里，只在 {@code gameTest} job 里跑。</li>
 * </ul>
 *
 * <p>反向那一条用 {@code class_1799.field_8037}（EMPTY）：空气不是潜影盒，同一条调用<b>不许</b>打缺口行——
 * 否则「凡问能力都报缺口」也会绿，那就把判据变成了常量。
 */
class ItemStackCapabilityGapGameTest extends BootstrappedGameTest {

    private static final String SHULKER_BOX_ITEM = "class_1802.field_8545";

    @Test
    void aShulkerBoxStackReportsTheCapabilityGapWithItsCode() {
        IForgeItem item = (IForgeItem) class_1802.field_8545;
        class_1799 stack = new class_1799(class_1802.field_8545);

        String printed = captureStdout(() -> assertNull(
                item.initCapabilities(stack, null),
                "我们没有 ShulkerItemStackInvWrapper：这一档必须返回 null 并留痕，不许返回一个假 provider"));

        assertTrue(
                printed.contains("GAP ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM"),
                "潜影盒问能力必须打出带码的缺口行（码来自 CapabilityGapCodes 常量）：本次输出=" + printed);
        assertTrue(
                printed.contains("surface=ITEMSTACK_CAPABILITY"),
                "缺口行必须点名是哪一面能力，否则读报表的人分不出是「能力没做」还是「物品没认出来」：" + printed);
        assertTrue(
                printed.contains(SHULKER_BOX_ITEM) || printed.contains("shulker"),
                "缺口行必须点名是哪种潜影盒：" + printed);
    }

    @Test
    void anEmptyStackReportsNothing() {
        IForgeItem item = (IForgeItem) class_1799.field_8037.method_7909();

        String printed = captureStdout(() -> item.initCapabilities(class_1799.field_8037, null));

        assertFalse(
                printed.contains("ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM"),
                "空气不是潜影盒：同一条调用不许报这个缺口，否则「凡问能力都报缺口」也会绿：" + printed);
        assertEquals("", printed.trim(), "非潜影盒这一档本就不该往上打任何东西：" + printed);
    }

    private static String captureStdout(Runnable call) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            call.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }
}
