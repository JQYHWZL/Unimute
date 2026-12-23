package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @At(remap = …)} 必须被承载，而不是当成「不认识的元素」拒绝。
 *
 * <p>依据是上游注解的字节（{@code libs/mixinextras-common-0.4.1.jar} 里 {@code @At} 声明
 * {@code boolean remap() default true}）与语料实测：45 件里有 11 条 MixinExtras 声明的 {@code @At} 写了
 * {@code remap}。本层按字面量比较目标名，重映射表对计划没有意义，所以它的语义是「承载但不解释」——
 * 与 {@code AtReader} 对同一元素的处置一致。
 *
 * <p>修前这条用例红：解析期落 {@code AT_ELEMENT_UNSUPPORTED}，字节码一处也不改。
 */
class ExtrasRemapElementTest {

    private static final String HOST = "bench/RemapHost";
    private static final String MIXIN = "bench.RemapMixin";

    @Test
    void aAtThatCarriesRemapIsAcceptedAndTheRewriteStillLands() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("twice", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "twice", "(I)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("plusOne", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .atWithRemap("INVOKE", "L" + HOST + ";twice(I)I", false),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitInsn(Opcodes.IADD);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(ExtrasKind.MODIFY_EXPRESSION_VALUE.name()))
                .toList();

        assertEquals(1, rows.size(), "这一族恰好一条台账行，实际：" + outcome.ledger());
        assertEquals(InjectionEngine.Status.APPLIED, rows.get(0).status(), rows.get(0).describe());
        assertFalse(outcome.transformedClasses().isEmpty(), "台账写了 APPLIED，字节码就必须真的变了");
        assertEquals(3, runCompute(outcome, mixin), "compute(1) = twice(1)=2 → 处理器 +1 = 3");
    }

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.RemapHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.RemapMixin", mixin);
        Class<?> host = Class.forName("bench.RemapHost", true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod("compute", int.class).invoke(null, 1);
    }
}
