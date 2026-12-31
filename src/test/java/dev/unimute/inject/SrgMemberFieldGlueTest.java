package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.HostSrgMappings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「SRG 字段名 + 紧跟的类型描述符」复合键的拆分与投影：{@code f_120559_Lnet/minecraft/client/Minecraft;}。
 *
 * <p>真机形态（BadOptimizations-3.0.1-1.20.1，forge/mixin/tutorial/MixinTutorial）：
 * {@code INJECTION_OUTPUT_INVALID step=4 … 引用 net/minecraft/class_1156.f_120559_Lnet/minecraft/client/Minecraft;
 * (FIELD) … owner=net/minecraft/class_1156 及其全部祖先都没有 f_120559_Lnet/minecraft/client/Minecraft;}。
 * 这个键是 refmap/AT「srgName + ':' + descriptor」的<b>无冒号变体</b>：{@code f_120559_} 是 SRG 字段名、
 * {@code Lnet/minecraft/client/Minecraft;} 是它的类型描述符被拼进了名字里。不拆开时整串被当成字段名本身，
 * SRG 表与成员表两跳全空——名字明明能投影（宿主表里它是 {@code field_5645Lnet/minecraft/class_310;}），
 * 却被记成缺席。
 *
 * <p>类名带 {@code Glue}：{@code dev.unimute.host} 侧还有一组同主题用例，两个同名类会让
 * {@code --tests} 过滤把两者混在一起。
 */
class SrgMemberFieldGlueTest {

    private static final String OWNER = "test/host/Tracked";

    @Test
    void srgFieldGlueSplitsIntoNameAndTypeDescriptor() {
        Optional<SrgMemberProjection.GluedField> split =
                SrgMemberProjection.splitFieldGlue("f_120559_Lnet/minecraft/client/Minecraft;");

        assertEquals(Optional.of(new SrgMemberProjection.GluedField(
                        "f_120559_", "Lnet/minecraft/client/Minecraft;")),
                split,
                "SRG 字段名后面无分隔符粘着类型描述符：两段拆开，描述符不许留在名字里");
    }

    @Test
    void primitiveAndArrayDescriptorsGlueTheSameWay() {
        assertEquals(Optional.of(new SrgMemberProjection.GluedField("f_2_", "I")),
                SrgMemberProjection.splitFieldGlue("f_2_I"), "基本类型描述符单字母也要拆");
        assertEquals(Optional.of(new SrgMemberProjection.GluedField("f_3_", "[Ljava/lang/String;")),
                SrgMemberProjection.splitFieldGlue("f_3_[Ljava/lang/String;"), "数组描述符从 [ 起头整段拆");
    }

    @Test
    void projectedAndMojmapGluedKeysSplitByTheGeneralForm() {
        assertEquals(Optional.of(new SrgMemberProjection.GluedField(
                        "field_5645", "Lnet/minecraft/class_310;")),
                SrgMemberProjection.splitFieldGlue("field_5645Lnet/minecraft/class_310;"),
                "投影后的键是同一形态（intermediary 名 + 紧跟描述符），一般判据要认得");
        assertEquals(Optional.of(new SrgMemberProjection.GluedField(
                        "MAIN_HAND", "Lnet/minecraft/world/InteractionHand;")),
                SrgMemberProjection.splitFieldGlue("MAIN_HANDLnet/minecraft/world/InteractionHand;"),
                "mojmap 名粘描述符同理（真机 unjudged 行里的形状）");
    }

    @Test
    void methodKeysAndBareNamesAreNotGluedFieldKeys() {
        assertEquals(Optional.empty(), SrgMemberProjection.splitFieldGlue("m_1_()V"),
                "方法键带 () 描述符，不是字段复合键");
        assertEquals(Optional.empty(), SrgMemberProjection.splitFieldGlue("minecraft"),
                "裸名（无描述符）不是复合键——把裸名拆出假描述符会把正常名字改坏");
        assertEquals(Optional.empty(), SrgMemberProjection.splitFieldGlue(null), "null 交空");
    }

    @Test
    void gluedFieldNameProjectsThroughTheSrgTable(@TempDir Path directory) throws IOException {
        SrgMemberProjection projection = projection(directory, "\tf_120559_ minecraft");

        assertEquals(
                Optional.of("minecraft"),
                projection.translateMemberName(
                        "example.mixin.Shadow", OWNER, "f_120559_Lnet/minecraft/client/Minecraft;", ""),
                "粘着描述符的整串不许被当成字段名本身：拆开成名字与描述符后再投影，名字才能到宿主表");
    }

    @Test
    void gluedFieldNameProjectsWithTheDescriptorGivenSeparately(@TempDir Path directory) throws IOException {
        SrgMemberProjection projection = projection(directory, "\tf_120559_ minecraft");

        assertEquals(
                Optional.of("minecraft"),
                projection.translateMemberName(
                        "example.mixin.Shadow", OWNER, "f_120559_Lnet/minecraft/client/Minecraft;",
                        "Lnet/minecraft/client/Minecraft;"),
                "名字与描述符分开给时行为一致：拆分不许改变已有两段输入的投影结果");
    }

    @Test
    void wholeGluedSelectorStillComesBackAsOneSelector(@TempDir Path directory) throws IOException {
        SrgMemberProjection projection = projection(directory, "\tf_120559_ minecraft");

        assertEquals(
                Optional.of("minecraftLnet/minecraft/client/Minecraft;"),
                projection.translateMember(
                        "example.mixin.Shadow", OWNER, "f_120559_Lnet/minecraft/client/Minecraft;"),
                "整条选择器那一路的契约是「返回选择器」：名字投影 + 描述符后缀原样接回（有成员表时描述符换到宿主命名空间）");
    }

    @Test
    void aNameTheSrgTableDoesNotAnswerStaysUnprojected(@TempDir Path directory) throws IOException {
        SrgMemberProjection projection = projection(directory, "\tf_120559_ minecraft");

        assertTrue(
                projection.translateMemberName(
                        "example.mixin.Shadow", OWNER, "f_999999_Lnet/minecraft/client/Minecraft;", "")
                        .isEmpty(),
                "表里没有这一行时交空（调用方按原文核对），不编造映射");
    }

    private static SrgMemberProjection projection(Path directory, String... rows) throws IOException {
        StringBuilder tsrg = new StringBuilder("tsrg2 obf srg\n").append(OWNER).append(' ').append(OWNER).append('\n');
        for (String row : rows) {
            tsrg.append(row).append('\n');
        }
        Path table = directory.resolve("srg.tsrg");
        Files.writeString(table, tsrg.toString(), StandardCharsets.UTF_8);
        return new SrgMemberProjection(HostSrgMappings.fromTsrg(table));
    }
}
