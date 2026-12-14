package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * SRG 形态裸名（{@code m_XXXXXX_}）必须先过 SRG→intermediary 表，再进宿主成员表。
 *
 * <p>来由：模组的 refmap 把裸名映射到 **SRG 名**，而宿主成员表里是 intermediary 名。不过这张表，
 * 「名字在、我们看不见」就会被记成「成员不存在」——归因直接指向模组，而模组是对的。
 *
 * <p>只有 {@code m_} 形态过表：别的裸名（{@code tick}）不是 SRG 名，送进表里只会靠巧合命中。
 * 查不到与多条也是两件事：查不到照实说「查过 SRG 表但表里没有」，多条由调用方记
 * {@code TARGET_MEMBER_AMBIGUOUS} 并列出候选——**不挑第一个**。
 */
class BareNameSrgProjectionTest {

    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String HOST = "bench.Host";

    @Test
    void anSrgBareNameIsProjectedToItsIntermediaryMember() throws java.io.IOException {
        // 取表走**产品默认入口**（MappingTables.find），不在用例里用开发开关绕过去：
        // 「测试走的路 == 产品走的路」这件事本身要可机判。
        assertNotNull(dev.unimute.preflight.host.MappingTables.find("srg-intermediary-"),
                "产品默认入口取不到 srg-intermediary 表——那是产品侧的取表问题，不许在用例里绕过");
        List<String> candidates = BareNameExpansion.projectSrgBareName("m_104399_");

        assertFalse(candidates.isEmpty(),
                "m_104399_ 是 SRG 名，SRG→intermediary 表里必须有它（表 = libs/maps/srg-intermediary-*.tiny）；"
                        + "本次取表状态 " + tableState());
        assertTrue(candidates.stream().anyMatch(candidate -> candidate.startsWith("method_")),
                "投影结果必须是 intermediary 形态的成员名：" + candidates);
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
    private static String tableState() throws java.io.IOException {
        var resolution = dev.unimute.preflight.host.MappingTables.find("srg-intermediary-");
        String where = resolution instanceof dev.unimute.preflight.host.MappingTables.Resolution.Hit hit
                ? hit.found().label()
                : resolution.toString();
        return where + " source=" + dev.unimute.preflight.host.MappingTables.source()
                + " sharedPresent=" + dev.unimute.convert.SrgMapping.shared().isPresent()
                + " repoRoot=" + System.getProperty("unimute.repoRoot");
    }
}
