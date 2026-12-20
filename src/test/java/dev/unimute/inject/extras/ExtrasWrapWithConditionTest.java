package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @WrapWithCondition} v1/v2 的整条链：处理器返回 {@code false} 时那条指令整条跳过。
 *
 * <p>判据用「可观察的副作用」而不是读字节：
 *
 * <ul>
 *   <li>v2（void 目标）：{@code computeVoid(x) { total = 0; add(x); return total; }} —— 处理器说不要，
 *       {@code add} 就没被调用，返回 0；说可以，返回 4。同一个宿主、同一个注入点，<b>唯一变量是处理器的返回值</b>，
 *       证明分支真的按返回值走，而不是「总是跳过」或「总是执行」。</li>
 *   <li>v1（非 void 目标）：被跳过时上游压默认值 0，所以 {@code computeValue(x) = bump(x) * 10} 变成 0。</li>
 * </ul>
 */
class ExtrasWrapWithConditionTest {

    private static final String HOST = "bench/CondHost";
    private static final String MIXIN = "bench/CondMixin";

    @Test
    void aVoidTargetIsSkippedWhenTheHandlerSaysNoAndKeptWhenItSaysYes() throws Exception {
        byte[] denying = handler("allowAdd", "computeVoid(I)I", "add(I)V", false);
        assertEquals(0, run(install(denying), denying, "computeVoid", 4),
                "处理器返回 false：add 必须没被调用");

        byte[] allowing = handler("allowAdd", "computeVoid(I)I", "add(I)V", true);
        assertEquals(4, run(install(allowing), allowing, "computeVoid", 4),
                "处理器返回 true：add 必须照常执行");
    }

    @Test
    void aNonVoidTargetKeepsTheDefaultValueWhenSkipped() throws Exception {
        byte[] denying = handler("allowBump", "computeValue(I)I", "bump(I)I", false);
        InjectionEngine.Outcome outcome = install(denying);

        InjectionEngine.LedgerEntry row = outcome.ledger().stream()
                .filter(entry -> entry.kind().equals(ExtrasKind.WRAP_WITH_CONDITION.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertFalse(outcome.transformedClasses().isEmpty());
        assertEquals(0, run(outcome, denying, "computeValue", 4), "bump 被跳过 → 默认值 0 → 0 * 10 = 0");
        assertTrue(runWithoutInjection(4) > 0, "对照组：不注入时这个方法算出非零，否则上面那条断言是恒真");
    }

    // ------------------------------------------------------------------ 夹具

    private static byte[] handler(String name, String selector, String callTarget, boolean value) {
        return ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler(name, "(I)Z", ExtrasFixture.WRAP_WITH_CONDITION,
                        annotation -> annotation.strings("method", selector)
                                .at("INVOKE", "L" + HOST + ";" + callTarget),
                        body -> {
                            body.visitInsn(value ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();
    }

    private static ExtrasFixture.Host fixtureHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("add", "(I)V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "total", "I");
                    body.visitInsn(Opcodes.RETURN);
                })
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("computeVoid", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitInsn(Opcodes.ICONST_0);
                    body.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "total", "I");
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "add", "(I)V", false);
                    body.visitFieldInsn(Opcodes.GETSTATIC, HOST, "total", "I");
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("computeValue", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .staticField("total", "I");
    }

    private static InjectionEngine.Outcome install(byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, fixtureHost().build());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static int run(InjectionEngine.Outcome outcome, byte[] mixin, String method, int argument)
            throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.CondHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.CondMixin", mixin);
        Class<?> host = Class.forName("bench.CondHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod(method, int.class).invoke(instance, argument);
    }

    private static int runWithoutInjection(int argument) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.CondHost", fixtureHost().build());
        Class<?> host = Class.forName("bench.CondHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod("computeValue", int.class).invoke(instance, argument);
    }
}
