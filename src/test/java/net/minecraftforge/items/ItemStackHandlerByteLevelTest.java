package net.minecraftforge.items;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * D-23 / D-24：{@code ItemStackHandler} 的 {@code insertItem}/{@code extractItem} 不许再用
 * {@code ItemStack.split}（{@code method_7971}）——它就地 shrink 原栈，等于静默改调用方手上的物品计数 / 把同一槽扣两遍。
 *
 * <h2>为什么是 ByteLevel（不是行为测）</h2>
 *
 * <p>行为测要真 {@code ItemStack} 实例，而构造它需要 bootstrap 过的原版注册表（{@code Items}/{@code class_1802} 的
 * {@code <clinit>}），测试 JVM 不 bootstrap——这一点 {@code ItemStackCapabilityGapRegistrationTest} 的类注释已写明。
 * 所以判据落到「实现体里到底还调不调 {@code split}」：这正是两条缺陷的根因。
 *
 * <p>改前：{@code insertItem}/{@code extractItem} 的方法体里出现 {@code ItemStack.method_7971}（split）→ 红。
 * 改后：不再出现 {@code method_7971}，改用私有 {@code copyWithSize}（copy+setCount，不改入参）→ 绿。
 */
class ItemStackHandlerByteLevelTest {

    private static final String ISH = "net/minecraftforge/items/ItemStackHandler";
    private static final String ITEMSTACK = "net/minecraft/class_1799";
    private static final String SPLIT = "method_7971";

    private static ClassNode read(String internalName) throws IOException {
        String path = internalName + ".class";
        try (InputStream in = ItemStackHandlerByteLevelTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull(in, "找不到类资源: " + path);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static MethodNode method(ClassNode cn, String name, String desc) {
        for (MethodNode m : cn.methods) {
            if (m.name.equals(name) && m.desc.equals(desc)) {
                return m;
            }
        }
        fail("方法不存在: " + name + desc);
        return null;
    }

    private static boolean callsSplit(MethodNode m) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode mi && ITEMSTACK.equals(mi.owner) && SPLIT.equals(mi.name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean callsCopyWithSize(MethodNode m) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode mi && ISH.equals(mi.owner) && "copyWithSize".equals(mi.name)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void insertItemDoesNotMutateCallerViaSplit() throws IOException {
        MethodNode m = method(read(ISH), "insertItem",
                "(ILnet/minecraft/class_1799;Z)Lnet/minecraft/class_1799;");
        assertFalse(callsSplit(m),
                "insertItem 仍调用 ItemStack.split(method_7971)：会就地改调用方传入的 ItemStack（D-24，物品翻倍/丢失）");
        assertTrue(callsCopyWithSize(m),
                "insertItem 没改用 copyWithSize（copy+setCount 复制、不改入参）——实现疑似没接上");
    }

    @Test
    void extractItemDoesNotSplitThenShrink() throws IOException {
        MethodNode m = method(read(ISH), "extractItem", "(IIZ)Lnet/minecraft/class_1799;");
        assertFalse(callsSplit(m),
                "extractItem 仍调用 ItemStack.split(method_7971)：split 已 shrink 原栈，再 shrink 就是扣两遍、simulate 也会改真槽（D-23）");
        assertTrue(callsCopyWithSize(m),
                "extractItem 没改用 copyWithSize（只取一份副本、不动原栈）——实现疑似没接上");
    }
}
