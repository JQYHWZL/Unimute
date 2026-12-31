package dev.unimute.inject.widen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 类级 {@code -f} 的作用范围按前端分开：
 *
 * <ul>
 *   <li>AccessTransformer 的类级规则只动**类头**的 final（Forge 的 {@code public-f Ingredient} 就是
 *       这一类）；若把它套到方法上，同一个 cfg 里针对具体方法的 {@code +f}（{@code forge-47.4.28.cfg:298}）
 *       与类规则就会互相打架，也会把类里必须 final 的方法改成可覆盖；</li>
 *   <li>AccessWidener 的类级 {@code extendable} 是整类语义（方法也随之非 final），这条不能丢。</li>
 * </ul>
 */
class WideningClassRuleScopeTest {

    private static final String OWNER = "probe/ClassScope";

    @Test
    void accessTransformerClassRuleDoesNotTouchMethodFinal() {
        WideningRule classRule = new WideningRule(
                WideningRule.Frontend.ACCESS_TRANSFORMER, 0, WideningRule.Target.CLASS,
                Set.of(), "", WideningRule.Visibility.PUBLIC, WideningRule.Final.REMOVE,
                "forge-47.4.28.cfg:295", "public-f net.minecraft.world.item.crafting.Ingredient", false);

        byte[] after = plan(classRule).apply(OWNER, probeClass(), WideningListener.NONE).bytes();

        assertEquals(0, classAccess(after) & Opcodes.ACC_FINAL, "类头 final 必须摘掉");
        assertEquals(Opcodes.ACC_FINAL, methodAccess(after) & Opcodes.ACC_FINAL,
                "AT 类级规则只摘类头 final，不许把类里的方法一并改成非 final");
    }

    @Test
    void accessWidenerExtendableStillRemovesMethodFinal() {
        WideningRule classRule = new WideningRule(
                WideningRule.Frontend.ACCESS_WIDENER, 0, WideningRule.Target.CLASS,
                Set.of(), "", WideningRule.Visibility.PUBLIC, WideningRule.Final.REMOVE,
                "mod.accesswidener:1", "extendable class probe/ClassScope", false);

        byte[] after = plan(classRule).apply(OWNER, probeClass(), WideningListener.NONE).bytes();

        assertEquals(0, classAccess(after) & Opcodes.ACC_FINAL, "类头 final 必须摘掉");
        assertEquals(0, methodAccess(after) & Opcodes.ACC_FINAL,
                "AW extendable 是整类语义：类里的方法也要非 final，否则子类覆盖会撞 IncompatibleClassChangeError");
    }

    private static WideningPlan plan(WideningRule rule) {
        return WideningPlan.ofKeyed(Map.of(OWNER, List.of(rule)), false);
    }

    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, OWNER, null, "java/lang/Object", null);
        var method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, "run", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int classAccess(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node.access;
    }

    private static int methodAccess(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.name.equals("run")) {
                return method.access;
            }
        }
        throw new AssertionError("变换后字节里找不到 run()V");
    }
}
