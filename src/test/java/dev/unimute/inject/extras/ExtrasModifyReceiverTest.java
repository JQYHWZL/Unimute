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
 * {@code @ModifyReceiver}：把一次调用的接收者换成处理器的返回值，剩下的实参照原样传给原调用。
 *
 * <p>判据是可观察的数值：宿主 {@code bump(x) = value + x}，处理器换成一个 {@code value = 100} 的实例，
 * 于是 {@code compute(other(5), 1)} 从 6 变成 101。**实参 1 必须还是 1**——若实现把参数一起丢了，
 * 结果会是 100。
 */
class ExtrasModifyReceiverTest {

    private static final String HOST = "bench/RecvHost";
    private static final String MIXIN = "bench/RecvMixin";

    @Test
    void theReceiverIsReplacedAndTheArgumentsArePassedThroughUnchanged() throws Exception {
        byte[] host = fixtureHost();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("swap", "(L" + HOST + ";I)L" + HOST + ";", ExtrasFixture.MODIFY_RECEIVER,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitTypeInsn(Opcodes.NEW, HOST);
                            body.visitInsn(Opcodes.DUP);
                            body.visitIntInsn(Opcodes.BIPUSH, 100);
                            body.visitMethodInsn(Opcodes.INVOKESPECIAL, HOST, "<init>", "(I)V", false);
                            body.visitInsn(Opcodes.ARETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = outcome.ledger().stream()
                .filter(entry -> entry.kind().equals(ExtrasKind.MODIFY_RECEIVER.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().contains("1 处"), row.describe());

        assertEquals(101, runCompute(outcome, mixin),
                "接收者被换成 value=100 的实例，实参仍是 1：100 + 1 = 101（若实参丢了会是 100）");
    }

    // ------------------------------------------------------------------ 夹具

    /**
     * {@code RecvHost(int)} 记下 value；{@code bump(x) = value + x}；
     * {@code static compute(x)} 先造一个 value=5 的实例再调 {@code bump}。
     */
    private static byte[] fixtureHost() {
        return ExtrasFixture.host(HOST)
                .instanceField("value", "I")
                .method("<init>", "(I)V", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ALOAD, 0);
                    body.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    body.visitVarInsn(Opcodes.ALOAD, 0);
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitFieldInsn(Opcodes.PUTFIELD, HOST, "value", "I");
                    body.visitInsn(Opcodes.RETURN);
                })
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ALOAD, 0);
                    body.visitFieldInsn(Opcodes.GETFIELD, HOST, "value", "I");
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitTypeInsn(Opcodes.NEW, HOST);
                    body.visitInsn(Opcodes.DUP);
                    body.visitInsn(Opcodes.ICONST_5);
                    body.visitMethodInsn(Opcodes.INVOKESPECIAL, HOST, "<init>", "(I)V", false);
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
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
        classes.put("bench.RecvHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.RecvMixin", mixin);
        Class<?> host = Class.forName("bench.RecvHost", true, ExtrasFixture.loaderOf(classes));
        return (int) host.getMethod("compute", int.class).invoke(null, 1);
    }
}
