package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @ModifyArgs} 的两条判据现在只有这一个主人：处理器形状必须是 {@code void(Args)}
 * （不是就拒），注解上没有 {@code index} 这一维（写了就拒——把它当成 {@code @ModifyArg} 会把
 * 「改整组」悄悄缩成「改一个」）。
 *
 * <p>这两条判据原先挂在实参族（{@code ModifyArgsTest} / {@code ModifyArgsIndexTest}），
 * 随着「整组实参由 extras 独占」一起搬到这里，判据本身一条没减。
 */
class ExtrasModifyArgsHandlerShapeTest {

    private static final String HOST = "bench/ArgsShapeHost";
    private static final String MIXIN = "bench.ArgsShapeMixin";
    private static final String ARGS = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    @Test
    void aHandlerThatDoesNotTakeTheArgsCarrierIsRefusedWithTheCarrierNamed() {
        byte[] mixin = mixin("([Ljava/lang/Object;)V", false);

        InjectionEngine.Outcome outcome = install(mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED, row.code(), row.describe());
        assertTrue(row.detail().contains(ARGS),
                "拒绝理由必须点名它要的那个载体类型：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "写不出字节时不许交出「改过」的字节");
    }

    @Test
    void anIndexElementOnModifyArgsIsRefusedBecauseThatDimensionDoesNotExist() {
        byte[] mixin = mixin("(L" + ARGS + ";)V", true);

        InjectionEngine.Outcome outcome = install(mixin);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.ELEMENT_UNSUPPORTED, row.code(), row.describe());
        assertTrue(row.detail().contains("index"),
                "拒绝理由要指名是 index 元素：" + row.detail());
        assertFalse(outcome.transformedClasses().containsKey(HOST), "判不了就不改字节");
    }

    // ------------------------------------------------------------------ 夹具

    private static byte[] mixin(String handlerDescriptor, boolean withIndex) {
        return ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("onArgs", handlerDescriptor, ExtrasFixture.MODIFY_ARGS,
                        annotation -> {
                            annotation.strings("method", "call()V")
                                    .at("INVOKE", "L" + HOST + ";mix(II)V");
                            if (withIndex) {
                                annotation.integer("index", 0);
                            }
                        },
                        body -> body.visitInsn(Opcodes.RETURN))
                .build();
    }

    private static InjectionEngine.Outcome install(byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host());
        hosts.put(ARGS, carrierShim());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.LedgerEntry only(InjectionEngine.Outcome outcome) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(row -> row.kind().equals(ExtrasKind.MODIFY_ARGS.name()))
                .toList();
        assertEquals(1, rows.size(), "这一族恰好一条台账行，实际：" + outcome.ledger());
        return rows.get(0);
    }

    private static byte[] host() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("mix", "(II)V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        body -> body.visitInsn(Opcodes.RETURN))
                .method("call", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "mix", "(II)V", false);
                    body.visitInsn(Opcodes.RETURN);
                })
                .build();
    }

    private static byte[] carrierShim() {
        try (InputStream stream = ExtrasModifyArgsHandlerShapeTest.class.getResourceAsStream("/" + ARGS + ".class")) {
            if (stream == null) {
                throw new IllegalStateException("类路径里没有 " + ARGS + ".class");
            }
            return stream.readAllBytes();
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("读不到 " + ARGS + ".class", unreadable);
        }
    }
}
