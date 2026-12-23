package net.minecraftforge.common.extensions;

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
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * {@code IForgeItemStack} 这 6 条**热路径**成员必须真转调上游语义，不许再抛 {@code SHIM_MEMBER_UNIMPLEMENTED}。
 *
 * <h2>为什么要这条用例（它钉住的缺陷）</h2>
 *
 * <p>这 6 条在上游自己会被调用：{@code getEnchantmentLevel} ← 挖方块走 {@code ForgeHooks#dropXpForBlock}；
 * {@code getShareTag}/{@code areShareTagsEqual} ← 配方匹配；{@code canPerformAction} ← 工具改状态；
 * {@code isEnderMask} ← 末影人怒气抑制；{@code canEquip} ← 盔甲槽插入。原来是抛桩 → 这些热路径一撞就崩。
 *
 * <h2>判据（字节级，红得动）</h2>
 *
 * <p>读 {@code IForgeItemStack} 的字节码，对每条：
 * <ul>
 *   <li>实现前（抛桩）：方法体里有 {@code NEW UnsupportedOperationException} → <b>红</b>；</li>
 *   <li>实现后（转调）：方法体里没有那个 {@code NEW}，并且出现对 {@code IForgeItem.<同名>}（或
 *       {@code areShareTagsEqual} 对 {@code IForgeItemStack#getShareTag}）的调用 → <b>绿</b>。</li>
 * </ul>
 *
 * <p>为什么不写成「返回上游语义值」的行为用例：这些方法收的是 {@code ItemStack}/{@code Item}，而 MC 类型在本仓
 * 是 {@code compileOnly}、测试运行期没有真类；字节级判据与 {@code ShimSurfaceCompletenessTest} 同一读法，不需要真对象，
 * 又能在「把转调改回抛桩」时立刻变红。
 */
class IForgeItemStackHotPathDelegationTest {

    private static final String IFIS = "net/minecraftforge/common/extensions/IForgeItemStack";
    private static final String IFI = "net/minecraftforge/common/extensions/IForgeItem";
    private static final String UOE = "java/lang/UnsupportedOperationException";

    /** 用类加载器的资源流读字节，**不加载**目标类（避免触发 MC 类型解析）。 */
    private static ClassNode read(String internalName) throws IOException {
        String path = internalName + ".class";
        try (InputStream in = IForgeItemStackHotPathDelegationTest.class.getClassLoader().getResourceAsStream(path)) {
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
        fail("方法不存在（签名要对齐上游）: " + name + desc);
        return null;
    }

    private static boolean constructsUoe(MethodNode m) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && UOE.equals(t.desc)) {
                return true;
            }
        }
        return false;
    }

    private static boolean invokes(MethodNode m, String owner, String name) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof MethodInsnNode mi && mi.owner.equals(owner) && mi.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static void assertDelegates(String owner0, String name, String desc, String delegateOwner, String delegateName)
            throws IOException {
        MethodNode m = method(read(owner0), name, desc);
        assertFalse(constructsUoe(m), name + " 仍在抛 SHIM_MEMBER_UNIMPLEMENTED（热路径成员应转调上游语义）");
        assertTrue(invokes(m, delegateOwner, delegateName),
                name + " 没有转调到 " + delegateOwner + "." + delegateName + "（疑似实现没接上）");
    }

    @Test
    void areShareTagsEqualDelegatesToShareTag() throws IOException {
        assertDelegates(IFIS, "areShareTagsEqual", "(Lnet/minecraft/class_1799;)Z", IFIS, "getShareTag");
    }

    @Test
    void canEquipDelegatesToItem() throws IOException {
        assertDelegates(IFIS, "canEquip", "(Lnet/minecraft/class_1304;Lnet/minecraft/class_1297;)Z", IFI, "canEquip");
    }

    @Test
    void canPerformActionDelegatesToItem() throws IOException {
        assertDelegates(IFIS, "canPerformAction", "(Lnet/minecraftforge/common/ToolAction;)Z", IFI, "canPerformAction");
    }

    @Test
    void getEnchantmentLevelDelegatesToItem() throws IOException {
        assertDelegates(IFIS, "getEnchantmentLevel", "(Lnet/minecraft/class_1887;)I", IFI, "getEnchantmentLevel");
    }

    @Test
    void getShareTagDelegatesToItem() throws IOException {
        assertDelegates(IFIS, "getShareTag", "()Lnet/minecraft/class_2487;", IFI, "getShareTag");
    }

    @Test
    void isEnderMaskDelegatesToItem() throws IOException {
        assertDelegates(IFIS, "isEnderMask", "(Lnet/minecraft/class_1657;Lnet/minecraft/class_1560;)Z", IFI, "isEnderMask");
    }

    /** 物品侧的 5 条默认实现也不许是抛桩——否则 {@code IForgeItemStack} 转调过去照样崩。 */
    @Test
    void itemSideDefaultsAreImplementedNotStubs() throws IOException {
        ClassNode item = read(IFI);
        String[][] targets = {
            {"getEnchantmentLevel", "(Lnet/minecraft/class_1799;Lnet/minecraft/class_1887;)I"},
            {"getShareTag", "(Lnet/minecraft/class_1799;)Lnet/minecraft/class_2487;"},
            {"canPerformAction", "(Lnet/minecraft/class_1799;Lnet/minecraftforge/common/ToolAction;)Z"},
            {"isEnderMask", "(Lnet/minecraft/class_1799;Lnet/minecraft/class_1657;Lnet/minecraft/class_1560;)Z"},
            {"canEquip", "(Lnet/minecraft/class_1799;Lnet/minecraft/class_1304;Lnet/minecraft/class_1297;)Z"},
        };
        for (String[] t : targets) {
            MethodNode m = method(item, t[0], t[1]);
            assertFalse(constructsUoe(m), "IForgeItem." + t[0] + " 仍是抛桩（转调过去会崩）");
        }
    }
}
