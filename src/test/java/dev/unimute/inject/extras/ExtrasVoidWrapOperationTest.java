package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.inject.InjectionEngine;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @WrapOperation} 包一个 <b>void</b> 调用：{@code Operation.call(...)} 的返回值是
 * {@code null}（上游 {@code Operation<Void>}），桥方法的返回类型必须是 {@code Void}，不能是 {@code V}。
 *
 * <p>为什么单列一条：void 落点（{@code setBlockState} 这类）在语料里比「返回值被用上」的调用更多，
 * 而桥方法写成 {@code (Object[])V} + {@code ARETURN} 时，字节在定义那一刻就崩——
 * 定义期 {@code VerifyError} 长得像模组崩溃，验收日志里会把它算到制品头上。
 *
 * <p>修前红：桥方法描述符是 {@code (Object[])V} 而方法体以 {@code ARETURN} 收尾，
 * 这条用例定义改写后的宿主类时抛 {@code VerifyError}（或台账被撤成
 * {@code INJECT_OUTPUT_BYTECODE_INVALID}）。
 */
class ExtrasVoidWrapOperationTest {

    private static final String HOST = "bench/VoidWrapHost";
    private static final String MIXIN = "bench/VoidWrapMixin";
    private static final String HANDLER =
            "(ILcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)V";

    @Test
    void wrappingAVoidCallLandsAndTheSideEffectIsTheHandlerValue() throws Exception {
        byte[] host = ExtrasFixture.host(HOST)
                .staticField("total", "I")
                .method("addTo", "(I)V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitFieldInsn(Opcodes.GETSTATIC, HOST, "total", "I");
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IADD);
                    body.visitFieldInsn(Opcodes.PUTSTATIC, HOST, "total", "I");
                    body.visitInsn(Opcodes.RETURN);
                })
                .method("compute", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitIntInsn(Opcodes.BIPUSH, 3);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "addTo", "(I)V", false);
                    body.visitFieldInsn(Opcodes.GETSTATIC, HOST, "total", "I");
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("doubleTheArgument", HANDLER, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "compute()I")
                                .at("INVOKE", "L" + HOST + ";addTo(I)V"),
                        body -> {
                            // operation.call(v * 2)：返回值是 null（Operation<Void>），必须 POP 掉
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, ExtrasFixture.OPERATION, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitInsn(Opcodes.POP);
                            body.visitInsn(Opcodes.RETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertEquals(6, runCompute(outcome, mixin), "compute() → addTo(3*2) → total = 6");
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

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put(HOST, outcome.transformedClasses().get(HOST));
        classes.put(MIXIN.replace('.', '/'), mixin);
        classes.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        classes.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        Class<?> host = Class.forName(HOST.replace('/', '.'), true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod("compute").invoke(null);
    }
}
