package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @ModifyExpressionValue} / {@code @ModifyReturnValue} 的整条链：注解 → 计划 → 落点 → 字节码 → 真的算对。
 *
 * <p>判据分三层，缺一层就不算「做了」：
 *
 * <ol>
 *   <li><b>台账</b>说 APPLIED、写了几处、落在第几条指令；</li>
 *   <li><b>字节码</b>真的变了（输出字节与原字节不同，且出现处理器的调用）；</li>
 *   <li><b>跑一遍</b>：把改写后的宿主与处理器一起定义出来，调目标方法，返回的是处理器算出来的值。</li>
 * </ol>
 *
 * <p>零命中与计数不足各有一条反例：前者必须落 {@code SKIPPED} 且 detail 里写「命中 0 处」，
 * 后者必须落 {@code INJECTION_REQUIRE_COUNT_UNMET}——「没有异常」不能代替「做了事」。
 */
class ExtrasValueInjectorsTest {

    private static final String HOST = "bench/ExpHost";
    private static final String MIXIN = "bench.ExpMixin";

    @Test
    void modifyExpressionValueRewritesTheCallResultAndTheMethodReallyReturnsIt() throws Exception {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.MODIFY_EXPRESSION_VALUE);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().contains("1 处"), row.describe());
        assertFalse(outcome.transformedClasses().isEmpty(), "台账写了 APPLIED，字节码就必须真的变了");

        assertEquals(100, runCompute(outcome, mixin),
                "compute(4) = bump(4)=5 → 处理器 *2 = 10 → *10；返回的不是这个数说明字节码没真的改");
    }

    @Test
    void modifyReturnValueRewritesTheReturnAndTheMethodReallyReturnsIt() throws Exception {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("timesThree", "(I)I", ExtrasFixture.MODIFY_RETURN_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I").at("RETURN", null),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_3);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.MODIFY_RETURN_VALUE);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertEquals(150, runCompute(outcome, mixin), "compute(4) = (5*10) → 处理器 *3 = 150");
    }

    @Test
    void aTargetThatMatchesNothingIsSkippedWithTheZeroCountWrittenDown() {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";absent(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.MODIFY_EXPRESSION_VALUE);

        assertEquals(InjectionEngine.Status.SKIPPED, row.status(), row.describe());
        assertEquals(LedgerCodes.AT_TARGET_ABSENT_IN_METHOD, row.code(), row.describe());
        assertTrue(row.detail().contains("命中 0 处"), "零作用必须留下非零事实：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "一处都没命中时不许交出一份「改过」的字节");
    }

    @Test
    void aWrittenRequireThatIsNotMetIsRefusedInsteadOfSkipped() {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .integer("require", 2)
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.MODIFY_EXPRESSION_VALUE);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.INJECTION_REQUIRE_COUNT_UNMET, row.code(), row.describe());
        assertTrue(outcome.transformedClasses().isEmpty(), "计数要求没满足时不许交出一份「改过」的字节");
    }

    // ------------------------------------------------------------------ 夹具

    /** {@code compute(int x) { return bump(x) * 10; }}，{@code bump(v) = v + 1}。 */
    private static ExtrasFixture.Host fixtureHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                });
    }

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.LedgerEntry only(InjectionEngine.Outcome outcome, ExtrasKind kind) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(kind.name()))
                .toList();
        assertEquals(1, rows.size(), "这一族恰好一条台账行，实际：" + outcome.ledger());
        return rows.get(0);
    }

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.ExpHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.ExpMixin", mixin);
        Class<?> host = Class.forName("bench.ExpHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod("compute", int.class).invoke(instance, 4);
    }
}
