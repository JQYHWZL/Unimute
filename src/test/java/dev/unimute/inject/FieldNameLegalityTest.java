package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 字段名判据必须与 JVMS 4.2.2 一致：非限定名只禁 {@code . ; [ /}。
 *
 * <p>此前字段名复用了方法名那条（还禁 {@code ( ) < >} 与空白），比 JVM 严——一份 HotSpot 照常定义的
 * 合法字节被我们的 {@code WRITTEN_BYTECODE_INVALID} 拒掉，而这道校验对每个模组类都跑。
 * 对抗输入：字段名 {@code a(b)}。
 */
class FieldNameLegalityTest {

    @Test
    void parensInAFieldNameAreLegalPerJvms() {
        assertTrue(MemberNameSyntax.legalFieldName("a(b)"),
                "JVMS 4.2.2 的字段名只禁 . ; [ /：a(b) 是合法字节，HotSpot 照常定义");
        assertFalse(MemberNameSyntax.legalMethodName("a(b)"),
                "同一个名字放在方法名位就非法：方法名不许 ( )——两条判据不是同一条");
    }

    @Test
    void dotInAFieldNameIsStillIllegal() {
        assertFalse(MemberNameSyntax.legalFieldName("a.b"), "字段名里的点仍然非法（JVMS 4.2.2）");
        assertFalse(MemberNameSyntax.legalFieldName(""), "空字段名非法");
        assertTrue(MemberNameSyntax.legalMethodName("<init>"), "<init> 是方法名的唯二例外之一");
    }

    @Test
    void classWithParenFieldNamePassesTheMemberGate() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "gen/NameHost", null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "a(b)", "I", null, null).visitEnd();
        writer.visitEnd();

        Optional<String> illegal = MemberNameSyntax.illegalMember(writer.toByteArray());

        assertTrue(illegal.isEmpty(), "字段名 a(b) 是合法字节，不许被成员名判据拒：" + illegal);
    }
}
