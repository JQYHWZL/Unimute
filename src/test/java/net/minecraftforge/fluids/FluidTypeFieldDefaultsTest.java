package net.minecraftforge.fluids;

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
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * {@code FluidType} 这批「返回构造期字段」的热路径方法必须真返回 {@code Properties} 里的字段/上游常量，
 * 不许再抛 {@code SHIM_MEMBER_UNIMPLEMENTED}。
 *
 * <h2>为什么是字节级而不是直接调</h2>
 *
 * <p>这些方法收的是 {@code LivingEntity}/{@code Entity}/{@code Boat} 等 MC 类型，而 MC 在本仓是
 * {@code compileOnly}、测试运行期没有真类，没法 new 出来喂进去。所以判据落到「方法体到底返回了什么」：
 * 断言字节码里有 {@code getfield FluidType$Properties.<字段>}（或 {@code iconst_0}/{@code aconst_null}），
 * 且没有 {@code NEW UnsupportedOperationException}。这比「只断言不抛」更硬——它钉住了「返回的就是那个字段」。
 * 改回抛桩、或把字段接错（例如 {@code canDrownIn} 返回 {@code canPushEntity}），都会变红。
 */
class FluidTypeFieldDefaultsTest {

    private static final String FT = "net/minecraftforge/fluids/FluidType";
    private static final String PROPS = "net/minecraftforge/fluids/FluidType$Properties";
    private static final String UOE = "java/lang/UnsupportedOperationException";

    private static ClassNode read(String internalName) throws IOException {
        String path = internalName + ".class";
        try (InputStream in = FluidTypeFieldDefaultsTest.class.getClassLoader().getResourceAsStream(path)) {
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
        fail("方法不存在（签名须对齐上游）: " + name + desc);
        return null;
    }

    private static boolean throwsUoe(MethodNode m) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && UOE.equals(t.desc)) {
                return true;
            }
        }
        return false;
    }

    private static boolean getsField(MethodNode m, String owner, String name) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
                    && f.owner.equals(owner) && f.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasOpcode(MethodNode m, int opcode) {
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == opcode) {
                return true;
            }
        }
        return false;
    }

    /** 断言：不抛 + 返回的就是 {@code FluidType$Properties.<field>}。 */
    private static void assertReturnsField(ClassNode cn, String name, String desc, String field) {
        MethodNode m = method(cn, name, desc);
        assertFalse(throwsUoe(m), name + " 仍在抛 SHIM_MEMBER_UNIMPLEMENTED");
        assertTrue(getsField(m, PROPS, field),
                name + " 没有返回 FluidType$Properties." + field + "（实现疑似接错字段或没接上）");
    }

    @Test
    void canDrownInReturnsCanDrown() throws IOException {
        assertReturnsField(read(FT), "canDrownIn", "(Lnet/minecraft/class_1309;)Z", "canDrown");
    }

    @Test
    void canPushEntityReturnsCanPushEntity() throws IOException {
        assertReturnsField(read(FT), "canPushEntity", "(Lnet/minecraft/class_1297;)Z", "canPushEntity");
    }

    @Test
    void getFallDistanceModifierReturnsField() throws IOException {
        assertReturnsField(read(FT), "getFallDistanceModifier", "(Lnet/minecraft/class_1297;)F", "fallDistanceModifier");
    }

    @Test
    void motionScaleReturnsField() throws IOException {
        assertReturnsField(read(FT), "motionScale", "(Lnet/minecraft/class_1297;)D", "motionScale");
    }

    @Test
    void supportsBoatingReturnsField() throws IOException {
        assertReturnsField(read(FT), "supportsBoating", "(Lnet/minecraft/class_1690;)Z", "supportsBoating");
    }

    @Test
    void moveReturnsFalse() throws IOException {
        MethodNode m = method(read(FT), "move",
                "(Lnet/minecraft/class_3610;Lnet/minecraft/class_1309;Lnet/minecraft/class_243;D)Z");
        assertFalse(throwsUoe(m), "move 仍在抛 SHIM_MEMBER_UNIMPLEMENTED");
        assertTrue(hasOpcode(m, Opcodes.ICONST_0), "move 上游返回 false（iconst_0），这里没看到常量 false");
    }

    @Test
    void getRenderPropertiesInternalReturnsNull() throws IOException {
        MethodNode m = method(read(FT), "getRenderPropertiesInternal", "()Ljava/lang/Object;");
        assertFalse(throwsUoe(m), "getRenderPropertiesInternal 仍在抛 SHIM_MEMBER_UNIMPLEMENTED");
        assertTrue(hasOpcode(m, Opcodes.ACONST_NULL), "getRenderPropertiesInternal 上游字段默认 null（aconst_null）");
    }

    @Test
    void getBlockPathTypeReturnsField() throws IOException {
        assertReturnsField(read(FT), "getBlockPathType",
                "(Lnet/minecraft/class_3610;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;Lnet/minecraft/class_1308;Z)Lnet/minecraft/class_7;",
                "pathType");
    }

    @Test
    void getAdjacentBlockPathTypeReturnsField() throws IOException {
        assertReturnsField(read(FT), "getAdjacentBlockPathType",
                "(Lnet/minecraft/class_3610;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;Lnet/minecraft/class_1308;Lnet/minecraft/class_7;)Lnet/minecraft/class_7;",
                "adjacentPathType");
    }
}
