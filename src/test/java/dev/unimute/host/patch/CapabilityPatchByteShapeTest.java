package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.unimute.host.StaticMemberPatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 补出来的字节**能不能被 JVM 接受**——不是「成员在不在」。
 *
 * <p>为什么要有这一条：`ForgeCapabilityMembersTest` 判的是 `(类, 名, 描述符)` 三元长上去了没有，而
 * `ClassWriter(0)`（`COMPUTE_NONE`）会把 `visitMaxs` 的两个数**原样写进字节**。2026-12-17 的候选就是
 * 1 参重载写了 `max_locals=1`（实例方法只留了一个字，装不下 `this` + 那一个参数），四条配方全在、
 * 三元全对，而零模组装载时 JVM 在 `defineClass` 里直接
 * `ClassFormatError: Arguments can't fit into locals in class file net/minecraft/class_1297`
 * ——一个类都定义不出来。成员表看不见这件事，只有「真的定义一次」看得见。
 *
 * <p>两条判据各自独立：①`max_locals` 按 JVMS 2.6.1 从 access + 描述符**在用例里另算一遍**（不调产品的
 * {@link ForgeCapabilityMembers#maxLocals}，否则只是把实现抄成断言）；②把补出来的字节交给一个干净的
 * loader 定义一次，异常就是失败。
 */
class CapabilityPatchByteShapeTest {

    @Test
    void everyRecipeDeclaresEnoughLocalsForThisPlusItsArguments() {
        ForgeCapabilityMembers patch = new ForgeCapabilityMembers();

        for (String root : List.of(ForgeCapabilityMembers.BLOCK_ENTITY, ForgeCapabilityMembers.ENTITY)) {
            byte[] patched = patch.patch(root, emptyClass(root));
            List<String> seen = new ArrayList<>();
            new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"getCapability".equals(name)) {
                        return null;
                    }
                    seen.add(name + descriptor);
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMaxs(int maxStack, int maxLocals) {
                            assertEquals(expectedMaxLocals(access, descriptor), maxLocals,
                                    root + "#" + name + descriptor + ": max_locals 必须装得下 this 与全部参数"
                                            + "（少算一个字的症状是 defineClass 抛 "
                                            + "ClassFormatError: Arguments can't fit into locals）");
                        }
                    };
                }
            }, 0);
            assertEquals(2, seen.size(), root + " 必须长出一条 1 参与一条 2 参的 getCapability: " + seen);
        }
    }

    @Test
    void thePatchedClassIsAcceptedByTheJvm() {
        ForgeCapabilityMembers patch = new ForgeCapabilityMembers();

        for (String root : List.of(ForgeCapabilityMembers.BLOCK_ENTITY, ForgeCapabilityMembers.ENTITY)) {
            byte[] patched = patch.patch(root, emptyClass(root));
            String binaryName = root.replace('/', '.');
            assertDoesNotThrow(() -> new DefiningLoader().define(binaryName, patched),
                    root + " 补完之后必须能定义：格式错（max_locals 装不下参数）在 defineClass 里就响，"
                            + "留给人的症状是「零模组也起不来」");
        }
    }

    /**
     * 零模组：一份补丁都不装，于是 {@code apply} 交回去的就是**同一个**字节数组（不是「定义成功了」，
     * 是「原版字节一字未动」）。这条是候选第一道闸在进程内的那一半；真实的一发由沙箱跑。
     */
    @Test
    void zeroModsInstallNothingAndTheVanillaBytesComeBackUntouched() {
        byte[] vanilla = emptyClass(ForgeCapabilityMembers.ENTITY);

        HostPatches.install(0);

        assertEquals(0, StaticMemberPatch.targetCount(), "零模组必须装出零目标");
        assertSame(vanilla, StaticMemberPatch.apply(ForgeCapabilityMembers.ENTITY, vanilla),
                "零模组时 apply 必须原样交回同一个数组：字节逐字节相同是结构保证，不是「恰好一样」");
    }

    /** JVMS 2.6.1：`(access & ACC_STATIC) ? 0 : 1` 个 this 字 + 每个参数按宽度累加（J/D 占两个字）。 */
    private static int expectedMaxLocals(int access, String descriptor) {
        int locals = (access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        int cursor = 1;
        while (descriptor.charAt(cursor) != ')') {
            char c = descriptor.charAt(cursor);
            if (c == '[') {
                while (descriptor.charAt(cursor) == '[') {
                    cursor++;
                }
                if (descriptor.charAt(cursor) == 'L') {
                    while (descriptor.charAt(cursor) != ';') {
                        cursor++;
                    }
                }
                locals += 1;
                cursor++;
            } else if (c == 'L') {
                while (descriptor.charAt(cursor) != ';') {
                    cursor++;
                }
                locals += 1;
                cursor++;
            } else {
                locals += (c == 'J' || c == 'D') ? 2 : 1;
                cursor++;
            }
        }
        return locals;
    }

    /** 只带类头的假原版类：补丁只加方法，max_locals 这件事不需要真字节。 */
    private static byte[] emptyClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 干净的 loader：只负责把字节交给 JVM，别的类（垫片、转发器）走测试类路径。 */
    private static final class DefiningLoader extends ClassLoader {

        DefiningLoader() {
            super(CapabilityPatchByteShapeTest.class.getClassLoader());
        }

        Class<?> define(String binaryName, byte[] bytes) {
            return defineClass(binaryName, bytes, 0, bytes.length);
        }
    }

    @SuppressWarnings("unused")
    private static Set<String> unusedRecipesAnchor() {
        return ForgeCapabilityMembers.recipes();
    }
}
