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
 * {@code @At("NEW")} 的落点：没承载就按「我们的缺口」拒绝，不许写成「处理器形状不对」。
 *
 * <p>依据：语料 45 件里 8 条 MixinExtras 声明用了 {@code @At(value = "NEW", target = "L…;")}
 * （fabric-api、modernfix、supplementaries、Steam_Rails）。这一类声明是合法的，上游能包住「新建对象」
 * 这一整段（{@code NEW} + {@code DUP} + 构造调用）；我们只承载「一条指令的有效实参 + 产出值」，
 * 覆盖不了它。
 *
 * <p>修前的错法有两处，两处都指向作者：
 *
 * <ol>
 *   <li>{@code @ModifyExpressionValue} 落 NEW 时落 {@code HANDLER_SHAPE_UNSUPPORTED}——「不产出值」，
 *       读起来像作者把处理器写错了；</li>
 *   <li>拒绝理由里的落点是 {@code opcode 187}，人看不懂那是什么。</li>
 * </ol>
 */
class ExtrasUnsupportedLandingTest {

    private static final String HOST = "bench/NewHost";
    private static final String MIXIN = "bench.NewMixin";
    private static final String NEW_TARGET = "Ljava/lang/Object;";
    /** 拒绝理由里的落点写法：{@code describe} 用内部名，不带 {@code L…;} 包装。 */
    private static final String NEW_INTERNAL = "java/lang/Object";
    private static final String OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;";

    @Test
    void modifyExpressionValueOnNewRefusesAsOurGapAndNamesTheNewInstruction() {
        byte[] host = host();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("identity", "(Ljava/lang/Object;)Ljava/lang/Object;",
                        ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "make()Ljava/lang/Object;")
                                .at("NEW", NEW_TARGET),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 0);
                            body.visitInsn(Opcodes.ARETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.MODIFY_EXPRESSION_VALUE);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.KIND_UNSUPPORTED, row.code(),
                "NEW 落点没承载是我们的缺口，不许记成处理器形状问题：" + row.describe());
        assertTrue(row.detail().contains("NEW " + NEW_INTERNAL),
                "拒绝理由必须点名是哪条指令：" + row.detail());
        assertFalse(row.detail().contains("不产出值"),
                "NEW 是产出值的指令，说它「不产出值」是把我们的缺口写成作者写错：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "写不出字节时不许交出一份「改过」的字节");
    }

    @Test
    void wrapOperationOnNewRefusesAsOurGapAndNamesTheNewInstruction() {
        byte[] host = host();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrapNew", "(" + OPERATION + ")Ljava/lang/Object;", ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "make()Ljava/lang/Object;")
                                .at("NEW", NEW_TARGET),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 0);
                            body.visitInsn(Opcodes.ARETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome, ExtrasKind.WRAP_OPERATION);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.KIND_UNSUPPORTED, row.code(), row.describe());
        assertTrue(row.detail().contains("NEW " + NEW_INTERNAL),
                "拒绝理由必须点名是哪条指令（以前是「opcode 187」）：" + row.detail());
        // 只钉「有没有把责任写清」，不钉具体措辞：术语口径会被统一改写（「我们的缺口」→「加载器的缺口」
        // 这一族改动已经发生过一次），把整句钉死会让一条正确的归因在换词时变红。
        assertTrue(row.detail().contains("缺口"), "归因必须写清是谁没做到：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "写不出字节时不许交出一份「改过」的字节");
    }

    // ------------------------------------------------------------------ 夹具

    /** {@code static Object make() { return new Object(); }} */
    private static byte[] host() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("make", "()Ljava/lang/Object;", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitTypeInsn(Opcodes.NEW, "java/lang/Object");
                    body.visitInsn(Opcodes.DUP);
                    body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    body.visitInsn(Opcodes.ARETURN);
                })
                .build();
    }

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

    private static InjectionEngine.LedgerEntry only(InjectionEngine.Outcome outcome, ExtrasKind kind) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(kind.name()))
                .toList();
        assertEquals(1, rows.size(), "这一族恰好一条台账行，实际：" + outcome.ledger());
        return rows.get(0);
    }
}
