package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.RefMap;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.preflight.host.MappingProfile;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 成员名三跳全空时的结局：**不编名字**，并且那一行自证要能把三种「没翻到」分开。
 *
 * <p>为什么这三档必须分开：{@code requested=0} 是接线没生效；{@code refmap-absent} 是连表都没拿到；
 * {@code refmap-nokey} 是表读了、里面没这个名字；{@code srg-miss}/{@code mojmap-miss} 是后两跳各自的账。
 * 折成一个数，「我们没取到表」就会被读成「表里查到了没有」——那正是把我们的视野缺口记到模组头上的老路。
 *
 * <p>点级拒绝由注入台账的另一侧承担（{@code InjectionEngine} 按 {@code TARGET_MEMBER_NOT_INDEXED} /
 * {@code TARGET_MEMBER_UNRESOLVED} 落一行 {@code Status.REFUSED}），这里证明的是**这一层不许自造名字**：
 * 返回空，下游才有机会把「三张表都试过」如实写出来。
 */
class HostMemberProjectionThreeTableMissTest {

    private static final String MIXIN = "net/example/mixin/SoundAccessor";
    private static final String TARGET = "net/minecraft/class_1234";
    private static final String FIELD_DESCRIPTOR = "Lnet/minecraft/class_3414;";

    @Test
    void tripleMissIsVisibleAndNeverInventsAName() {
        TargetNameTranslation translation = HostNamespaceTranslation.forHost(Map.of(), Map.of());

        Optional<String> translated =
                translation.translateMemberName(MIXIN, TARGET, "closeSound", FIELD_DESCRIPTOR);

        assertTrue(translated.isEmpty(), "三张表都翻不出来时不许编一个默认名字——下游要据此拒绝该注入点");
        String line = HostNamespaceTranslation.memberProjectionLine();
        assertTrue(line.contains("requested=1"), line);
        assertTrue(line.contains("translated=0"), line);
        assertTrue(line.contains("not-covered=1"), line);
        assertTrue(line.contains("refmap-absent=1"), "这个混合类没有表：与「表里有但没有这个名字」必须分开");
        assertTrue(line.contains("refmap-nokey=0"), line);
        assertTrue(line.contains("srg-miss=1"), "SRG 这一跳的账要单独有数");
        assertTrue(line.contains("mojmap-miss=1"), "mojmap↔intermediary 这一跳的账要单独有数");
    }

    @Test
    void aPresentTableWithoutTheKeyIsADifferentKindOfMiss() throws Exception {
        RefMap map = RefMap.parse(
                """
                { "mappings": { "%s": { "openSound": "f_1_:Lnet/minecraft/class_3414;" } } }
                """.formatted(MIXIN).getBytes(StandardCharsets.UTF_8),
                Optional.empty(),
                MappingProfile.minecraft1201());
        TargetNameTranslation translation = HostNamespaceTranslation.forHost(Map.of(), Map.of(MIXIN, map));

        Optional<String> translated =
                translation.translateMemberName(MIXIN, TARGET, "closeSound", FIELD_DESCRIPTOR);

        assertTrue(translated.isEmpty(), "表里没有这个名字：不许拿同表里另一条来顶");
        String line = HostNamespaceTranslation.memberProjectionLine();
        assertTrue(line.contains("refmap-nokey=1"), line);
        assertTrue(line.contains("refmap-absent=0"), line);
        assertTrue(line.contains("not-covered=1"), line);
    }
}
