package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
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

    @BeforeAll
    static void pointAtRepositoryTables() {
        // 产品里这两张表从 classpath 读；用例里没有发行物，用显式开发开关指到仓库的 libs/maps。
        Path maps = Path.of("libs", "maps").toAbsolutePath();
        if (Files.isDirectory(maps)) {
            System.setProperty("unimute.mapsDir", maps.toString());
        }
    }

    @Test
    void anSrgBareNameIsProjectedToItsIntermediaryMember() {
        List<String> candidates = BareNameExpansion.projectSrgBareName("m_104399_");

        assertFalse(candidates.isEmpty(),
                "m_104399_ 是 SRG 名，SRG→intermediary 表里必须有它（表 = libs/maps/srg-intermediary-*.tiny）");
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
                                elements -> elements.selectors("m_99999999_").atElement("HEAD", "value", 1))
                        .build(),
                TargetMethodInventory.of(Map.of(HOST, Set.of("tick()V"))));
        List<InjectionRejection> rejections = result instanceof InjectionPlanResult.Rejected rejected
                ? rejected.rejections()
                : ((InjectionPlanResult.Accepted) result).rejections();

        assertTrue(rejections.stream().anyMatch(rejection -> rejection.reason().contains("查过 SRG 表")),
                "表里没有这条 SRG 名时必须说清「查过 SRG 表」，不许只说「成员不存在」：" + rejections);
    }
}
