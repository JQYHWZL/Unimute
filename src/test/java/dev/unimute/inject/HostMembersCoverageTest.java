package dev.unimute.inject;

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
 * 「没有这个成员」的两态必须分开：**看全了确实没有**（{@link HostMembers.Lookup.Absent}）与
 * **核对所需的字节不在本次输入里**（{@link HostMembers.Lookup.NotInInput}）。
 *
 * <p>三向是这条判据的全部：输入里有类且有成员（不报）/ 有类但没这个成员（Absent）/
 * 输入里根本没有这个类的字节（NotInInput）。第三向是此前最缺的那一条——它过去与 Absent 共用一个类型，
 * 装载面的 {@code TARGET_MEMBER_UNRESOLVED} 于是把「我们没索引到」按模组的账计。
 *
 * <p>证伪形态：把第三向的真实输入换成「父链上缺一环」，同一个类、同一个成员，结论必须从 Absent
 * 变成 NotInInput。若两者给出同一个结论，说明判据根本没看输入。
 */
class HostMembersCoverageTest {

    private static final String BASE = "sample/Base";
    private static final String SUB = "sample/Sub";
    private static final String MEMBER = "method_1(II)V";

    @Test
    void memberDeclaredOnTheClassItselfIsFound() {
        HostMembers members = HostMembers.of(input(true, true));

        HostMembers.Lookup lookup = members.declaringClass(SUB, MEMBER);

        assertInstanceOf(HostMembers.Lookup.Found.class, lookup, "类与成员都在输入里：这条不许报缺口");
        assertFalse(HostMembers.notInInput(lookup));
    }

    @Test
    void wholeChainReadAndMemberAbsentIsAPositiveAbsence() {
        HostMembers members = HostMembers.of(input(true, true));

        HostMembers.Lookup lookup = members.declaringClass(SUB, "method_9(II)V");

        HostMembers.Lookup.Absent absent = assertInstanceOf(HostMembers.Lookup.Absent.class, lookup,
                "本类与可见父类型都读全了、确实没有这个成员：这是正面否定，归模组");
        assertFalse(HostMembers.notInInput(lookup), "看全了就不是「我们没看清」");
        assertTrue(absent.detail().contains("都没有声明"), absent.detail());
    }

    @Test
    void missingClassBytecodeIsOurOwnCoverageGap() {
        HostMembers members = HostMembers.of(input(false, false));

        HostMembers.Lookup lookup = members.declaringClass(SUB, MEMBER);

        HostMembers.Lookup.NotInInput notInInput = assertInstanceOf(HostMembers.Lookup.NotInInput.class, lookup,
                "本次输入里没有这个类的字节：只允许记我方视野缺口");
        assertTrue(HostMembers.notInInput(lookup));
        assertTrue(notInInput.detail().contains("不在本次输入里"), notInInput.detail());
    }

    @Test
    void aHoleInTheSuperChainTurnsAPositiveAbsenceIntoOurOwnGap() {
        // 同一个类、同一个成员，唯一变化是父类字节进不进输入：这才是「判据真的读了输入」的证伪。
        // complete = 父类在位、子类没有这个成员（看全了确实没有）；holed = 只把父类字节拿掉。
        HostMembers complete = HostMembers.of(input(true, false));
        HostMembers holed = HostMembers.of(input(false, false));

        HostMembers.Lookup.Absent absent =
                assertInstanceOf(HostMembers.Lookup.Absent.class, complete.declaringClass(SUB, "method_9(II)V"));
        HostMembers.Lookup.NotInInput notInInput =
                assertInstanceOf(HostMembers.Lookup.NotInInput.class, holed.declaringClass(SUB, "method_9(II)V"));

        assertFalse(HostMembers.notInInput(absent));
        assertTrue(HostMembers.notInInput(notInInput));
        assertTrue(notInInput.detail().contains("sample/Base"),
                "缺口必须点名缺的是哪一环，否则查的人还得再跑一遍：" + notInInput.detail());
    }

    /** 输入：子类总是有；{@code withBase} 决定父类字节在不在，{@code memberOnSub} 决定子类自己有没有那个成员。 */
    private static Map<String, byte[]> input(boolean withBase, boolean memberOnSub) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(SUB, sub(memberOnSub));
        if (withBase) {
            classes.put(BASE, base());
        }
        classes.put("java/lang/Object", object());
        return classes;
    }

    private static byte[] sub(boolean memberOnSub) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, SUB, null, BASE, null);
        if (memberOnSub) {
            method(writer, "method_1");
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] base() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, BASE, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] object() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "java/lang/Object", null, null, null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void method(ClassWriter writer, String name) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, "(II)V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 3);
        method.visitEnd();
    }
}
