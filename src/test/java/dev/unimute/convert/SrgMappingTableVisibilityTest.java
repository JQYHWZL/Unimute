package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import dev.unimute.preflight.host.MappingTables;
import org.junit.jupiter.api.Test;

/**
 * 取表的<b>两个入口必须给同一答案</b>：{@code MappingTables.find(...)} 找得到 ⟺ {@code SrgMapping.shared()} 非空。
 *
 * <p>来由是一次真红：用例里 `find("srg-intermediary-")` 非空（断言过了），而 `SrgMapping.shared()`
 * 却是空——同一进程、同一份表，两个入口给出不同结论。这种不一致会让所有依赖 SRG 的路径在真机上也不成立，
 * 而症状是「表在仓里、产品一次也没读它」。
 *
 * <p>失败时把两处 {@code find} 的结局与 {@code shared()} 是否为空一起打进断言消息，便于一次分清是
 * 「记忆化把空缓存住了」还是「两条表可见性不一致」。
 */
class SrgMappingTableVisibilityTest {

    @Test
    void findAndSharedAgreeOnTheSameTables() throws Exception {
        Object mojmapSrg = MappingTables.find("mojmap-srg-");
        Object srgIntermediary = MappingTables.find("srg-intermediary-");
        boolean findSeesBoth = mojmapSrg instanceof MappingTables.Resolution.Hit
                && srgIntermediary instanceof MappingTables.Resolution.Hit;

        assertEquals(findSeesBoth, SrgMapping.shared().isPresent(),
                "两个取表入口必须一致：mojmapSrg=" + describe(mojmapSrg)
                        + " srgIntermediary=" + describe(srgIntermediary)
                        + " sharedPresent=" + SrgMapping.shared().isPresent());
        assertNotNull(mojmapSrg, "find 不许返回 null");
    }

    private static String describe(Object resolution) {
        if (resolution instanceof MappingTables.Resolution.Hit hit) {
            return "Hit(" + hit.found().label() + ")";
        }
        return resolution == null ? "null" : resolution.getClass().getSimpleName();
    }
}
