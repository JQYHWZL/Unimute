package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @WrapOperation(constant = @Constant(…))}：不写 {@code at}、按常量落点包。
 *
 * <p>依据是上游注解的字节：{@code libs/mixinextras-common-0.4.1.jar} 里只有
 * {@code wrapoperation/WrapOperation.class} 声明 {@code constant()}
 * （返回 {@code [Lorg/spongepowered/asm/mixin/injection/Constant;}，缺省空数组），语义见上游
 * {@code WrapOperationInjectionInfo#determineAtKey}（有 constant 就把注入点定成 CONSTANT）。
 * 语料里 2 条声明用了它（Steam_Rails，判别式都是 {@code classValue}）。
 *
 * <p>修前红：解析期把 {@code constant} 当「不认识的元素」落 {@code ELEMENT_UNSUPPORTED}，
 * 同一条声明还会附一条 {@code AT_MISSING}——两枚码都在说作者写错了，而实际是我们没承载。
 */
class ExtrasConstantElementTest {

    private static final String HOST = "bench/WrapConstHost";
    private static final String MIXIN = "bench.WrapConstMixin";
    private static final String HANDLER =
            "(Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)I";

    @Test
    void theConstantIsWrappedAndTheHandlerDecidesTheValue() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("five", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("call", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "five", "()I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("plusHundred", HANDLER, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "five()I").constant("intValue=5"),
                        body -> {
                            // ((Integer) operation.call()).intValue() + 100
                            body.visitVarInsn(Opcodes.ALOAD, 0);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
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

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().startsWith("1 处"), row.describe());
        assertEquals(105, runCall(outcome, mixin), "常量 5 被包成 Operation.call() → 5 + 100 = 105");
    }

    @Test
    void everyConstantEntryBecomesItsOwnInjectionPointInsteadOfOnlyTheFirst() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("pick", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitInsn(Opcodes.ICONST_3);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("timesTen", HANDLER, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "pick()I")
                                .constants(new String[] {"intValue=5"}, new String[] {"intValue=3"}),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 0);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, ExtrasFixture.OPERATION, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I",
                                    false);
                            body.visitIntInsn(Opcodes.BIPUSH, 10);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(ExtrasKind.WRAP_OPERATION.name()))
                .toList();

        assertEquals(2, rows.size(),
                "两份 @Constant 各是一个注入点、各一条台账行；压成一条说明第二份被静默丢了：" + rows);
        assertTrue(rows.stream().allMatch(row -> row.status() == InjectionEngine.Status.APPLIED),
                "两份都该落地：" + rows);
        assertTrue(rows.stream().allMatch(row -> row.site().startsWith("1 处")),
                "每份 @Constant 在方法里各命中一处：" + rows);
        // 两行的判别式必须互不相同：同一份被记两次会给出同一个 constant=，那样「2 行」就只是重复计数。
        assertEquals(2L, rows.stream().map(InjectionEngine.LedgerEntry::at).distinct().count(),
                "两行必须分别对应 intValue=5 与 intValue=3：" + rows);
        assertEquals(80, runStatic(outcome, mixin, "pick"), "5*10 + 3*10 = 80；只取第一份会得到 53");
    }

    @Test
    void aConstantElementOnAWrapThatAlsoCarriesAtIsRefusedInsteadOfPickingOne() {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("five", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("plusHundred", HANDLER, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "five()I")
                                .constant("intValue=5")
                                .at("CONSTANT", null),
                        body -> {
                            body.visitInsn(Opcodes.ACONST_NULL);
                            body.visitInsn(Opcodes.ARETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.ELEMENT_UNSUPPORTED, row.code(), row.describe());
        assertTrue(row.detail().contains("同时写了"), "拒绝理由必须说清是 at 与 constant 冲突：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "判不了落点时不许交出一份「改过」的字节");
    }

    // ------------------------------------------------------------------ 夹具

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        hosts.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        hosts.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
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

    private static int runCall(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        return runStatic(outcome, mixin, "call");
    }

    private static int runStatic(InjectionEngine.Outcome outcome, byte[] mixin, String method) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put(HOST, outcome.transformedClasses().get(HOST));
        classes.put(MIXIN.replace('.', '/'), mixin);
        classes.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        classes.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        Class<?> host = Class.forName(HOST.replace('/', '.'), true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod(method).invoke(null);
    }
}
