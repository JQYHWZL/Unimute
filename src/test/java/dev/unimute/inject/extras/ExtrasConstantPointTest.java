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
 * {@code @At("CONSTANT")} 的落点与 {@code args} 判别式：常量指令真的被改，且只改判别式指向的那一条。
 *
 * <p>依据：语料 45 件里 9 条 MixinExtras 声明写了 {@code @At(value = "CONSTANT", args = …)}
 * （Steam_Rails 4 / create-fabric 4 / embeddium 1），其中 6 条带 {@code args}。上游这一档的语义是
 * 「落在常量指令上，判别式来自 {@code @At.args}」（{@code BeforeConstant}），
 * 没写判别式是硬失败，不是「随便挑一个常量」。
 *
 * <p>修前这三条都红：
 *
 * <ol>
 *   <li>带 args：解析期 {@code AT_ELEMENT_UNSUPPORTED}（{@code args} 不在词表里）；</li>
 *   <li>不带 args：落点层一处都匹配不到 → {@code SKIPPED}「命中 0 处」（接受后静默少做）；</li>
 *   <li>判别式筛选：同 2。</li>
 * </ol>
 */
class ExtrasConstantPointTest {

    private static final String HOST = "bench/ConstHost";
    private static final String MIXIN = "bench.ConstMixin";

    @Test
    void theConstantIsRewrittenAndTheMethodReallyReturnsTheNewValue() throws Exception {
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
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "five()I")
                                .atConstant("intValue=5"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().startsWith("1 处"), row.describe());
        assertEquals(10, runCall(outcome, mixin), "five() 的 5 被处理器改成 10：返回的不是这个数说明常量没被改");
    }

    @Test
    void theDiscriminatorSelectsOnlyTheConstantItNames() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("mixed", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitIntInsn(Opcodes.BIPUSH, 7);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "mixed()I").atConstant("intValue=5"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertEquals(17, runStatic(outcome, mixin, "mixed"),
                "只有常量 5 被改成 10，7 不许被改：(5*2)+7 = 17");
    }

    @Test
    void aConstantPointWithoutDiscriminatorIsRefusedInsteadOfPickingAnyConstant() {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("five", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("twice", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "five()I").atConstant(),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.AT_CONSTANT_DISCRIMINATOR_MISSING, row.code(), row.describe());
        assertTrue(outcome.transformedClasses().isEmpty(), "判不了落点时不许交出一份「改过」的字节");
    }

    // ------------------------------------------------------------------ 夹具

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.LedgerEntry only(InjectionEngine.Outcome outcome) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(ExtrasKind.MODIFY_EXPRESSION_VALUE.name()))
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
        Class<?> host = Class.forName(HOST.replace('/', '.'), true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod(method).invoke(null);
    }
}
