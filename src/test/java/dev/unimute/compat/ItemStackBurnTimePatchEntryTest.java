package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.patch.ProgrammaticDonors;
import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * P1 通道的第一条真实条目：{@code ItemStack#getBurnTime(RecipeType)}。
 *
 * <p>上游这条成员由 {@code IForgeItemStack} 的 default 给出，体是 {@code iconst_m1 / ireturn}——
 * <b>{@code -1} 是「这个物品不是燃料」的哨兵</b>（`ForgeHooks#getBurnTime` 拿它决定要不要回落到原版燃料表），
 * 不是假值。模组字节里是 `invokevirtual ItemStack.getBurnTime(...)`，owner 是原版类，
 * 垫片是另一个类型、进不了它的 vtable，所以必须补在原版类上。
 *
 * <p>判据四条，两个方向都做：
 * <ul>
 *   <li>donor 标签在 {@code ProgrammaticDonors.labels()} 里；</li>
 *   <li>donor 字节里**真有**该方法，且**体只有常量 + return**（主导者要求的「注入体只转发、不许两处实现」——
 *       这条体没有分支、没有字段读写、没有调用）；</li>
 *   <li>表里真有 `class_1799` 这一行，成员名+描述符逐字对得上，`declaredBy` 指向 {@code IForgeItemStack}；</li>
 *   <li>反证：表里**没有**把这条成员挂到别的类上（避免「补错类」这种更难的错）。</li>
 * </ul>
 */
class ItemStackBurnTimePatchEntryTest {

    private static final String TARGET = "net/minecraft/class_1799";

    private static final String MEMBER = "getBurnTime";

    private static final String DESCRIPTOR = "(Lnet/minecraft/class_3956;)I";

    @Test
    void donorIsRegistered() {
        assertTrue(ProgrammaticDonors.labels().contains(ProgrammaticDonors.ITEM_STACK_BURN_TIME),
                "donor 标签没进 labels()：表里指向它的那一行会在解析期找不到字节");
    }

    @Test
    void donorBytesForwardOnly() {
        byte[] bytes = ProgrammaticDonors.bytes(ProgrammaticDonors.ITEM_STACK_BURN_TIME)
                .orElseThrow(() -> new AssertionError("拿不到 donor 字节"));
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        MethodNode method = node.methods.stream()
                .filter(m -> m.name.equals(MEMBER) && m.desc.equals(DESCRIPTOR))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "donor 里没有 " + MEMBER + DESCRIPTOR + "，实际方法："
                                + node.methods.stream().map(m -> m.name + m.desc).toList()));

        // 体只允许「常量 + return」：出现字段读写、方法调用或跳转就把业务逻辑搬进来了，
        // 那就成了「同一语义两处实现」——主导者明确要求判失败。
        List<Integer> opcodes = new java.util.ArrayList<>();
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() >= 0) {
                opcodes.add(insn.getOpcode());
            }
        }
        assertFalse(opcodes.isEmpty(), "donor 方法没有指令");
        assertTrue(opcodes.stream().noneMatch(code -> code == Opcodes.GETFIELD
                        || code == Opcodes.PUTFIELD || code == Opcodes.INVOKEINTERFACE
                        || code == Opcodes.INVOKEVIRTUAL || code == Opcodes.INVOKESTATIC
                        || code == Opcodes.INVOKESPECIAL || code == Opcodes.IFEQ || code == Opcodes.IFNE),
                "donor 体里出现了字段读写/调用/跳转：" + opcodes + "；这条成员的体必须只是常量 + return");
        assertTrue(opcodes.contains(Opcodes.ICONST_M1),
                "体里没有 iconst_m1：-1 是「这个物品不是燃料」的哨兵，换成 0 会让「不是燃料」与「燃料烧 0 tick」变成同一个答案");
        assertEquals(Opcodes.IRETURN, opcodes.get(opcodes.size() - 1), "最后一条指令必须是 ireturn");
    }

    @Test
    void tableHasTheEntryAndItPointsAtTheRightOwner() {
        List<ForgeVanillaPatchTable.Entry> rows = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.targetClass().equals(TARGET))
                .filter(entry -> entry.members().stream()
                        .anyMatch(m -> m.name().equals(MEMBER) && m.descriptor().equals(DESCRIPTOR)))
                .toList();
        assertEquals(1, rows.size(), "class_1799 上关于 " + MEMBER + DESCRIPTOR + " 的行必须恰好一条，实际：" + rows.size());
        ForgeVanillaPatchTable.Entry row = rows.get(0);
        assertEquals(ProgrammaticDonors.ITEM_STACK_BURN_TIME, row.donorClass(), "donor 指向的不是这条成员");
        assertEquals("net/minecraftforge/common/extensions/IForgeItemStack", row.declaredBy(),
                "declaredBy 必须指向上游真正声明它的接口");
        assertTrue(row.upstreamEvidence().contains("IForgeItemStack"),
                "上游证据必须点名 IForgeItemStack");
        assertTrue(row.vanillaEvidence().contains("命中 0 条"),
                "原版缺失证据必须是「按名字+描述符搜命中 0 条」这种可复算形态");
        ClassPatchAppender.Member member = row.members().stream()
                .filter(m -> m.name().equals(MEMBER) && m.descriptor().equals(DESCRIPTOR))
                .findFirst()
                .orElseThrow();
        assertTrue(member.mode() != null, "成员的追加模式不能为空");
    }

    @Test
    void noOtherVanillaClassGetsThisMember() {
        List<String> owners = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.members().stream()
                        .anyMatch(m -> m.name().equals(MEMBER) && m.descriptor().equals(DESCRIPTOR)))
                .map(ForgeVanillaPatchTable.Entry::targetClass)
                .toList();
        assertEquals(List.of(TARGET), owners, "这条成员只应补在 ItemStack 上，实际出现在：" + owners);
    }
}
