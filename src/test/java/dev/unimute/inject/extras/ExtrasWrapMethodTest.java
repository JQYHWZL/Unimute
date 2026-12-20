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
 * {@code @WrapMethod}：整个方法体被包成 {@code Operation}，处理器决定调不调、调几次。
 *
 * <p>判据是可观察的数值：宿主 {@code compute(x) = x * 2}，处理器把 {@code x + 1} 交给
 * {@code original.call(...)} 再加 100，于是 {@code compute(4)} 从 8 变成 {@code (5*2) + 100 = 110}。
 * 这个数同时证明了：原方法体确实被挪进 {@code Operation}、形参确实经 {@code Object[]} 往返、返回值确实来自处理器。
 */
class ExtrasWrapMethodTest {

    private static final String HOST = "bench/WrapMethodHost";
    private static final String MIXIN = "bench/WrapMethodMixin";
    private static final String HANDLER_DESCRIPTOR =
            "(IL" + ExtrasFixture.OPERATION + ";)I";

    @Test
    void theWholeBodyGoesThroughTheOperationAndTheHandlerDecides() throws Exception {
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrapBody", HANDLER_DESCRIPTOR, ExtrasFixture.WRAP_METHOD,
                        annotation -> annotation.strings("method", "compute(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitInsn(Opcodes.IADD);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, ExtrasFixture.OPERATION, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I",
                                    false);
                            body.visitIntInsn(Opcodes.BIPUSH, 100);
                            body.visitInsn(Opcodes.IADD);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(mixin);
        InjectionEngine.LedgerEntry row = outcome.ledger().stream()
                .filter(entry -> entry.kind().equals(ExtrasKind.WRAP_METHOD.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe() + " || " + row.detail());
        assertTrue(row.site().contains("原方法体改名"), row.site());
        assertFalse(outcome.transformedClasses().isEmpty());

        assertEquals(110, runCompute(outcome, mixin),
                "compute(4)：处理器把 5 交给 original.call → 5*2=10 → +100 = 110");
    }

    @Test
    void withoutTheOperationRuntimeTypeTheWholeMethodWrapIsRefusedNotWritten() {
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrapBody", HANDLER_DESCRIPTOR, ExtrasFixture.WRAP_METHOD,
                        annotation -> annotation.strings("method", "compute(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = installWithoutShim(mixin);
        InjectionEngine.LedgerEntry row = outcome.ledger().stream()
                .filter(entry -> entry.kind().equals(ExtrasKind.WRAP_METHOD.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(dev.unimute.inject.LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT, row.code(), row.describe());
        assertTrue(row.detail().contains(ExtrasFixture.OPERATION), "拒绝理由必须点名缺哪个类型：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty());
    }

    // ------------------------------------------------------------------ 夹具

    private static byte[] fixtureHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }

    private static InjectionEngine.Outcome install(byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, fixtureHost());
        hosts.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        hosts.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.Outcome installWithoutShim(byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, fixtureHost());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.WrapMethodHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.WrapMethodMixin", mixin);
        classes.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        classes.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        Class<?> host = Class.forName("bench.WrapMethodHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod("compute", int.class).invoke(instance, 4);
    }
}
