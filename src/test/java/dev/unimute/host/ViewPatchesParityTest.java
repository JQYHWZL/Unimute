package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.widen.WideningChain;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 编译视图与运行期视图必须由**同一套规则、同一次计算**驱动。
 *
 * <p>实例（也是这条的由来）：{@code class_1856}（{@code Ingredient}）在原版字节里是 {@code final}，
 * Forge 靠补丁把它变成可继承。去 {@code final} 的白名单运行期一直在用，**编译视图里从来没跑过**，
 * 于是任何「继承 {@code Ingredient}」的垫片在 javac 眼里都编不过——两套视图各自都对，合起来互相拆台。
 *
 * <p>判据是两条：
 *
 * <ol>
 *   <li><b>同一批类在两边的 access 位与成员集合完全一致</b>（这条现在是定义，不是巧合：两边都调
 *       {@link ViewPatches}）；</li>
 *   <li><b>只在一套里生效时必须红</b>——所以这里拿「只放宽、不摘位」的旧形态当对照，它必须与
 *       流水线的结果不同。没有这条，第一条可以退化成「两边都调了同一个方法」而没人发现入口其实分叉过。</li>
 * </ol>
 */
class ViewPatchesParityTest {

    private static final String INGREDIENT = "net/minecraft/class_1856";

    /**
     * 编译视图那一侧与运行期那一侧必须给出同一份结果。
     *
     * <p><b>旧断言为何过期（UNIM-313）</b>：这条用例原先在没有需求的情况下就要求 {@code class_1856} 不再
     * {@code final}——那正是「没装相关模组也改原版字节」的行为。Ingredient 的摘位已迁到按需层，所以现在
     * **必须先把需求装上**，两条视图才都该摘位；需求为空时两边都应原样不动（见
     * {@link #withoutDemandIngredientKeepsFinalInBothViews}）。
     */
    @Test
    void bothViewsComputeTheSameAccessBitsAndMembers() {
        ClassTransforms.install();
        demandIngredient();

        byte[] source = ingredientClass();
        byte[] compileView = ViewPatches.applyAccessOnly(INGREDIENT, source);
        byte[] runtimeView = ViewPatches.apply(INGREDIENT, source, name -> true);

        assertEquals(accessBits(compileView), accessBits(runtimeView),
                "同一份规则作用后，两套视图的 access 位必须一致");
        assertEquals(membersOf(compileView), membersOf(runtimeView),
                "同一份规则作用后，两套视图的成员集合必须一致");
        assertTrue((accessBits(compileView) & Opcodes.ACC_FINAL) == 0,
                "Ingredient（class_1856）在两种视图里都必须不再是 final："
                        + "否则 extends class_1856 的垫片在编译期就被 javac 判死");
    }

    /**
     * 反例：**没有需求**时，两套视图都必须让 {@code class_1856} 保持 {@code final}。
     *
     * <p>这条是「按需」这一层的根：一条补丁没被需要，就不许改原版字节。零模组启动时原版类与游戏 jar
     * 逐字节相同这条对照，靠的就是它。
     */
    @Test
    void withoutDemandIngredientKeepsFinalInBothViews() {
        ClassTransforms.install();
        dev.unimute.host.patch.UpstreamPatchLayer.install(dev.unimute.host.patch.UpstreamPatchDemand.Plan.empty());

        byte[] source = ingredientClass();
        byte[] compileView = ViewPatches.applyAccessOnly(INGREDIENT, source);
        byte[] runtimeView = ViewPatches.apply(INGREDIENT, source, name -> true);

        assertArrayEquals(source, compileView, "没有需求时编译视图一个字节都不许动");
        assertArrayEquals(source, runtimeView, "没有需求时运行期视图一个字节都不许动");
    }

    /** 反例：只跑放宽那一半（旧形态）时，{@code final} 还在——两套视图必然不一致。 */
    @Test
    void wideningAloneIsNotTheSamePipeline() {
        ClassTransforms.install();
        demandIngredient();

        byte[] source = ingredientClass();
        byte[] wideningOnly = WideningChain.apply(INGREDIENT, source);
        byte[] full = ViewPatches.apply(INGREDIENT, source, name -> true);

        assertNotEquals((accessBits(wideningOnly) & Opcodes.ACC_FINAL), 0,
                "没有类级摘位时 Ingredient 仍是 final——这正是「编译视图编不过」的旧形态");
        assertEquals(0, accessBits(full) & Opcodes.ACC_FINAL, "走完整流水线之后 final 必须被摘掉");
        assertNotEquals(accessBits(wideningOnly), accessBits(full),
                "两种形态必须可区分：分不清就说明这条用例抓不到「只在一套里生效」");
    }

    /** 白名单外一个字节都不许动。 */
    @Test
    void aClassOutsideTheWhitelistIsUntouched() {
        ClassTransforms.install();

        byte[] source = ingredientClass("probe/Unrelated");
        byte[] patched = ViewPatches.apply("probe/Unrelated", source, name -> true);

        assertTrue((accessBits(source) & Opcodes.ACC_FINAL) != 0, "夹具本身要带 ACC_FINAL，否则这条断言永真");
        assertEquals(accessBits(source), accessBits(patched),
                "不在白名单里的类不许被摘位：摘位改的是原版语义，必须逐条有依据");
    }

    /** 装上「有制品要继承 Ingredient」这一份需求：类引用 + 构造器引用，两处都是上游补丁的判据。 */
    private static void demandIngredient() {
        dev.unimute.host.patch.UpstreamPatchLayer.install(new dev.unimute.host.patch.UpstreamPatchDemand.Plan(
                java.util.List.of(),
                java.util.List.of(),
                Set.of(INGREDIENT),
                Set.of(INGREDIENT + "#<init>")));
    }

    // ---- 夹具 ----

    /** 一个 final 类，带一个 protected 构造器与一个私有字段：形态与 {@code class_1856} 同类。 */
    private static byte[] ingredientClass() {
        return ingredientClass(INGREDIENT);
    }

    private static byte[] ingredientClass(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "entries", "Ljava/util/List;", null, null).visitEnd();
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PROTECTED, "<init>",
                "(Ljava/util/stream/Stream;)V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN);
        constructor.visitMaxs(1, 2);
        constructor.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int accessBits(byte[] bytes) {
        return new ClassReader(bytes).getAccess();
    }

    private static Set<String> membersOf(byte[] bytes) {
        Set<String> members = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                members.add("field:" + name + descriptor + "@" + Integer.toHexString(access));
                return null;
            }

            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                members.add("method:" + name + descriptor + "@" + Integer.toHexString(access));
                return null;
            }
        }, 0);
        return members;
    }

    /** 夹具自检：这条用例依赖「原版 Ingredient 是 final」这个事实，写错夹具就等于没测。 */
    @Test
    void theFixtureReallyStartsFinal() {
        assertFalse((accessBits(ingredientClass()) & Opcodes.ACC_FINAL) == 0,
                "夹具起点必须是 final，否则「摘掉 final」这条断言永真");
    }
}
