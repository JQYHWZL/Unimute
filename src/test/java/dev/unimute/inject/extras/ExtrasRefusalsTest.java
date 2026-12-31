package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * 反例：每条做不到的形态都必须<b>带码 + 人话</b>落到台账上，不许静默跳过。
 *
 * <p>这里刻意每条用例只放一个变量，断言的是「哪一枚码、指向哪条声明」——码错了比没写更糟：
 * 报表按码聚合，模组的错与我们的债一旦混成一枚码，下一次读它的人就会照错的方向去修。
 */
class ExtrasRefusalsTest {

    private static final String HOST = "bench/RefHost";
    private static final String MIXIN = "bench/RefMixin";

    @Test
    void aSelectorWithoutDescriptorIsRefusedBecauseOverloadsWouldBePickedWrong() {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, ExtrasValueInjectorsTestSupport.identityInt())
                .method("compute", "(J)J", Opcodes.ACC_PUBLIC, ExtrasValueInjectorsTestSupport.identityLong())
                .build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, ExtrasFixture.mixin(MIXIN)
                        .target(HOST)
                        .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                                annotation -> annotation.strings("method", "compute")
                                        .at("INVOKE", "L" + HOST + ";bump(I)I"),
                                ExtrasValueInjectorsTestSupport.identityInt())
                        .build())),
                InjectionEngine.Targets.ofHosts(hosts));

        assertTrue(codes(outcome).contains(LedgerCodes.TARGET_MEMBER_AMBIGUOUS), outcome.ledger().toString());
        assertTrue(outcome.ledger().stream()
                        .filter(row -> LedgerCodes.TARGET_MEMBER_AMBIGUOUS.equals(row.code()))
                        .allMatch(row -> row.detail().contains("compute(I)I") && row.detail().contains("compute(J)J")),
                "拒绝理由必须列出全部候选：" + outcome.ledger());
        assertTrue(outcome.transformedClasses().isEmpty());
    }

    @Test
    void aSelectorWithoutDescriptorAndWithoutAnyCandidateIsRefusedAsMethodAbsent() {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, ExtrasValueInjectorsTestSupport.identityInt())
                .build());
        InjectionEngine.Outcome outcome = ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, ExtrasFixture.mixin(MIXIN)
                        .target(HOST)
                        .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                                annotation -> annotation.strings("method", "render")
                                        .at("INVOKE", "L" + HOST + ";bump(I)I"),
                                ExtrasValueInjectorsTestSupport.identityInt())
                        .build())),
                InjectionEngine.Targets.ofHosts(hosts));

        assertTrue(codes(outcome).contains(LedgerCodes.TARGET_METHOD_ABSENT), outcome.ledger().toString());
        assertTrue(outcome.transformedClasses().isEmpty());
    }

    @Test
    void anAtKindThatTheAnnotationDoesNotAcceptIsRefused() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_RETURN_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        ExtrasValueInjectorsTestSupport.identityInt()));

        assertTrue(codes(outcome).contains(LedgerCodes.AT_KIND_UNSUPPORTED), outcome.ledger().toString());
        assertTrue(outcome.ledger().get(0).detail().contains("RETURN"), outcome.ledger().get(0).detail());
    }

    @Test
    void aSliceIsRefusedRatherThanSilentlySearchingTheWholeMethod() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I")
                                .slice(),
                        ExtrasValueInjectorsTestSupport.identityInt()));

        assertTrue(codes(outcome).contains(LedgerCodes.SLICE_ARRAY_UNSUPPORTED), outcome.ledger().toString());
    }

    @Test
    void wrapMethodOnAConstructorIsRefusedBecauseThereIsNoReturnValueToWrap() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrapInit", "()V", ExtrasFixture.WRAP_METHOD,
                        annotation -> annotation.strings("method", "<init>()V"),
                        body -> body.visitInsn(Opcodes.RETURN)));

        InjectionEngine.LedgerEntry row = outcome.ledger().get(0);
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.KIND_UNSUPPORTED, row.code(), row.describe());
        assertTrue(row.detail().contains("构造器"), "理由要点名是构造器：" + row.detail());
    }

    @Test
    void anUnknownAnnotationElementIsRefusedInsteadOfIgnored() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I")
                                .raw("index", 1),
                        ExtrasValueInjectorsTestSupport.identityInt()));

        assertTrue(codes(outcome).contains(LedgerCodes.ELEMENT_UNSUPPORTED), outcome.ledger().toString());
    }

    @Test
    void anAtTargetWithoutTheLFormIsRefusedAsMalformed() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "bench/RefHost.bump(I)I"),
                        ExtrasValueInjectorsTestSupport.identityInt()));

        assertTrue(codes(outcome).contains(LedgerCodes.AT_TARGET_MALFORMED), outcome.ledger().toString());
    }

    @Test
    void aClassWithoutMixinAnnotationCannotBePlacedAtAll() {
        InjectionEngine.Outcome outcome = install(ExtrasFixture.mixin(MIXIN)
                .withoutMixin()
                .target(HOST)
                .handler("handler", "(I)I", ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        ExtrasValueInjectorsTestSupport.identityInt()));

        assertTrue(codes(outcome).contains(LedgerCodes.MIXIN_ANNOTATION_MISSING), outcome.ledger().toString());
    }

    // ------------------------------------------------------------------ 夹具

    private static InjectionEngine.Outcome install(ExtrasFixture.Mixin mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin.build())),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static String codes(InjectionEngine.Outcome outcome) {
        return outcome.ledger().stream().map(InjectionEngine.LedgerEntry::code).collect(Collectors.joining(","));
    }
}
