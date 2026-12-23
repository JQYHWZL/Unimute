package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * 已经由 {@code extras} 通道承接的注入器注解，不许在注入计划通道里再记一条「未映射注解」。
 *
 * <p>为什么这不是「少一条记录」的小事：`UNMAPPED_ANNOTATION` 在台账上落 {@code REFUSED}（它不在能力
 * 缺口表里），而装载面的判定是「gaps 为空 **且** injection refused == 0」才算完全生效。于是一条已经被
 * 写进字节的 `@WrapOperation` 会让那件模组永远进不了「完全生效」——同一份台账里一条 APPLIED
 * 一条 REFUSED，玩家与验收读到的结论完全相反。
 *
 * <p>反过来也要钉住：委托不是「凡是 {@code com/llamalad7} 前缀都放过」。不在 {@code ExtrasKind}
 * 注册表里的描述符（新注入器、或作者写错的名字）仍必须带码拒绝，否则「静默少做」就从后门回来了。
 *
 * <p>两条用例都走产品路径 {@link InjectionEngine#apply}（不是只测解析器）：台账是装配方拼出来的，
 * 只测解析器等于只验了半条链。
 *
 * <p>修前用例 1 红：同一份台账里同时出现 {@code UNMAPPED_ANNOTATION}（REFUSED）与
 * {@code WRAP_OPERATION}（APPLIED）。
 */
class ExtrasInjectorIsNotAlsoRecordedAsUnmappedTest {

    private static final String HOST = "bench/DelegationHost";
    private static final String MIXIN = "bench.DelegationMixin";
    private static final String WRAP_OPERATION =
            "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final String UNKNOWN_INJECTOR = "Lcom/llamalad7/mixinextras/injector/NotAnInjectorYet;";

    private static final String WRAP_HANDLER =
            "(Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;)I";

    @Test
    void aDeclaredWrapOperationIsAppliedWithoutAlsoBeingRecordedAsUnmapped() {
        InjectionEngine.Outcome outcome = apply(WRAP_OPERATION, WRAP_HANDLER);

        assertTrue(outcome.ledger().stream().noneMatch(row -> row.code().equals(LedgerCodes.UNMAPPED_ANNOTATION)),
                "已由 extras 承接的注入器不许再记一条未映射：" + outcome.ledger());
        assertTrue(outcome.ledger().stream().anyMatch(row -> row.kind().equals(ExtrasKind.WRAP_OPERATION.name())
                        && row.status() == InjectionEngine.Status.APPLIED),
                "这一族必须真的落地（否则「没有未映射」只是把记录删了）：" + outcome.ledger());
    }

    @Test
    void anExtrasInjectorThatTheRegistryDoesNotKnowIsStillRecordedAsUnmapped() {
        InjectionEngine.Outcome outcome = apply(UNKNOWN_INJECTOR, WRAP_HANDLER);

        assertTrue(outcome.ledger().stream().anyMatch(row -> row.code().equals(LedgerCodes.UNMAPPED_ANNOTATION)),
                "注册表外的 MixinExtras 注解仍必须带码拒绝，不许被前缀放过：" + outcome.ledger());
    }

    // ------------------------------------------------------------------ 夹具

    private static InjectionEngine.Outcome apply(String annotation, String handlerDescriptor) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host());
        hosts.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        hosts.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrap", handlerDescriptor, annotation,
                        draft -> draft.strings("method", "call()I")
                                .at("INVOKE", "L" + HOST + ";bump()I"),
                        body -> {
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();
        return InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static byte[] host() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("call", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "()I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }
}
