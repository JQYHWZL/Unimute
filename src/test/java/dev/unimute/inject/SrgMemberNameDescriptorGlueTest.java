package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.preflight.host.HostSrgMappings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code translateMemberName} 交回的是**名字**，不是「名字 + 描述符」——SRG 名这一支曾经把描述符粘在名字上。
 *
 * <p>为什么会粘：SRG 那一路的入口 {@code srgMember(类, 名字+描述符)} 服务的是**整个选择器**（
 * {@code translateMember}），它的返回值本来就带着后缀；{@code translateMemberName} 借用了同一个入口，
 * 于是 {@code f_1_} + {@code I} 得到 {@code trackedI}、{@code m_1_} + {@code ()V} 得到 {@code tick()V}。
 * 调用方随后按「名字」用它（{@code ParseContext#memberSelector} 再拼一次描述符），
 * 落点变成一个不存在的成员：**不崩，但注入报「成员不存在」——把我们的缺陷记成模组的缺陷（假缺口）**。
 *
 * <p>这张夹具只做一件事：造一张「命中裸名、命中不了 {@code 名字+描述符} 那一列」的 SRG 表。
 * tsrg2 的字段行只有 {@code SRG 名 + 官方名} 两列（没有描述符），所以 {@code f_1_ + "I"} 那条键天然不成立，
 * 走到的正是 {@code srgMember} 的「按 SRG 名前缀切一刀、后缀原样接回去」那一支。
 *
 * <p>类名带 {@code Glue}：{@code dev.unimute.host.SrgMemberNameProjectionTest} 已经存在（那是同名不同包的
 * 另一组用例），两个同名类会让 {@code --tests '*SrgMemberNameProjectionTest*'} 这类过滤把两者混在一起看。
 */
class SrgMemberNameDescriptorGlueTest {

    private static final String OWNER = "test/host/Tracked";

    private static SrgMemberProjection projection(Path directory, String... rows) throws IOException {
        StringBuilder tsrg = new StringBuilder("tsrg2 obf srg\n").append(OWNER).append(' ').append(OWNER).append('\n');
        for (String row : rows) {
            tsrg.append(row).append('\n');
        }
        Path table = directory.resolve("srg.tsrg");
        Files.writeString(table, tsrg.toString(), StandardCharsets.UTF_8);
        return new SrgMemberProjection(HostSrgMappings.fromTsrg(table));
    }

    @Test
    void srgFieldNameComesBackWithoutItsDescriptor(@TempDir Path directory) throws IOException {
        TargetNameTranslation translation = projection(directory, "\tf_1_ tracked");

        assertEquals(
                Optional.of("tracked"),
                translation.translateMemberName("example.mixin.Shadow", OWNER, "f_1_", "I"),
                "translateMemberName 交回的是名字；带上 I 就是「名字+描述符」，调用方再拼一次描述符就落到不存在的成员上");
    }

    @Test
    void srgMethodNameComesBackWithoutItsDescriptor(@TempDir Path directory) throws IOException {
        TargetNameTranslation translation = projection(directory, "\tm_1_ ()V tick");

        assertEquals(
                Optional.of("tick"),
                translation.translateMemberName("example.mixin.Invoker", OWNER, "m_1_", "()V"),
                "方法这一支同理：名字里不许带 ()V");
    }

    @Test
    void wholeSrgSelectorStillComesBackWithItsDescriptor(@TempDir Path directory) throws IOException {
        TargetNameTranslation translation = projection(directory, "\tm_1_ ()V tick");

        assertEquals(
                Optional.of("tick()V"),
                translation.translateMember("example.mixin.Invoker", OWNER, "m_1_()V"),
                "整串选择器那一路的契约是「返回选择器」，描述符必须还在——修名字那一路不许把它一起改掉");
    }
}
