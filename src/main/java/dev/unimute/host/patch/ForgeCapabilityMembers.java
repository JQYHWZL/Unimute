package dev.unimute.host.patch;

import dev.unimute.host.StaticMemberPatch;
import java.util.LinkedHashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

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

    static final String PROVIDER = "Lnet/minecraftforge/common/capabilities/ICapabilityProvider;";
    static final String CAPABILITY = "Lnet/minecraftforge/common/capabilities/Capability;";
    /** 方向用 intermediary 名：模组字节里就是这个名字。 */
    static final String DIRECTION = "Lnet/minecraft/class_2350;";
    static final String LAZY = "Lnet/minecraftforge/common/util/LazyOptional;";

    private static final String STATE = "dev/unimute/host/patch/CapabilityMemberState";
    private static final String MEMBER = "getCapability";

    @Override
    public Set<String> targetClasses() {
        return Set.of(BLOCK_ENTITY, ENTITY);
    }

    @Override
    public byte[] patch(String internalName, byte[] original) {
        if (!targetClasses().contains(internalName)) {
            throw new IllegalArgumentException("这份补丁只负责 " + targetClasses() + "，收到的是 " + internalName);
        }
        String attach = BLOCK_ENTITY.equals(internalName) ? "forBlockEntity" : "forEntity";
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
        method.visitMaxs(3, withDirection ? 3 : 1);
        method.visitEnd();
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
        return ordered;
    }
}
