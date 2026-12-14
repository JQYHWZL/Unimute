package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.SrgMapping;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.host.MappingTables;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Opcodes;

/**
 * SRG 形态裸名（{@code m_XXXXXX_}）必须先过 SRG→intermediary 表，再进宿主成员表。
 *
 * <p>来由：模组的 refmap 把裸名映射到 **SRG 名**，而宿主成员表里是 intermediary 名。不过这张表，
 * 「名字在、我们看不见」就会被记成「成员不存在」——归因直接指向模组，而模组是对的。
 *
 * <p>只有 {@code m_} 形态过表：别的裸名（{@code tick}）不是 SRG 名，送进表里只会靠巧合命中。
 * 查表有<b>三态</b>，各自结局不同：<b>有候选</b>（1 条用、多条记 {@code TARGET_MEMBER_AMBIGUOUS}，不挑第一个）、
 * <b>表里没有这个名字</b>（照实说「查过 SRG 表」）、<b>表这一次不可用</b>（带码记我方债，
 * **不许**折成「成员不存在」）。
 */
class BareNameSrgProjectionTest {

    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String HOST = "bench.Host";

    @Test
    void anSrgBareNameIsProjectedToItsIntermediaryMember() throws java.io.IOException {
        // 取表走**产品默认入口**（MappingTables.find），不在用例里用开发开关绕过去：
        // 「测试走的路 == 产品走的路」这件事本身要可机判。
        assertNotNull(MappingTables.find("srg-intermediary-"),
                "产品默认入口取不到 srg-intermediary 表——那是产品侧的取表问题，不许在用例里绕过");
        SrgMapping.BareLookup lookup = BareNameExpansion.projectSrgBareName("m_104399_");

        assertTrue(lookup instanceof SrgMapping.BareLookup.Candidates,
                "表可用且 m_104399_ 是 SRG 名，结局必须是「有候选」，不许是「表里没有」或「表不可用」；"
                        + "本次取表状态 " + tableState() + " 实际结局 " + lookup);
        List<String> candidates = ((SrgMapping.BareLookup.Candidates) lookup).members();
        assertTrue(candidates.stream().anyMatch(candidate -> candidate.startsWith("method_")),
                "投影结果必须是 intermediary 形态的成员名：" + candidates);
    }

    /**
     * 表里没有这个名字 = 「查到了空」，与「表这一次不可用」是两件事：前者可以照实说，后者要带码记我方债。
     *
     * <p>红的形态：把零候选和不可用折成同一个值（那样这条与下一条必有一条红）。
     */
    @Test
    void aNameTheTableDoesNotHaveIsNotTheSameAsAnUnavailableTable() {
        SrgMapping.BareLookup lookup = BareNameExpansion.projectSrgBareName("m_99999999_");
        assertTrue(lookup instanceof SrgMapping.BareLookup.NotInTable,
                "表可用时，表里没有的名字必须回「表里没有它」，不是「表不可用」也不是「有候选」；"
                        + "本次取表状态 " + tableState() + " 实际结局 " + lookup);
    }

    /**
     * 表不可用那一态：<b>必须带码出去</b>，不许静默给空。
     *
     * <p>红在什么输入上：把 {@code libs/maps} 移出可达范围（这里用「仓库根指到不存在的目录 +
     * 表目录指到不存在的位置」模拟发行物缺表），走 product 默认入口时若还回「名字不在表里」或空列表，
     * 这条就红——那正是把我们的视野缺口写成「成员不存在」的形态。
     */
    @Test
    void anUnavailableTableIsReportedWithItsOwnCode(@TempDir Path directory) {
        String repoRoot = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        String mapsDir = System.getProperty(MappingTables.DIR_PROPERTY);
        try {
            System.setProperty(MappingTables.REPO_ROOT_PROPERTY, directory.resolve("no-repo").toString());
            System.setProperty(MappingTables.DIR_PROPERTY, directory.resolve("no-maps").toString());
            SrgMapping.resetForTest();
            MappingTables.resetForTest();

            SrgMapping.BareLookup lookup = BareNameExpansion.projectSrgBareName("m_104399_");

            assertTrue(lookup instanceof SrgMapping.BareLookup.TableUnavailable,
                    "取不到表时结局必须是「表不可用」，不许折成「表里没有这个名字」：" + lookup);
            assertEquals(CapabilityGapCodes.Code.SRG_PROJECTION_UNAVAILABLE.code(),
                    ((SrgMapping.BareLookup.TableUnavailable) lookup).code(),
                    "「表不可用」必须带登记过的缺口码，下游才记得成我方债而不是模组的问题");
        } finally {
            restore(MappingTables.REPO_ROOT_PROPERTY, repoRoot);
            restore(MappingTables.DIR_PROPERTY, mapsDir);
            SrgMapping.resetForTest();
            MappingTables.resetForTest();
        }
    }

    @Test
    void onlyTheSrgSpellingGoesThroughTheTable() {
        assertTrue(BareNameExpansion.isSrgBareName("m_104399_"), "m_XXXXXX_ 是 SRG 形态");
        assertFalse(BareNameExpansion.isSrgBareName("tick"),
                "普通裸名不是 SRG 名，过表只会靠巧合命中——这一格必须为假");
        assertFalse(BareNameExpansion.isSrgBareName("method_2861"),
                "intermediary 名不该再过 SRG 表（否则会二次投影）");
    }

    @Test
    void aBareNameTheSrgTableDoesNotKnowSaysSoInTheRefusal() {
        InjectionPlanResult result = new InjectionPlanParser().parse(
                MixinFixture.of("com.example.mixin.SrgBareNameProbe")
                        .targets(HOST)
                        .handler("onTick", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, INJECT,
                                elements -> elements.selectors("m_99999999_").at("HEAD"))
                        .build(),
                TargetMethodInventory.of(Map.of(HOST, Set.of("tick()V"))));
        List<InjectionRejection> rejections = result instanceof InjectionPlanResult.Rejected rejected
                ? rejected.rejections()
                : ((InjectionPlanResult.Accepted) result).rejections();

        assertTrue(rejections.stream().anyMatch(rejection -> rejection.reason().contains("查过 SRG 表")),
                "表里没有这条 SRG 名时必须说清「查过 SRG 表」，不许只说「成员不存在」：" + rejections);
    }

    /**
     * 取表这一步到底落在了哪儿：红了要能一句话分开「表里没有这个名字」与「这一回根本没取到表」。
     *
     * <p>两种结局在「候选为空」这一个断言上长得一模一样，而处置完全相反——前者是产品判据/表数据的事，
     * 后者是这一趟根本没看到表。
     */
    private static String tableState() {
        try {
            MappingTables.Resolution resolution = MappingTables.find("srg-intermediary-");
            String where = resolution instanceof MappingTables.Resolution.Hit hit
                    ? hit.found().label()
                    : resolution.toString();
            return where + " source=" + MappingTables.source()
                    + " shared=" + SrgMapping.shared().isPresent()
                    + " repoRoot=" + System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        } catch (java.io.IOException unreadable) {
            return "取表抛出 " + unreadable;
        }
    }

    private static void restore(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }
}
