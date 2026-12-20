package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.ClassWriter;

/**
 * 「类不在我们的视图里」与「类到了、成员没对上」必须是两种原因，且都逐条留痕。
 *
 * <p>为什么这两档不能合并：前者是命名空间不符、或那份字节根本不经过我们（处方：查视图与投影）；
 * 后者是名字/描述符与字节对不上（处方：查 AW 原文与版本差异）。折成一个 {@code missed} 之后，
 * 报表上「1858 条一条没落地」既可能是我们没做、也可能是模组写错，读的人无从分辨——而那正是本轮要终结的形态。
 *
 * <p>本文件钉的是**装配期视图**这一档：{@code reportAbsentOwner} 之后同一条声明的行必须换成
 * {@code evidence=host-view=absent}，而完全没走到我们手上的类仍是 {@code host-view=unvisited}。
 */
class AccessWidenerHostViewEvidenceTest {

    private static final String OWNER = "probe/ViewProbe";

    @AfterEach
    void clear() {
        AccessWidenerEngine.reset();
    }

    @Test
    void aClassMissingFromTheHostViewSaysSoInsteadOfBlamingTheDeclaration() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(new UmIr.AccessWidenerDeclaration(
                        UmIr.AccessModifier.ACCESSIBLE,
                        UmIr.AccessTargetKind.FIELD,
                        OWNER + "#field:I",
                        false)))));

        AccessWidenerEngine.reportAbsentOwner(OWNER);

        List<String> facts = AccessWidenerEngine.notApplied();
        assertEquals(1, facts.size(), "一条声明、一行事实: " + facts);
        assertTrue(facts.get(0).contains("evidence=host-view=absent"),
                "装配期按名去取过、没有这份字节 ⇒ host-view=absent（这是判据本身，不是措辞）: " + facts);
        assertTrue(facts.get(0).endsWith("reason=target-class-not-in-load"),
                "原因与既有口径一致（脚本按它聚合）: " + facts);
    }

    /** 完全没走到我们这条路上（例如只跑编译视图）：不许冒充「视图里没有」。 */
    @Test
    void aClassThatNeverReachedUsIsReportedAsUnvisited() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(new UmIr.AccessWidenerDeclaration(
                        UmIr.AccessModifier.ACCESSIBLE,
                        UmIr.AccessTargetKind.FIELD,
                        "probe/NeverSeen#field:I",
                        false)))));

        List<String> facts = AccessWidenerEngine.notApplied();
        assertTrue(facts.get(0).contains("evidence=host-view=unvisited"),
                "「没走到」与「视图里没有」是两种事实: " + facts);
    }

    /** 类到了、成员不在这一类里：字节必须原样返回同一个数组，并且原因记成 member-absent。 */
    @Test
    void aMemberMissingFromAPresentClassIsMemberAbsent() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(new UmIr.AccessWidenerDeclaration(
                        UmIr.AccessModifier.ACCESSIBLE,
                        UmIr.AccessTargetKind.FIELD,
                        OWNER + "#noSuchField:I",
                        false)))));

        byte[] before = probeClass();
        byte[] after = AccessWidenerEngine.apply(OWNER, before);

        assertSame(before, after, "成员没对上时不许重写字节");
        List<String> facts = AccessWidenerEngine.notApplied();
        assertTrue(facts.get(0).contains("evidence=class-bytes=present"),
                "字节到了才谈得上「成员没对上」: " + facts);
        assertTrue(facts.get(0).endsWith("reason=member-absent"), facts.toString());
    }

    /** 装配期落地过的类数进自证行：这是「真的落地了」与「引擎装好了但没轮到」的唯一分界。 */
    @Test
    void preparedCountIsVisibleInTheSummary() {
        AccessWidenerEngine.install(List.of(new UmIr.AccessWidener(
                "META-INF/probe.accesswidener",
                List.of(new UmIr.AccessWidenerDeclaration(
                        UmIr.AccessModifier.ACCESSIBLE,
                        UmIr.AccessTargetKind.FIELD,
                        OWNER + "#field:I",
                        false)))));
        AccessWidenerEngine.reportPrepared(3);

        assertTrue(AccessWidenerEngine.summary("test").contains("prepared-classes=3"),
                "装配期落地了几个类必须能读出来: " + AccessWidenerEngine.summary("test"));
        assertTrue(AccessWidenerEngine.summary("test").contains("planned-classes=1"),
                "计划覆盖几个类同样要能读出来: " + AccessWidenerEngine.summary("test"));
    }

    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "field", "I", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
