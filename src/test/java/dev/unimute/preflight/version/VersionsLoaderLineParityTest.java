package dev.unimute.preflight.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.MappingProfile;
import dev.unimute.versions.Versions;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * `Versions.loaderLines(loader)` 与 `ProfileSpecs.loaderLines(loader)` **逐行相同**（不一致即红）。
 *
 * <p>这条是「版本线只有一份数据」在**消费方**这一侧的判据：`Versions` 是产品实际读的那个入口，
 * `ProfileSpecs` 是数据入口。两者行的条数、次序、每一行的两个字段都必须一模一样——
 * 差一行就说明中间有人加了过滤、去重、兜底或默认值，而那种差异在报表上永远看不出来。
 *
 * <p>两个方向都查：
 *
 * <ul>
 *   <li>档案有线的加载器 → 两侧逐行相等；</li>
 *   <li>档案里声明了但一行都没有（`fabric` 这类编号不编码 MC 版本的）→ `Versions` **响亮拒绝**，
 *       不许把空表当正常结果交给调用方。</li>
 * </ul>
 */
class VersionsLoaderLineParityTest {

    private static final List<String> CODED_LOADERS = List.of("forge", "neoforge");

    @Test
    void versionsServesExactlyTheLinesTheProfileDataHolds() {
        for (String loader : CODED_LOADERS) {
            List<String> declared = ProfileSpecs.loaderLines(loader).stream()
                    .map(line -> loader + " " + line.line() + "->" + line.minecraftVersion())
                    .toList();
            List<String> served = Versions.loaderLines(loader).stream()
                    .map(line -> line.loader() + " " + line.line() + "->" + line.minecraft())
                    .toList();
            assertEquals(declared, served,
                    "Versions 必须逐行照搬档案（条数、次序、两个字段都算），" + loader + " 两侧不一致");
        }
    }

    @Test
    void theServedRowsCarryTheLoaderTheyWereAskedFor() {
        for (String loader : CODED_LOADERS) {
            for (Versions.Line line : Versions.loaderLines(loader)) {
                assertEquals(loader, line.loader(), "行上的加载器名必须是调用方问的那个，不许张冠李戴");
            }
        }
    }

    @Test
    void aLoaderWithoutAnyLineIsRefusedLoudlyInsteadOfServedAsEmpty() {
        // fabric 在档案里声明了，但编号不编码 MC 版本 → knownLines 是空数组。
        // 空表不许静默交给调用方：调用方拿到空表会以为「这一版没有版本约束」，而真相是「这条线不存在」。
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> Versions.loaderLines("fabric"));
        assertTrue(refused.getMessage().contains("fabric"), "拒绝理由要点名是哪个加载器：" + refused.getMessage());
        assertTrue(refused.getMessage().contains(Versions.LINES_SOURCE),
                "拒绝理由要说清数据来自哪儿，否则读者不知道去改哪份档案：" + refused.getMessage());
    }
}
