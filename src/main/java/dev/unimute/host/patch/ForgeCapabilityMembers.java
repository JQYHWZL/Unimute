package dev.unimute.host.patch;

import dev.unimute.host.StaticMemberPatch;
import java.util.LinkedHashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 给原版类补 {@code getCapability}：`BlockEntity` 与 `Entity` 各两个重载。
 *
 * <p><b>为什么必须补在类上</b>：模组字节里是 {@code invokevirtual <原版类>.getCapability(...)}，
 * owner 是原版类，`invokevirtual` 取的是 owner 类的 vtable 槽位——我们自己的垫片类是另一个类型，
 * 进不了那条 vtable（`invokeinterface` 才按 itable 查，所以接口面垫片能命中、类面不能）。
 *
 * <p><b>体只做「取状态 + 转发」</b>：`ALOAD 0` → {@code CapabilityMemberState.forBlockEntity/forEntity}
 * → 压能力与方向 → `INVOKEINTERFACE ICapabilityProvider.getCapability`。**不加字段、不改构造器**
 * （上游在构造器里建 provider，我们改不了原版构造器，所以状态走 `CapabilityMemberState` 的弱键侧表）。
 *
 * <p><b>签名粒度，不是方法名粒度</b>：`BlockEntity` 与 `Entity` 各要两个重载，只补一个会让调另一个的制品
 * 在运行期撞 {@code NoSuchMethodError}；匹配键是 `(根声明类, name, descriptor)` 三元。
 */
public final class ForgeCapabilityMembers implements StaticMemberPatch {

    static final String BLOCK_ENTITY = "net/minecraft/class_2586";
    static final String ENTITY = "net/minecraft/class_1297";
    /** {@code ItemStack}：模组字节里 {@code invokevirtual class_1799.getCapability(...)}，所以类面必须真有这个成员。 */
    static final String ITEM_STACK = "net/minecraft/class_1799";

    static final String PROVIDER = "Lnet/minecraftforge/common/capabilities/ICapabilityProvider;";
    static final String CAPABILITY = "Lnet/minecraftforge/common/capabilities/Capability;";
    /** 方向用 intermediary 名：模组字节里就是这个名字。 */
    static final String DIRECTION = "Lnet/minecraft/class_2350;";
    static final String LAZY = "Lnet/minecraftforge/common/util/LazyOptional;";

    private static final String STATE = "dev/unimute/host/patch/CapabilityMemberState";
    private static final String MEMBER = "getCapability";

    @Override
    public Set<String> targetClasses() {
        return Set.of(BLOCK_ENTITY, ENTITY, ITEM_STACK);
    }

    @Override
    public byte[] patch(String internalName, byte[] original) {
        if (!targetClasses().contains(internalName)) {
            throw new IllegalArgumentException("这份补丁只负责 " + targetClasses() + "，收到的是 " + internalName);
        }
        String attach = attachFor(internalName);
        if (declaresAnyCapability(original)) {
            throw new IllegalStateException(internalName + " 已经声明了 getCapability：重复补丁会把成员写两遍"
                    + "（JVM 判 ClassFormatError）。首次定义前只许补一次");
        }
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(original).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visitEnd() {
                addGetCapability(writer, attach, false);
                addGetCapability(writer, attach, true);
                super.visitEnd();
            }
        }, 0);
        return writer.toByteArray();
    }

    /** 目标类 → 状态侧表的入口名。按类选，不按「运行时类覆写了 equals 没有」选（设计稿 §4a 的守门口径）。 */
    private static String attachFor(String internalName) {
        if (BLOCK_ENTITY.equals(internalName)) {
            return "forBlockEntity";
        }
        if (ITEM_STACK.equals(internalName)) {
            return "forItemStack";
        }
        if (ENTITY.equals(internalName)) {
            return "forEntity";
        }
        throw new IllegalArgumentException("这份补丁没有 " + internalName + " 的状态入口：新增目标类必须同时"
                + "在 CapabilityMemberState 里给一族载体（设计稿 §4a：三族载体不同，不许共用一张表）");
    }

    /** 两条配方：1 参（内部转成方向为 {@code null} 的那一次）与 2 参。 */
    private static void addGetCapability(ClassWriter writer, String attach, boolean withDirection) {
        String descriptor = "(" + CAPABILITY + (withDirection ? DIRECTION : "") + ")" + LAZY;
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, MEMBER, descriptor, null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, STATE, attach, "(Ljava/lang/Object;)" + PROVIDER, false);
        method.visitVarInsn(Opcodes.ALOAD, 1);
        if (withDirection) {
            method.visitVarInsn(Opcodes.ALOAD, 2);
        } else {
            method.visitInsn(Opcodes.ACONST_NULL);
        }
        method.visitMethodInsn(Opcodes.INVOKEINTERFACE,
                "net/minecraftforge/common/capabilities/ICapabilityProvider", MEMBER,
                "(" + CAPABILITY + DIRECTION + ")" + LAZY, true);
        method.visitInsn(Opcodes.ARETURN);
        // max_locals 必须装得下「this + 全部参数」，max_stack 是上面那条数据流的峰值（两条配方都是 3）。
        // 手填常数曾经把 1 参重载写成 max_locals=1（实例方法只留了一个字），而 maxs 是原样写进字节的
        // （`ClassWriter(0)` = COMPUTE_NONE）：零模组装载时 JVM 在 defineClass 里直接
        // `ClassFormatError: Arguments can't fit into locals`，一个类都定义不出来。
        // 所以宽度从描述符算，不按重载个数手数；`CapabilityPatchByteShapeTest` 会把补出来的字节真的定义一次。
        method.visitMaxs(3, maxLocals(Opcodes.ACC_PUBLIC, descriptor));
        method.visitEnd();
    }

    /**
     * JVMS 2.6.1：局部变量表要装下 {@code (access & ACC_STATIC) ? 0 : 1} 个 {@code this} 字，加上每个参数按宽度
     * （{@code long}/{@code double} 占两个字）累加的结果。参数宽度只认描述符——按「几条配方、几个参数」手数，
     * 下一份配方一改就会重演 {@code max_locals} 少算一次的事故。
     */
    static int maxLocals(int access, String descriptor) {
        int locals = (access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (Type argument : Type.getArgumentTypes(descriptor)) {
            locals += argument.getSize();
        }
        return locals;
    }

    /** class 里是不是已经有 {@code getCapability}（任一形态）：有就说明被补过，再补会写重复成员。 */
    private static boolean declaresAnyCapability(byte[] original) {
        boolean[] found = {false};
        new ClassReader(original).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (MEMBER.equals(name)) {
                    found[0] = true;
                }
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }

    /** 配方清单（四条），供用例与台账逐条比对：`(根声明类, name, descriptor)` 三元。 */
    public static Set<String> recipes() {
        Set<String> recipes = new LinkedHashSet<>();
        for (String root : targetClassesInOrder()) {
            recipes.add(root + "#" + MEMBER + "(" + CAPABILITY + ")" + LAZY);
            recipes.add(root + "#" + MEMBER + "(" + CAPABILITY + DIRECTION + ")" + LAZY);
        }
        return recipes;
    }

    private static Set<String> targetClassesInOrder() {
        Set<String> ordered = new LinkedHashSet<>();
        ordered.add(BLOCK_ENTITY);
        ordered.add(ENTITY);
        ordered.add(ITEM_STACK);
        return ordered;
    }
}
