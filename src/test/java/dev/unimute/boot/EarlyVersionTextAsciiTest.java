package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.SplashText;
import org.junit.jupiter.api.Test;

/**
 * 早期路径只许 ASCII：版本串会被**烤进启动屏的 PNG**（{@code BrandPack} → {@link SplashText#requireAscii}），
 * 混进一个非 ASCII 字符就是拒绝启动。
 *
 * <h2>真实事故</h2>
 *
 * <p>「无版本产物」那条诊断尾部用了 U+00B7（中点 `·`，字节 {@code 302 267}）作分隔符，
 * 于是它自己被 ASCII 闸门判成 {@code UI_EARLY_TEXT_NOT_ASCII}：
 *
 * <pre>
 * UNIMUTE_LAUNCH_REFUSED code=INTERNAL_DEFECT … UI_EARLY_TEXT_NOT_ASCII:
 *   早期上屏文案出现非 ASCII（加载屏纹理版本串）：
 *   「Unimute 0.0.0-unversioned (1.20.1) - unknown · no packaged version or build stamp」
 * </pre>
 *
 * <p>很讽刺也很典型：**「这份产物没有版本」这条诊断，用它自己的分隔符把启动拒了**；
 * 而且只有无版本产物会红（发行件带 {@code Implementation-Version}，不走那一支），所以它躲过了平时所有验证。
 *
 * <h2>判据</h2>
 *
 * <p>不是「改宽松」而是「改字符串」：分隔符换成 ASCII（`/`），闸门一个字不动。
 * 三条用例：①无版本标题逐字符 ASCII 且来源那一截仍在；②有真实版本的标题同样 ASCII；
 * ③**原来那个中点必须仍然被闸门拒**——证明闸门没被放宽，也证明这条用例真的在测东西。
 */
class EarlyVersionTextAsciiTest {

    @Test
    void anUnversionedTitleIsAsciiAndStillSaysWhatIsMissing() {
        assertEquals(BuildStamp.UNVERSIONED, BuildStamp.version(),
                "前提不成立：测试 JVM 里已经有包内清单了，这条用例造不出「无版本」那一态");
        String previous = System.getProperty("minecraft.launcher.version");
        try {
            System.clearProperty("minecraft.launcher.version");
            String text = UnimuteEntry.versionString("1.20.1");
            requireAscii(text);
            // 换分隔符不许把来源那一截弄丢：只换了分隔符，内容照旧。
            assertTrue(text.contains(UnimuteEntry.versionNote(true, BuildStamp.current().source())),
                    "换 ASCII 分隔符之后来源那一截不见了: " + text);
            // 烤纹那条路用的就是这一个闸门，它必须放行。
            SplashText.requireAscii("加载屏纹理版本串", text);
        } finally {
            restore(previous);
        }
    }

    @Test
    void aPackagedTitleIsAsciiToo() {
        String previous = System.getProperty("minecraft.launcher.version");
        try {
            System.setProperty("minecraft.launcher.version", "0.9.9");
            String text = UnimuteEntry.versionString("1.20.1");
            // 期望值由产品同一条规则推导（本进程产物自己的 manifest 优先、属性只兜底），不把串写死：
            // 发行件上这条用例读到的就是 manifest 里那一版，写死 0.9.9 会在那种树上假红。
            String expectedVersion =
                    BuildStamp.UNVERSIONED.equals(BuildStamp.version()) ? "0.9.9" : BuildStamp.version();
            assertTrue(text.contains(expectedVersion),
                    "标题里必须出现本次要显示的版本（取其来源规则见 BuildStamp），实际: " + text);
            requireAscii(text);
            SplashText.requireAscii("加载屏纹理版本串", text);
        } finally {
            restore(previous);
        }
    }

    @Test
    void theSeparatorThatBrokeTheLaunchIsStillRejectedByTheGate() {
        // 事故原文（含 U+00B7）。闸门必须仍然拒它——否则「早期只许 ASCII」这条就被这次修复悄悄放宽了。
        String asRefused = "Unimute 0.0.0-unversioned (1.20.1) - unknown \u00B7 no packaged version or build stamp";
        assertThrows(IllegalStateException.class,
                () -> SplashText.requireAscii("加载屏纹理版本串", asRefused),
                "闸门放过了含中点的版本串——那不是修复，是把判据挪开了");
    }

    /** 逐字符的 ASCII 判据：点名第几个字符、它的码位、以及整条原文。 */
    private static void requireAscii(String text) {
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            assertTrue(value <= 0x7F, "第 " + index + " 个字符不是 ASCII（U+"
                    + String.format(java.util.Locale.ROOT, "%04X", (int) value) + "），整条: " + text);
        }
    }

    private static void restore(String previous) {
        if (previous == null) {
            System.clearProperty("minecraft.launcher.version");
        } else {
            System.setProperty("minecraft.launcher.version", previous);
        }
    }
}
