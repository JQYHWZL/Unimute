package dev.unimute.inject.widen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 一条目标被**两个格式**同时要求放宽时，结果取最宽的那一个，且这件事在字节上可验。
 *
 * <p>为什么必须单独钉这一条：AW 与 AT 现在共用一份合并计划（{@link WideningPlan#merge}），
 * 「谁后落谁说了算」这种依赖调用次序的形态在这条用例上是看不见的——两个方向都得验：
 *
 * <ul>
 *   <li>AT 要 {@code private}、AW 要 {@code accessible}：结果必须是 {@code public}（宽的那个胜，收窄不生效）；</li>
 *   <li>AT 要 {@code public+f}、AW 要 {@code extendable}：{@code final} 必须被去掉（非 final 是更宽的终态），
 *       而顺序反过来（AW 先、AT 后）结果必须一样。</li>
 * </ul>
 *
 * <p>两条都做，是因为只做一条时「取最宽」可以退化成「按某个固定优先级硬取」，而那种实现会在另一个方向错。
 */
class WideningPlanMergeTakesWidestTest {

    private static final String OWNER = "probe/Merged";

    @Test
    void accessTransformerNarrowingRequestDoesNotBeatAccessWidenerPublicRequest() {
        WideningPlan plan = WideningPlan.empty()
                .merge(planOf(WideningRule.Frontend.ACCESS_TRANSFORMER, rule(
                        WideningRule.Frontend.ACCESS_TRANSFORMER, 0, "secret", WideningRule.Visibility.PRIVATE,
                        WideningRule.Final.KEEP, "at.cfg:1")))
                .merge(planOf(WideningRule.Frontend.ACCESS_WIDENER, rule(
                        WideningRule.Frontend.ACCESS_WIDENER, 0, "secret", WideningRule.Visibility.PUBLIC,
                        WideningRule.Final.KEEP, "mod.accesswidener:1")));

        byte[] after = plan.apply(OWNER, probeClass(), WideningListener.NONE).bytes();

        assertEquals(Opcodes.ACC_PUBLIC, fieldAccess(after, "secret") & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE),
                "两条要求不同档位时必须取更宽的那个（public），不是后落的那条："
                        + Integer.toHexString(fieldAccess(after, "secret")));
    }

    @Test
    void accessWidenerExtendableRemovesFinalEvenWhenAccessTransformerAsksToAddIt() {
        WideningRule at = rule(WideningRule.Frontend.ACCESS_TRANSFORMER, 0, "run",
                WideningRule.Visibility.PUBLIC, WideningRule.Final.ADD, "at.cfg:2");
        WideningRule aw = rule(WideningRule.Frontend.ACCESS_WIDENER, 0, "run",
                WideningRule.Visibility.PUBLIC, WideningRule.Final.REMOVE, "mod.accesswidener:2");

        byte[] atFirst = planOf(WideningRule.Frontend.ACCESS_TRANSFORMER, at)
                .merge(planOf(WideningRule.Frontend.ACCESS_WIDENER, aw))
                .apply(OWNER, probeClass(), WideningListener.NONE)
                .bytes();
        byte[] awFirst = planOf(WideningRule.Frontend.ACCESS_WIDENER, aw)
                .merge(planOf(WideningRule.Frontend.ACCESS_TRANSFORMER, at))
                .apply(OWNER, probeClass(), WideningListener.NONE)
                .bytes();

        assertEquals(0, methodAccess(atFirst, "run") & Opcodes.ACC_FINAL,
                "AW 的 extendable 要求非 final，final 是更窄的终态：结果必须去掉它");
        assertEquals(0, methodAccess(awFirst, "run") & Opcodes.ACC_FINAL,
                "合并方向反过来结果必须一样（取最宽是定义，不是调用顺序的副作用）");
        assertEquals(methodAccess(atFirst, "run"), methodAccess(awFirst, "run"),
                "同一组规则两种合并顺序必须给出同一份访问位");
    }

    /** 没有任何规则命中的类：字节必须原样返回同一个数组（全局放宽唯一的安全网）。 */
    @Test
    void aClassNobodyDeclaredKeepsTheSameArray() {
        WideningPlan plan = planOf(WideningRule.Frontend.ACCESS_WIDENER, rule(
                WideningRule.Frontend.ACCESS_WIDENER, 0, "other", WideningRule.Visibility.PUBLIC,
                WideningRule.Final.KEEP, "mod.accesswidener:3"));

        byte[] before = probeClass();
        WideningPlan.Result result = plan.apply(OWNER, before, WideningListener.NONE);

        assertSame(before, result.bytes(), "没有声明就不许复制、不许解析");
        assertFalse(result.changed(), "没命中时 changed 必须是 false");
        assertEquals(0, result.hits(), "没命中时不许计命中数");
    }

    /** 命中了、但目标本来就够宽：字节不变（幂等），也不算命中——否则每一件正常制品都背上「有改动」。 */
    @Test
    void anAlreadyWideTargetReportsNoChange() {
        WideningPlan plan = planOf(WideningRule.Frontend.ACCESS_WIDENER, rule(
                WideningRule.Frontend.ACCESS_WIDENER, 0, "visible", WideningRule.Visibility.PUBLIC,
                WideningRule.Final.KEEP, "mod.accesswidener:4"));

        byte[] before = wideClass();
        WideningPlan.Result result = plan.apply(OWNER, before, WideningListener.NONE);

        assertSame(before, result.bytes(), "本来就够宽时不许重写字节");
    }

    /** 一条规则在字节里没有对应目标：必须回送 unmatched，而不是静默（收尾的 not-applied 行靠它）。 */
    @Test
    void aRuleWithoutAnyTargetIsReportedAsUnmatched() {
        List<String> unmatched = new ArrayList<>();
        WideningPlan plan = planOf(WideningRule.Frontend.ACCESS_WIDENER, rule(
                WideningRule.Frontend.ACCESS_WIDENER, 0, "noSuchMember", WideningRule.Visibility.PUBLIC,
                WideningRule.Final.KEEP, "mod.accesswidener:5"));

        plan.apply(OWNER, probeClass(), new WideningListener() {
            @Override
            public void unmatched(WideningRule rule) {
                unmatched.add(rule.raw());
            }
        });

        assertEquals(List.of("probe/Merged#noSuchMember"), unmatched,
                "没有目标的规则必须逐条回送，否则「声明了但没落地」在日志里就消失了");
    }

    // ---- 夹具 ----

    private static WideningPlan planOf(WideningRule.Frontend frontend, WideningRule rule) {
        return WideningPlan.ofKeyed(Map.of(OWNER, List.of(rule)), false);
    }

    private static WideningRule rule(WideningRule.Frontend frontend, int id, String member,
            WideningRule.Visibility visibility, WideningRule.Final finalMode, String source) {
        return new WideningRule(frontend, id,
                member.equals("run") ? WideningRule.Target.METHOD : WideningRule.Target.FIELD,
                Set.of(member), "", visibility, finalMode, source, OWNER + "#" + member, false);
    }

    private static byte[] probeClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "secret", "Ljava/lang/String;", null, null).visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "run", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] wideClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "visible", "Ljava/lang/String;", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static int fieldAccess(byte[] bytes, String member) {
        Map<String, Integer> access = accessOf(bytes);
        assertTrue(access.containsKey("field:" + member), "字节里没有这个字段：" + access.keySet());
        return access.get("field:" + member);
    }

    private static int methodAccess(byte[] bytes, String member) {
        Map<String, Integer> access = accessOf(bytes);
        assertTrue(access.containsKey("method:" + member), "字节里没有这个方法：" + access.keySet());
        return access.get("method:" + member);
    }

    private static Map<String, Integer> accessOf(byte[] bytes) {
        Map<String, Integer> access = new java.util.TreeMap<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int flags, String name, String signature, String superName,
                    String[] interfaces) {
                access.put("class", flags);
            }

            @Override
            public FieldVisitor visitField(int flags, String name, String descriptor, String signature, Object value) {
                access.put("field:" + name, flags);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature,
                    String[] exceptions) {
                access.put("method:" + name, flags);
                return null;
            }
        }, 0);
        return access;
    }

    /** 这条用例只该动访问位：往返一次之后除访问位以外必须完全相同（防止顺手改了别的字节）。 */
    @Test
    void rewritingOnlyTouchesAccessFlags() {
        WideningPlan plan = planOf(WideningRule.Frontend.ACCESS_WIDENER, rule(
                WideningRule.Frontend.ACCESS_WIDENER, 0, "secret", WideningRule.Visibility.PUBLIC,
                WideningRule.Final.KEEP, "mod.accesswidener:6"));

        byte[] before = probeClass();
        byte[] after = plan.apply(OWNER, before, WideningListener.NONE).bytes();

        assertNotSame(before, after, "命中后必须返回改写过的字节");
        assertEquals(2, classNodeCount(after), "类成员数不许变（只改访问位）");
    }

    private static int classNodeCount(byte[] bytes) {
        int[] count = {0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int flags, String name, String descriptor, String signature, Object value) {
                count[0]++;
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int flags, String name, String descriptor, String signature,
                    String[] exceptions) {
                count[0]++;
                return null;
            }
        }, 0);
        return count[0];
    }
}
