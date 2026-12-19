package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link NameQuery} 的三态契约：{@code Resolved} / {@code NotDeclared} / {@code Unavailable} 必须**互不同形**，
 * 因为「表在、名字不在」是给模组的正面否定，而「没有可用的表」是我们自己的视野缺口——折起来就会把
 * 我们的债记到模组头上。
 */
class NameQueryContractTest {

    private static final String MOJMAP_TO_INTERMEDIARY = """
            tiny\t2\t0\tofficial\tmojmap\tintermediary
            c\tnamed\tobf\tclass_1
            """;

    private static final NameQuery.Scope SCOPE =
            new NameQuery.Scope("1.20.1", List.of("mojmap", "intermediary"));

    @Test
    void theThreeAnswersCannotBeConfusedWithEachOther() {
        NameQuery fake = new NameQuery() {
            @Override
            public Scope scope() {
                return SCOPE;
            }

            @Override
            public Answer classIn(String fromNamespace, String toNamespace, String internalName) {
                return new Answer.Resolved(toNamespace, "class_1");
            }

            @Override
            public Answer memberIn(String fromNamespace, String toNamespace, String owner, String name, String desc) {
                return new Answer.NotDeclared(SCOPE, toNamespace, owner + "#" + name + desc,
                        "映射表(namespace=" + toNamespace + "，登记 17 条 " + owner + " 的成员)里没有 " + name + desc);
            }

            @Override
            public Answer tablesSelfConsistent() {
                return new Answer.Unavailable("PROJECTION_SET_INCOMPLETE", "缺 srg-intermediary，目录 libs/maps");
            }
        };

        assertInstanceOf(NameQuery.Answer.Resolved.class, fake.classIn("mojmap", "intermediary", "named"));
        NameQuery.Answer.NotDeclared notDeclared = assertInstanceOf(
                NameQuery.Answer.NotDeclared.class, fake.memberIn("mojmap", "intermediary", "class_1", "tick", "()V"));
        assertEquals("intermediary", notDeclared.namespace(), "NotDeclared 要说清期望它出现在哪一侧");
        assertTrue(notDeclared.name().contains("class_1#tick()V"), "NotDeclared 要带完整的问句，便于台账点名");
        assertTrue(
                notDeclared.detail().contains("登记 17 条"),
                "detail 要带表侧原文线索——报表靠它区分「这张表小」与「这个名字缺」：" + notDeclared.detail());

        NameQuery.Answer.Unavailable unavailable =
                assertInstanceOf(NameQuery.Answer.Unavailable.class, fake.tablesSelfConsistent());
        assertTrue(unavailable.code().contains("PROJECTION_SET_INCOMPLETE"), "Unavailable 必须带具体码");
        assertTrue(unavailable.detail().contains("libs/maps"), "Unavailable 必须带具体表路径，否则写不出用户视图");
    }

    @Test
    void aDirectionWithNoTableIsUnavailableAndSaysWhatIsCovered(@TempDir Path directory) throws Exception {
        Path only = directory.resolve("official-mojmap-intermediary-1111aaaa.tiny");
        Files.writeString(only, MOJMAP_TO_INTERMEDIARY, StandardCharsets.UTF_8);

        NameQuery query = NameQuery.open(SCOPE, List.of(only));
        NameQuery.Answer answer = query.memberIn("srg", "intermediary", "class_1", "tick", "()V");

        NameQuery.Answer.Unavailable unavailable = assertInstanceOf(NameQuery.Answer.Unavailable.class, answer);
        assertEquals(TableNameQuery.NO_TABLE, unavailable.code());
        assertTrue(unavailable.detail().contains("srg->intermediary"), "要写出缺的是哪个方向：" + unavailable.detail());
        assertTrue(
                unavailable.detail().contains("1111aaaa"),
                "还要写出本次手上是哪几张表，否则读者不知道有什么可用：" + unavailable.detail());
    }

    @Test
    void twoTablesForOneDirectionAreInconsistentNotGuessed(@TempDir Path directory) throws Exception {
        Path first = directory.resolve("official-mojmap-intermediary-2222bbbb.tiny");
        Path second = directory.resolve("mojmap-intermediary-3333cccc.tiny");
        Files.writeString(first, MOJMAP_TO_INTERMEDIARY, StandardCharsets.UTF_8);
        Files.writeString(second, MOJMAP_TO_INTERMEDIARY, StandardCharsets.UTF_8);

        NameQuery query = NameQuery.open(SCOPE, List.of(first, second));
        NameQuery.Answer answer = query.tablesSelfConsistent();

        NameQuery.Answer.Unavailable unavailable = assertInstanceOf(NameQuery.Answer.Unavailable.class, answer);
        assertEquals(TableNameQuery.SET_INCONSISTENT, unavailable.code());
        assertTrue(unavailable.detail().contains("2222bbbb") && unavailable.detail().contains("3333cccc"),
                "要把两张表都点名，否则查不出该删哪一张：" + unavailable.detail());
    }
}
