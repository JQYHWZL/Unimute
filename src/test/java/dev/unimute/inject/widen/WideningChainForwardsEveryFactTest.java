package dev.unimute.inject.widen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 链上必须把 <b>全部</b> 事实转给前端自己的监听者——少转一条，这条事实在产品里就永远不出现。
 *
 * <p>这条用例的由来是一次真实的断线：{@code WideningPlan} 新增了 {@code ambiguous} /
 * {@code descriptorDrifted} 两个回送，两个监听者也各自实现了，但 {@code WideningChain.dispatch}
 * 只转发了 {@code started/matched/skipped/unmatched} 四条。于是运行期那一路（{@code HostClassLoader}
 * → {@code ViewPatches} → {@code WideningChain.apply}）两个新回调一次都不触发：退化照旧发生、台账里什么都没有。
 * 而当时的用例全部直接调 {@code WideningPlan}/{@code AccessTransformers.apply}，恰好绕过这一层——
 * 「测试绿、产品没接上」的典型形状。
 *
 * <p>所以这里只走产品走的那条路：{@link WideningChain#install} 装计划 + 监听者，
 * {@link WideningChain#apply} 落字节，断言监听者真的收到了那条事实。
 */
class WideningChainForwardsEveryFactTest {

    private static final String TARGET = "net/minecraft/class_990041";

    @AfterEach
    void clear() {
        WideningChain.reset();
    }

    @Test
    void ambiguityReachesTheFrontendListenerThroughTheChain() {
        WideningPlan plan = WideningPlan.ofKeyed(Map.of(TARGET, List.of(rule("", "public net.minecraft.class_990041 m"))),
                false);
        List<String> seen = new ArrayList<>();
        WideningChain.install(WideningRule.Frontend.ACCESS_TRANSFORMER, () -> plan, name -> new WideningListener() {
            @Override
            public void ambiguous(WideningRule rule, List<String> members) {
                seen.add(String.join(",", members));
            }
        });

        WideningChain.apply(TARGET, classWithOverloads());

        assertEquals(List.of("m()V,m(I)V"), seen,
                "没写描述符的规则命中两个同名成员，这件事必须穿过链到达监听者，否则台账里永远没有它：" + seen);
    }

    @Test
    void descriptorDriftReachesTheFrontendListenerThroughTheChain() {
        WideningPlan plan = WideningPlan.ofKeyed(Map.of(TARGET,
                List.of(rule("(J)V", "public net.minecraft.class_990041 m"))),
                false);
        List<String> seen = new ArrayList<>();
        WideningChain.install(WideningRule.Frontend.ACCESS_TRANSFORMER, () -> plan, name -> new WideningListener() {
            @Override
            public void descriptorDrifted(WideningRule rule, List<String> members) {
                seen.add(rule.raw() + "→" + String.join(",", members));
            }
        });

        WideningChain.apply(TARGET, classWithOverloads());

        assertEquals(List.of("public net.minecraft.class_990041 m→m()V,m(I)V"), seen,
                "描述符对不上、按名字重试的那件事同样要穿过链：" + seen);
    }

    // ---------------------------------------------------------------- fixtures

    private static WideningRule rule(String descriptor, String raw) {
        return new WideningRule(WideningRule.Frontend.ACCESS_TRANSFORMER, 0, WideningRule.Target.METHOD,
                Set.of("m"), descriptor, WideningRule.Visibility.PUBLIC, WideningRule.Final.KEEP,
                "<test>", raw, false);
    }

    private static byte[] classWithOverloads() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, TARGET, null, "java/lang/Object", null);
        method(writer, "m", "()V");
        method(writer, "m", "(I)V");
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void method(ClassWriter writer, String name, String descriptor) {
        MethodVisitor body = writer.visitMethod(Opcodes.ACC_PRIVATE, name, descriptor, null, null);
        body.visitCode();
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 1);
        body.visitEnd();
    }
}
