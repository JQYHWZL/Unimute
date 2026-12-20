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
 * {@code @WrapOperation} 的整条链。
 *
 * <p>语义按上游 wiki《WrapOperation》的处理器签名表与 {@code OperationUtils#makeOperation}：
 * 处理器收到<b>被包指令的全部有效实参</b> + {@code Operation}，{@code Operation.call(...)} 收到的正是
 * 处理器里 {@code Operation} 之前的那几个值。所以这条用例的判据是：处理器<b>换一个值</b>传给
 * {@code original.call}，目标方法必须用换过的值算——这只有「合成桥真的按 {@code Object[]} 拆参」才可能成立。
 *
 * <p>第二条用例是负例：运行期类型 {@code Operation} 不在类表里时，这一档必须<b>带码拒绝</b>并点名缺哪个
 * 类型——写出去就是「引用了不存在的类」的字节，那在运行期长得像模组崩溃。
 */
class ExtrasWrapOperationTest {

    private static final String HOST = "bench/WrapHost";
    private static final String MIXIN = "bench/WrapMixin";
    private static final String HANDLER_DESCRIPTOR = "(IL" + ExtrasFixture.OPERATION + ";)I";

    @Test
    void theHandlerReceivesTheOperationAndTheReplacementValueIsWhatTheMethodUses() throws Exception {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrap", HANDLER_DESCRIPTOR, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            // 改传 7 进去：调用点必须用这个值，而不是原来的 4。
                            body.visitIntInsn(Opcodes.BIPUSH, 7);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, ExtrasFixture.OPERATION, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I",
                                    false);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin, true);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe());
        assertTrue(row.site().contains("1 处"), row.describe());

        byte[] rewritten = outcome.transformedClasses().get(HOST);
        assertTrue(hasBridge(rewritten), "改写后的宿主里必须有合成的 Operation 桥方法");

        // compute(4)：处理器把 bump 的实参换成 7 → bump(7)=8 → *10=80。若桥没按 Object[] 拆参，
        // 拿到的会是原值 4（→50）或直接抛。
        assertEquals(80, runCompute(outcome, mixin));
    }

    @Test
    void withoutTheOperationRuntimeTypeTheRewriteIsRefusedWithTheMissingTypeNamed() {
        byte[] host = fixtureHost().build();
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("wrap", HANDLER_DESCRIPTOR, ExtrasFixture.WRAP_OPERATION,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, mixin, false);
        InjectionEngine.LedgerEntry row = only(outcome);

        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals(LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT, row.code(), row.describe());
        assertTrue(row.detail().contains(ExtrasFixture.OPERATION),
                "拒绝理由必须点名缺哪个运行期类型：" + row.detail());
        assertTrue(outcome.transformedClasses().isEmpty(), "写不出字节时不许交出「改过」的字节");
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

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin, boolean withOperationRuntime) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        if (withOperationRuntime) {
            hosts.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
            hosts.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        }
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

    private static boolean hasBridge(byte[] rewritten) {
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(rewritten).accept(node, 0);
        assertFalse(node.methods.isEmpty(), "改写后的类不该是空方法表");
        return node.methods.stream().anyMatch(method -> method.name.startsWith("mixinextras$bridge$"));
    }

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.WrapHost", outcome.transformedClasses().get(HOST));
        classes.put("bench.WrapMixin", mixin);
        classes.put(ExtrasFixture.OPERATION, ExtrasFixture.operationInterface());
        classes.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        Class<?> host = Class.forName("bench.WrapHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod("compute", int.class).invoke(instance, 4);
    }
}
