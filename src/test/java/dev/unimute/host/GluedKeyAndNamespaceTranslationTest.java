package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 「请求名在另一个命名空间」这一事实的翻译，两半各自钉死：
 *
 * <ol>
 *   <li><b>粘着描述符的 SRG 字段键</b>：{@code f_120559_Lnet/minecraft/client/Minecraft;}（SRG 字段名 +
 *       紧跟的类型描述符，无分隔符）在成员名翻译这一层要拆开成名字与描述符再投影——
 *       不拆开时整串被当成字段名本身，refmap / SRG 全局名表 / 成员表三跳全空，
 *       BadOptimizations 的 {@code MixinTutorial} 就这么被记成「宿主没有这个字段」；</li>
 *   <li><b>mojmap 类名 → intermediary</b>：embeddium 的类按 mojmap 写原版类
 *       （{@code net.minecraft.network.chat.Component}），宿主索引是 intermediary
 *       （{@code class_2561}）——请求名先按表翻一格，翻得出就继续，翻不出再按原样拒绝。</li>
 * </ol>
 */
class GluedKeyAndNamespaceTranslationTest {

    private static final String TUTORIAL = "net/minecraft/client/tutorial/Tutorial";

    private static final String TUTORIAL_INTERMEDIARY = "net/minecraft/class_1156";

    private static final String COMPONENT = "net/minecraft/network/chat/Component";

    private static final String COMPONENT_INTERMEDIARY = "net/minecraft/class_2561";

    private static final String SRG_FIELD = "f_120559_";

    private static final String INTERMEDIARY_FIELD = "field_5645";

    @AfterEach
    void reset() {
        ModByteProjection.resetForTest();
        System.clearProperty(ModByteProjection.SETTING_PROPERTY);
    }

    @Test
    void aGluedSrgFieldKeyIsSplitAndProjectedToTheHostMember() throws IOException {
        installTables();

        Optional<String> projected = HostNamespaceTranslation
                .forHost(Map.of(), Map.of())
                .translateMemberName("me/example/MixinTutorial", TUTORIAL_INTERMEDIARY,
                        SRG_FIELD + "Lnet/minecraft/client/Minecraft;", "");

        assertEquals(Optional.of(INTERMEDIARY_FIELD), projected,
                "粘着描述符的整串不许被当成字段名本身：拆开成名字与描述符后再投影，"
                        + SRG_FIELD + " 才能到宿主表里的 " + INTERMEDIARY_FIELD);
    }

    @Test
    void aMojmapClassNameTranslatesToTheHostNamespace() throws IOException {
        installTables();

        assertEquals(Optional.of(COMPONENT_INTERMEDIARY),
                ModByteProjection.projectedClassName(COMPONENT),
                "embeddium 形态：制品按 mojmap 写的原版类，宿主索引是 intermediary，按表翻一格");
        assertEquals(Optional.of(TUTORIAL_INTERMEDIARY),
                ModByteProjection.projectedClassName(TUTORIAL), "同表其它类同理");
    }

    @Test
    void anIntermediaryClassNameTranslatesBackToTheSourceNamespace() throws IOException {
        installTables();

        assertEquals(Optional.of(TUTORIAL),
                ModByteProjection.projectedClassName(TUTORIAL_INTERMEDIARY),
                "反向也要通：intermediary 请求名、宿主是 mojmap 时走表的逆映射");
    }

    @Test
    void aNameOutsideTheTablesStaysUntranslated() throws IOException {
        installTables();

        assertEquals(Optional.empty(), ModByteProjection.projectedClassName("com/example/Mod"),
                "制品自有类、JDK 类不在表里：交空（按原名继续），不编造映射");
    }

    /** 两张投影表（mojmap→intermediary、srg→intermediary），成员行覆盖 Tutorial.minecraft。 */
    private static void installTables() throws IOException {
        HostNameMappings primary = HostNameMappings.fromTinyV2("intermediary", String.join("\n",
                "tiny\t2\t0\tmojmap\tintermediary",
                "c\t" + TUTORIAL + "\t" + TUTORIAL_INTERMEDIARY,
                "c\t" + COMPONENT + "\t" + COMPONENT_INTERMEDIARY,
                "\tf\tLnet/minecraft/client/Minecraft;\tminecraft\t" + INTERMEDIARY_FIELD,
                ""), "runtime");
        HostNameMappings srg = HostNameMappings.fromTinyV2("intermediary", String.join("\n",
                "tiny\t2\t0\tsrg\tintermediary",
                "c\t" + TUTORIAL + "\t" + TUTORIAL_INTERMEDIARY,
                "\tf\tLnet/minecraft/src/C_3391_;\t" + SRG_FIELD + "\t" + INTERMEDIARY_FIELD,
                ""), "srg");
        ModByteProjection.installTablesForTest(List.of(primary, srg), null);
    }
}
