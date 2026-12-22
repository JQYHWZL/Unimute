package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @At.opcode} 必须真的收窄落点，不是承载后忽略。
 *
 * <p>依据：上游 {@code @At} 声明 {@code int opcode() default -1}（{@code libs/mixinextras-common-0.4.1.jar}
 * 的注解字节），语料 45 件里 12 条 MixinExtras 声明的 {@code @At} 写了它。
 *
 * <p>为什么「承载后忽略」很贵：{@code @At(value="FIELD", target="Lhost;value:I")} 在
 * {@code value = value + 1; return value;} 里同时命中两条 {@code GETSTATIC} 与一条 {@code PUTSTATIC}。
 * 忽略 opcode 会把注入落三处：写与读都被包一遍，返回值变成另一条算式的产物，而台账照样写 APPLIED。
 *
 * <p>修前这两条用例都红：解析期落 {@code AT_ELEMENT_UNSUPPORTED}。
 */
class ExtrasOpcodePointTest {

    private static final String HOST = "bench/OpcodeHost";
    private static final String MIXIN = "bench.OpcodeMixin";

    @Test
    void theOpcodeNarrowsThreeSameTargetInstructionsDownToTheOneWrite() throws Exception {
        byte[] host = hostWithStaticValue();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("doubleTheWrite", "(ILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V",
                        ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "bump()I")
                                .atWithOpcode("FIELD", "L" + HOST + ";value:I", Opcodes.PUTSTATIC),
                        body -> {
                            // this 是静态处理器：先压参数 v * 2，再调 operation.call(v * 2)
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitVarInsn(Opcodes.ISTORE, 2);
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 2);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE,
                                    "com/llamalad7/mixinextras/injector/wrapoperation/Operation", "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitInsn(Opcodes.POP);
                            body.visitInsn(Opcodes.RETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().startsWith("1 处"),
                "opcode 没生效：这一族把三条同目标指令都包了：" + row.site());
        assertEquals(2, runBump(outcome, mixin), "value=0 → 写 1*2=2 → 读回 2");
    }

    @Test
    void anOpcodeThatNeverOccursSelectsNothingInsteadOfFallingBackToEveryMatch() {
        byte[] host = hostWithStaticValue();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("doubleTheWrite", "(ILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V",
                        ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "bump()I")
                                // 这个静态字段上没有实例读取：合法取值，但一条都不该命中。
                                .atWithOpcode("FIELD", "L" + HOST + ";value:I", Opcodes.GETFIELD),
                        body -> body.visitInsn(Opcodes.RETURN))
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.SKIPPED, row.status(),
                "opcode 没筛到底：不许落到「忽略 opcode 后的那三条」上：" + row.describe());
        assertTrue(row.detail().contains("命中 0 处"), "零作用必须留下非零事实：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "一条都没落时不许交出「改过」的字节");
    }

    // ------------------------------------------------------------------ 夹具

    /**
     * {@code static int value;} + {@code static int bump() { int v = value + 1; value = v; return value; }}
     * ——同一个字段在一个方法里出现三条同目标指令（GETSTATIC / PUTSTATIC / GETSTATIC）。
     */
    private static byte[] hostWithStaticValue() {
        return ExtrasFixture.host(HOST)
                .staticField("value", "I")
                .method("bump", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitFieldInsn(Opcodes.GETSTATIC, HOST, "value", "I");
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "value", "I");
                    body.visitFieldInsn(Opcodes.GETSTATIC, HOST, "value", "I");
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        hosts.put(ExtrasKind.OPERATION_INTERNAL, ExtrasFixture.operationInterface());
        hosts.put(ExtrasKind.OPERATION_RUNTIME_INTERNAL, ExtrasFixture.operationRuntime());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.LedgerEntry only(InjectionEngine.Outcome outcome) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(ExtrasKind.WRAP_OPERATION.name()))
                .toList();
        assertEquals(1, rows.size(), "这一族恰好一条台账行，实际：" + outcome.ledger());
        return rows.get(0);
    }

    private static int runBump(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put(HOST, outcome.transformedClasses().get(HOST));
        classes.put(MIXIN.replace('.', '/'), mixin);
        classes.put(ExtrasKind.OPERATION_INTERNAL, ExtrasFixture.operationInterface());
        classes.put(ExtrasKind.OPERATION_RUNTIME_INTERNAL, ExtrasFixture.operationRuntime());
        Class<?> host = Class.forName(HOST.replace('/', '.'), true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod("bump").invoke(null);
    }
}
