package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.StaticMemberPatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code ItemStack#getCapability}：模组字节里是 `invokevirtual class_1799.getCapability(...)`，
 * owner 是原版类，所以这条成员必须真的长在 `ItemStack` 上（垫片类是另一个类型，进不了它的 vtable）。
 *
 * <p>四条判据，各自钉一个失败面：
 * <ul>
 *   <li>只多这两条（1 参 / 2 参），不多也不少——少一条就让调另一条重载的制品撞 `NoSuchMethodError`；</li>
 *   <li>补出来的字节**能被 JVM 定义**（`max_locals` 这类写入端错误只在这一步显形）；</li>
 *   <li>三元键 `(根声明类, name, descriptor)` 与另外两个类同形（同一套配方，不是给它单写一段 ASM）；</li>
 *   <li>状态按**实例**：同一份栈两次拿到同一个提供者，另一份栈拿到另一个（上游按实例存分派器）。</li>
 * </ul>
 */
class ItemStackCapabilityMemberTest {

    @Test
    void itemStackGrowsExactlyTheTwoGetCapabilityRecipes() {
        ForgeCapabilityMembers patch = new ForgeCapabilityMembers();

        Set<String> before = members(emptyClass(ForgeCapabilityMembers.ITEM_STACK));
        Set<String> after = members(patch.patch(ForgeCapabilityMembers.ITEM_STACK,
                emptyClass(ForgeCapabilityMembers.ITEM_STACK)));
        Set<String> grown = new TreeSet<>(after);
        grown.removeAll(before);

        assertEquals(new TreeSet<>(List.of(
                        "getCapability(" + ForgeCapabilityMembers.CAPABILITY + ")" + ForgeCapabilityMembers.LAZY,
                        "getCapability(" + ForgeCapabilityMembers.CAPABILITY
                                + ForgeCapabilityMembers.DIRECTION + ")" + ForgeCapabilityMembers.LAZY)),
                grown, "ItemStack 上只能多这两条 getCapability（多一条就是替原版/上游发明成员）");
    }

    @Test
    void thePatchedItemStackIsAcceptedByTheJvm() {
        byte[] patched = new ForgeCapabilityMembers()
                .patch(ForgeCapabilityMembers.ITEM_STACK, emptyClass(ForgeCapabilityMembers.ITEM_STACK));

        Object defined = org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> new DefiningLoader().define(
                        ForgeCapabilityMembers.ITEM_STACK.replace('/', '.'), patched),
                "补完之后必须能定义：格式错（max_locals 装不下 this 与参数）在 defineClass 里就响，"
                        + "症状是「零模组也起不来」");
        assertTrue(defined != null);
    }

    @Test
    void theRecipeKeyIsTheSameTripleShapeForAllThreeRootClasses() {
        Set<String> recipes = new TreeSet<>(ForgeCapabilityMembers.recipes());

        List<String> expected = new ArrayList<>();
        for (String root : List.of(ForgeCapabilityMembers.BLOCK_ENTITY,
                ForgeCapabilityMembers.ENTITY, ForgeCapabilityMembers.ITEM_STACK)) {
            expected.add(root + "#getCapability(" + ForgeCapabilityMembers.CAPABILITY + ")"
                    + ForgeCapabilityMembers.LAZY);
            expected.add(root + "#getCapability(" + ForgeCapabilityMembers.CAPABILITY
                    + ForgeCapabilityMembers.DIRECTION + ")" + ForgeCapabilityMembers.LAZY);
        }
        assertEquals(new TreeSet<>(expected), recipes,
                "三元键必须三个类同形：按方法名建表会漏重载，按 owner 建表会在子类上重复声明父类成员");
    }

    @Test
    void capabilityStateIsPerItemStackInstance() {
        Object stack = new Object();
        Object copy = new Object();

        assertSame(CapabilityMemberState.forItemStack(stack), CapabilityMemberState.forItemStack(stack),
                "同一份栈两次必须拿到同一个提供者（否则「存了状态」与「每次新建空壳」分不开）");
        assertNotSame(CapabilityMemberState.forItemStack(stack), CapabilityMemberState.forItemStack(copy),
                "另一份栈必须是另一份状态：按内容共享会让两份内容相同的栈互相污染");
    }

    private static byte[] emptyClass(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static Set<String> members(byte[] bytes) {
        Set<String> found = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                found.add(name + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found;
    }

    private static final class DefiningLoader extends ClassLoader {

        DefiningLoader() {
            super(ItemStackCapabilityMemberTest.class.getClassLoader());
        }

        Class<?> define(String binaryName, byte[] bytes) {
            return defineClass(binaryName, bytes, 0, bytes.length);
        }
    }
}
