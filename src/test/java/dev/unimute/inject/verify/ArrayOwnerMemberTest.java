package dev.unimute.inject.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 数组 owner 的成员存在性判据：数组类型在 JVM 里有合法成员（{@code clone} 方法与 {@code length} 字段），
 * 判据必须按 JVM 语义正面回答「存在」，不许把「数组成员没有类字节可查」当成「判不了」一路顶到验收
 * （CI 上 modmenu / xaerominimap 的 {@code [B.clone()Ljava/lang/Object;} 正是这么被拒掉的）。
 *
 * <p>反方向的口径也要钉住：除这两族之外的数组成员照旧记「判不了」——那是视野缺口，不是正面否定。
 */
class ArrayOwnerMemberTest {

    /** 被校验的类：在一个方法体里造一个数组并对它做一次成员引用。 */
    private static final String PROBE = "com/example/ArrayProbe";

    @Test
    void arrayCloneReferencePassesAllFourChecks() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(PROBE, probeWithArrayCall("clone", "()Ljava/lang/Object;"));

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertFalse(verdict.failed(),
                "javac 对 byte[].clone() 写出的正是这一条引用，JVM 全都接受，不许被拒：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.PASS, verdict.step(VerifyCheck.MEMBER_INDEX).result(),
                "成员存在性要按 JVM 语义正面回答，不许记成「判不了」：" + verdict.step(VerifyCheck.MEMBER_INDEX).detail());
    }

    @Test
    void arrayLengthReferenceIsFoundByTheCriterion() {
        TypeIndex index = new TypeIndex(Map.of(), ArrayOwnerMemberTest.class.getClassLoader());

        TypeIndex.Member resolved = index.resolveMember("[I", "length", "I");

        assertInstanceOf(TypeIndex.Member.Found.class, resolved,
                "数组 .length 字段（描述符 I）是 JVM 语义的一部分，必须正面回答存在：" + describe(resolved));
    }

    @Test
    void cloneOnAMultidimensionalArrayIsFoundToo() {
        TypeIndex index = new TypeIndex(Map.of(), ArrayOwnerMemberTest.class.getClassLoader());

        TypeIndex.Member resolved = index.resolveMember("[[Ljava/lang/String;", "clone", "()Ljava/lang/Object;");

        assertInstanceOf(TypeIndex.Member.Found.class, resolved,
                "多维数组同样是数组类型，clone 同样要正面回答：" + describe(resolved));
    }

    @Test
    void otherArrayMembersStayUnjudgedNotRefused() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(PROBE, probeWithArrayCall("nothing", "()V"));

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertFalse(verdict.failed(), "视野缺口不是改写缺陷，不许据此拒绝：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.UNJUDGED, verdict.step(VerifyCheck.MEMBER_INDEX).result(),
                "数组成员没进判据的那一档照旧是「判不了」，不许记成通过：" + verdict.step(VerifyCheck.MEMBER_INDEX).detail());
        assertTrue(verdict.step(VerifyCheck.MEMBER_INDEX).detail().contains("数组类型"),
                "理由要说出 owner 是数组类型：" + verdict.step(VerifyCheck.MEMBER_INDEX).detail());
    }

    @Test
    void wrongDescriptorOnArrayCloneIsStillUnjudged() {
        TypeIndex index = new TypeIndex(Map.of(), ArrayOwnerMemberTest.class.getClassLoader());

        TypeIndex.Member resolved = index.resolveMember("[B", "clone", "()[B");

        assertInstanceOf(TypeIndex.Member.Unproven.class, resolved,
                "判据只认 JVM 里的公共形态 ()Ljava/lang/Object;，别的描述符不越权：" + describe(resolved));
    }

    // ------------------------------------------------------------------ 夹具

    /**
     * 一个方法体：造一个 {@code byte} 数组，对它做一次 {@code INVOKEVIRTUAL} 引用，消费掉再返回。
     *
     * <p>javac 对 {@code new byte[8].clone()} 写出的 owner 就是数组描述符 {@code [B}，这里按同一形态造。
     */
    private static byte[] probeWithArrayCall(String member, String descriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitIntInsn(Opcodes.BIPUSH, 8);
        touch.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_BYTE);
        touch.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "[B", member, descriptor, false);
        if (org.objectweb.asm.Type.getReturnType(descriptor).getSize() > 0) {
            touch.visitInsn(Opcodes.POP);
        }
        touch.visitInsn(Opcodes.RETURN);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String describe(TypeIndex.Member resolved) {
        if (resolved instanceof TypeIndex.Member.Found found) {
            return "Found(declaredBy=" + found.declaredBy() + ")";
        }
        if (resolved instanceof TypeIndex.Member.Absent absent) {
            return "Absent(" + absent.detail() + ")";
        }
        if (resolved instanceof TypeIndex.Member.Unproven unproven) {
            return "Unproven(" + unproven.detail() + ")";
        }
        return String.valueOf(resolved);
    }
}
