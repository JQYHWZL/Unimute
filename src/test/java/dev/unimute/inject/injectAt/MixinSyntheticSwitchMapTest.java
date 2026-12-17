package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「只在 {@code <clinit>} 里自算一次的静态表」可以复制；「运行期会写静态字段」的类不行。
 *
 * <p>真机形态（`p-fabric`，7 条同形）：{@code SimpleRegistryMixin#remap} 里那条枚举 switch 编译成
 * {@code getstatic SimpleRegistryMixin$1.$SwitchMap$…[I}。那个合成类只有一个 {@code static final int[]}，
 * 在自己的 {@code <clinit>} 里由枚举常量算出来、之后只读——副本各自初始化一次就完全自洽。
 * 上一版判据按「有非编译期常量的静态字段」拒了它，于是 `class_2370` 的合入又被挡了一层。
 *
 * <p>两条用例，唯一变量是「静态字段会不会在运行期被写」：
 * <ol>
 *   <li>switch 表（只在 {@code <clinit>} 写）→ 复制成立，合入后的宿主引用副本；</li>
 *   <li>{@code bump()} 里 {@code putstatic} 的类 → 仍然拒绝（那才是两份会被分别修改的状态）。</li>
 * </ol>
 */
class MixinSyntheticSwitchMapTest {

    private static final String HOST = "bench/SwHost";
    private static final String MIXIN = "bench/SwMixin";
    private static final String TABLE = MIXIN + "$1";
    private static final String HANDLER = "pick()I";

    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 混入类：处理器读合成表；表本身由 {@code <clinit>} 算出来。 */
    private static byte[] mixin() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "pick", "()I", null, null);
        handler.visitCode();
        handler.visitFieldInsn(Opcodes.GETSTATIC, TABLE, "$SwitchMap", "[I");
        handler.visitInsn(Opcodes.ICONST_0);
        handler.visitInsn(Opcodes.IALOAD);
        handler.visitInsn(Opcodes.IRETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 合成表：{@code static final int[] $SwitchMap}，只在 {@code <clinit>} 里赋值。 */
    private static byte[] switchMap() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, TABLE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "$SwitchMap", "[I", null, null).visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitInsn(Opcodes.ICONST_1);
        clinit.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT);
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitInsn(Opcodes.ICONST_0);
        clinit.visitIntInsn(Opcodes.BIPUSH, 7);
        clinit.visitInsn(Opcodes.IASTORE);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, TABLE, "$SwitchMap", "[I");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 反例：静态字段在运行期被写（非 {@code <clinit>} 的 {@code putstatic}）。 */
    private static byte[] mutableState() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, TABLE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_STATIC, "$SwitchMap", "[I", null, null).visitEnd();
        MethodVisitor bump = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "bump", "()V", null, null);
        bump.visitCode();
        bump.visitInsn(Opcodes.ICONST_1);
        bump.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT);
        bump.visitFieldInsn(Opcodes.PUTSTATIC, TABLE, "$SwitchMap", "[I");
        bump.visitInsn(Opcodes.RETURN);
        bump.visitMaxs(0, 0);
        bump.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static MixinMerge.Result merge(byte[] table) {
        byte[] host = host();
        byte[] mixin = mixin();
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(MIXIN, mixin);
        mods.put(TABLE, table);
        return MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), Map.of(), Set.of(),
                Map.of(HOST, host), mods, Map.of(HOST, host), new TreeMap<>(), UnaryOperator.identity(),
                unused -> { });
    }

    @Test
    void aSwitchMapInitialisedOnlyInClinitIsCopied() {
        Map<String, byte[]> sink = new TreeMap<>();
        byte[] host = host();
        byte[] mixin = mixin();
        Map<String, byte[]> mods = new TreeMap<>();
        mods.put(MIXIN, mixin);
        mods.put(TABLE, switchMap());

        MixinMerge.Applied applied = assertInstanceOf(MixinMerge.Applied.class,
                MixinMerge.mergeHandlers(host, HOST, mixin, List.of(HANDLER), Map.of(), Set.of(), Map.of(HOST, host),
                        mods, Map.of(HOST, host), sink, UnaryOperator.identity(), unused -> { }),
                "只在 <clinit> 里自算一次的静态表应当可以复制");

        assertEquals(1, sink.size(), "合成表要复制一份到宿主命名空间，实际 " + sink.keySet());
        assertTrue(sink.keySet().iterator().next().startsWith(HOST + InnerClassConforming.MARKER),
                "副本落在宿主包下，实际 " + sink.keySet());
    }

    /**
     * 反向用例（Captain 要求）：`<clinit>` 里写了、**另一个方法里也写**的类仍要拒。
     *
     * <p>它证明判据不是「只要有 `<clinit>` 写就放行」——危险的是**运行期**那次写：两边会分着改同一份状态。
     */
    @Test
    void aClassThatWritesInClinitAndAgainAtRuntimeIsStillRefused() {
        MixinMerge.Result result = merge(clinitThenMutable());

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "<clinit> 写过之后运行期还会写的类不许复制");
        assertTrue(refused.reason().contains("运行期写静态字段"),
                "理由要点名这一档，实际 " + refused.reason());
    }

    /** 夹具：`<clinit>` 里赋值，`bump()` 里再赋值一次。 */
    private static byte[] clinitThenMutable() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, TABLE, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_STATIC, "$SwitchMap", "[I", null, null).visitEnd();
        MethodVisitor clinit = writer.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitInsn(Opcodes.ICONST_1);
        clinit.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, TABLE, "$SwitchMap", "[I");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        MethodVisitor bump = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "bump", "()V", null, null);
        bump.visitCode();
        bump.visitInsn(Opcodes.ICONST_2);
        bump.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT);
        bump.visitFieldInsn(Opcodes.PUTSTATIC, TABLE, "$SwitchMap", "[I");
        bump.visitInsn(Opcodes.RETURN);
        bump.visitMaxs(0, 0);
        bump.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    void aClassThatWritesStaticStateAtRuntimeIsStillRefused() {
        MixinMerge.Result result = merge(mutableState());

        MixinMerge.Refused refused = assertInstanceOf(MixinMerge.Refused.class, result,
                "运行期写静态字段的类不许复制：两份状态会被分别修改");
        assertEquals(TransformRejectionCode.MERGE_FOREIGN_TYPE_INACCESSIBLE, refused.code());
        assertTrue(refused.reason().contains("运行期写静态字段"),
                "理由要点名这一档，实际 " + refused.reason());
    }
}
