package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * {@code @Shadow} 字段键在制品命名空间里时的合入改写：Forge 制品的影子字段键是
 * 「SRG 字段名 + 紧跟的类型描述符」的无分隔符复合键（{@code f_120559_Lnet/minecraft/client/Minecraft;}），
 * 而宿主字节里的那个成员是 {@code field_5645Lnet/minecraft/class_310;}。
 *
 * <p>真机形态（BadOptimizations-3.0.1-1.20.1）：{@code MixinTutorial#onTick} 合入 {@code class_1156} 后，
 * 处理器体里那条 GETFIELD 的 owner 已按族规则改指宿主，名字与描述符却留在制品命名空间——
 * 校验第一步就报「owner 及其全部祖先都没有 f_120559_…」。根因是影子成员**不搬、不进改名表**，
 * 合入层此前完全没碰它；这条改写用与改名表同一条投影，翻动了才换（翻回原键 = 字节本来就在宿主命名空间，
 * 行为不变）。
 */
class MixinShadowFieldProjectionTest {

    private static final String HOST = "bench/ShadowProjHost";

    private static final String MIXIN = "bench/ShadowProjMixin";

    private static final String KIND = "Lbench/Kind;";

    private static final String HOST_FIELD = "field_5645";

    private static final String ARTIFACT_FIELD = "f_120559_";

    private static final String HANDLER = "onTick()V";

    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    @Test
    void aShadowFieldKeyInTheArtifactNamespaceIsRewrittenToTheHostMember() {
        List<String> ledger = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(projection(), HOST_FIELD, ledger),
                "影子字段键能翻到宿主命名空间时合入要成立（此前整条被成员索引校验拒掉）");

        assertEquals(
                List.of("field " + Opcodes.GETFIELD + " " + HOST + " " + HOST_FIELD + " " + KIND),
                fields(applied.hostBytes()),
                "合入后的影子字段访问必须指到宿主命名空间的成员（名字与描述符一起换），实际 " + fields(applied.hostBytes()));
    }

    /** 投影翻回原键（字节本来就在宿主命名空间）时不许改写：Fabric 制品的行为与此前逐字一致。 */
    @Test
    void aShadowFieldKeyAlreadyInTheHostNamespaceStaysAsWritten() {
        List<String> ledger = new ArrayList<>();
        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                merge(UnaryOperator.identity(), ARTIFACT_FIELD, ledger),
                "宿主自己就叫这个名字（投影是恒等）时合入照常成立");

        assertEquals(
                List.of("field " + Opcodes.GETFIELD + " " + HOST + " " + ARTIFACT_FIELD + " " + KIND),
                fields(applied.hostBytes()),
                "恒等投影不许改写字节：名字与描述符原样保留，实际 " + fields(applied.hostBytes()));
    }

    /**
     * @param memberProjection 合入层的成员键投影（与生产同一签名：键是「名字+描述符」，翻不出就用原键）
     * @param hostFieldName    宿主字节里那个字段的名字（用例 1 是宿主命名空间名，用例 2 就是制品原名）
     */
    private static MixinMerge.Result merge(
            UnaryOperator<String> memberProjection, String hostFieldName, List<String> ledger) {
        byte[] host = host(hostFieldName);
        return MixinMerge.mergeHandlers(host, HOST, mixin(), List.of(HANDLER),
                Map.of(), java.util.Set.of(), Map.of(HOST, host), memberProjection, ledger::add);
    }

    /** 成员键投影：影子字段键 → 宿主命名空间的键（名字 + 描述符粘在一起，与生产同形态）。 */
    private static UnaryOperator<String> projection() {
        return memberKey -> (ARTIFACT_FIELD + KIND).equals(memberKey)
                ? HOST_FIELD + KIND
                : memberKey;
    }

    private static byte[] host(String fieldName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, fieldName, KIND, null, null).visitEnd();
        MethodVisitor target =
                writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        target.visitCode();
        target.visitInsn(Opcodes.RETURN);
        target.visitMaxs(0, 1);
        target.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入：{@code @Shadow} 宿主字段（键写在制品命名空间里），处理器读它。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        FieldVisitor shadow = writer.visitField(Opcodes.ACC_PRIVATE, ARTIFACT_FIELD, KIND, null, null);
        shadow.visitAnnotation(SHADOW, true).visitEnd();
        shadow.visitEnd();
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PRIVATE, "onTick", "()V", null, null);
        handler.visitCode();
        handler.visitVarInsn(Opcodes.ALOAD, 0);
        handler.visitFieldInsn(Opcodes.GETFIELD, MIXIN, ARTIFACT_FIELD, KIND);
        handler.visitInsn(Opcodes.POP);
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(1, 1);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 合入后 {@code onTick()} 里那条字段访问：{@code field <opcode> <owner> <name> <desc>}。 */
    private static List<String> fields(byte[] bytes) {
        List<String> found = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                if (!HANDLER.equals(name + descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        found.add("field " + opcode + " " + owner + " " + fieldName + " " + fieldDescriptor);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return found;
    }
}
