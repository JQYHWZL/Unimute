package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * 两条在落实层最容易「编译过、单包装器过、真上模组就悄悄缺」的路径：
 *
 * <ol>
 *   <li><b>多参数（≥2 个有效实参）的 {@code @WrapOperation}</b>：被包指令的实参拆出 {@code Object[]} 后
 *       必须以原顺序、无残留引用地压回操作数栈；参数里含 {@code long}/{@code double}（双格槽位）同理。</li>
 *   <li><b>两个不同模组的 {@code @WrapOperation} 打到同一处调用点</b>：上游 MixinExtras 的立身之本
 *       就是链式 {@code Operation} 包装——后一层通过 {@code Operation.call} 调到下一层，最内层才执行
 *       原指令。不允许后写的计划因为原指令已被前一条搬走而「命中 0 处」静默 {@code SKIPPED}。</li>
 * </ol>
 */
class ExtrasChainAndMultiArgTest {
    private static final Map<String, byte[]> MIXIN_BYTES_BY_NAME = new TreeMap<>();


    private static final String HOST = "bench/ChainHost";
    private static final String OUTER_MIXIN = "bench/OuterWrapMixin";
    private static final String INNER_MIXIN = "bench/InnerWrapMixin";
    private static final String OP = ExtrasFixture.OPERATION;

    @Test
    void twoArgumentOperationPreservesArgumentOrderAndApplies() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("sum", "(II)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(II)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitVarInsn(Opcodes.ILOAD, 2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "sum", "(II)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();

        // 处理器：(a, b, op) -> op.call(new Object[]{ a * 2, b })，原样把 b 透传，便于同时核对两个位置。
        byte[] mixin = ExtrasFixture.mixin(OUTER_MIXIN)
                .target(HOST)
                .handler("wrap", "(II" + "L" + OP + ";)I", ExtrasFixture.WRAP_OPERATION,
                        ann -> ann.strings("method", "compute(II)I")
                                .at("INVOKE", "L" + HOST + ";sum(II)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 2);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitVarInsn(Opcodes.ILOAD, 1);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, OP, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue",
                                    "()I", false);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, List.of(mixinWithName(OUTER_MIXIN, mixin)), true);
        List<InjectionEngine.LedgerEntry> rows = rowsOf(outcome);
        assertEquals(1, rows.size(), "台账实际：" + outcome.ledger());
        assertEquals(InjectionEngine.Status.APPLIED, rows.get(0).status(),
                "两参数 @WrapOperation 应当落地而不是被撤回或跳过：" + rows.get(0).describe());

        // compute(3, 4)：包装器传 sum(6, 4)=64。若参数被数组引用打乱或顺序颠倒，会得 43 或 VerifyError。
        assertEquals(64, ((Integer) runMethod(outcome, "compute", new Class<?>[]{int.class, int.class}, new Object[]{3, 4})).intValue());
    }

    @Test
    void threeArgumentMixedLongOperationAppliesAndRuns() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("mix", "(IJ)J", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.I2L);
                    body.visitVarInsn(Opcodes.LLOAD, 1);
                    body.visitInsn(Opcodes.LADD);
                    body.visitLdcInsn(1000L);
                    body.visitInsn(Opcodes.LMUL);
                    body.visitInsn(Opcodes.LRETURN);
                })
                .method("computeMixed", "(IJ)J", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitVarInsn(Opcodes.LLOAD, 2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "mix", "(IJ)J", false);
                    body.visitInsn(Opcodes.LRETURN);
                })
                .build();

        // 处理器：(int a, long b, Operation op) -> (long) op.call(new Object[]{ a + 1, b + 2L })。
        byte[] mixin = ExtrasFixture.mixin(OUTER_MIXIN)
                .target(HOST)
                .handler("wrap", "(IJL" + OP + ";)J", ExtrasFixture.WRAP_OPERATION,
                        ann -> ann.strings("method", "computeMixed(IJ)J")
                                .at("INVOKE", "L" + HOST + ";mix(IJ)J"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 3);
                            body.visitInsn(Opcodes.ICONST_2);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitInsn(Opcodes.IADD);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitVarInsn(Opcodes.LLOAD, 1);
                            body.visitLdcInsn(2L);
                            body.visitInsn(Opcodes.LADD);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Long", "valueOf",
                                    "(J)Ljava/lang/Long;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, OP, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Long");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Long", "longValue",
                                    "()J", false);
                            body.visitInsn(Opcodes.LRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host, List.of(mixinWithName(OUTER_MIXIN, mixin)), true);
        List<InjectionEngine.LedgerEntry> rows = rowsOf(outcome);
        assertEquals(1, rows.size(), "台账实际：" + outcome.ledger());
        assertEquals(InjectionEngine.Status.APPLIED, rows.get(0).status(),
                "含 long 的双参数 @WrapOperation 应当落地：" + rows.get(0).describe());

        // mix(3, 7) = (3+7)*1000 = 10000；包装后传 (4, 9) → (4+9)*1000 = 13000。
        Object value = runMethod(outcome, "computeMixed",
                new Class<?>[]{int.class, long.class}, new Object[]{3, 7L});
        assertEquals(13000L, value);
    }

    @Test
    void twoWrapOperationsFromDifferentMixinsOnSameCallFormAChain() throws Exception {
        byte[] host = ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();

        // inner：(a, op) -> op.call(new Object[]{ a * 3 })。
        byte[] innerMixin = ExtrasFixture.mixin(INNER_MIXIN)
                .target(HOST)
                .handler("wrapInner", "(IL" + OP + ";)I", ExtrasFixture.WRAP_OPERATION,
                        ann -> ann.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_3);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, OP, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue",
                                    "()I", false);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        // outer：(a, op) -> op.call(new Object[]{ a + 1 }) * 10。
        byte[] outerMixin = ExtrasFixture.mixin(OUTER_MIXIN)
                .target(HOST)
                .handler("wrapOuter", "(IL" + OP + ";)I", ExtrasFixture.WRAP_OPERATION,
                        ann -> ann.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";bump(I)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 1);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitTypeInsn(Opcodes.ANEWARRAY, "java/lang/Object");
                            body.visitInsn(Opcodes.DUP);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            body.visitInsn(Opcodes.ICONST_1);
                            body.visitInsn(Opcodes.IADD);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitInsn(Opcodes.AASTORE);
                            body.visitMethodInsn(Opcodes.INVOKEINTERFACE, OP, "call",
                                    "([Ljava/lang/Object;)Ljava/lang/Object;", true);
                            body.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Integer");
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Integer", "intValue",
                                    "()I", false);
                            body.visitIntInsn(Opcodes.BIPUSH, 10);
                            body.visitInsn(Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(host,
                List.of(mixinWithName(INNER_MIXIN, innerMixin), mixinWithName(OUTER_MIXIN, outerMixin)), true);

        List<InjectionEngine.LedgerEntry> rows = rowsOf(outcome);
        assertEquals(2, rows.size(), "两条 @WrapOperation 计划都必须各有一行台账，实际：" + outcome.ledger());
        for (InjectionEngine.LedgerEntry row : rows) {
            assertEquals(InjectionEngine.Status.APPLIED, row.status(),
                    "两条包装器都必须真正写进字节码，不许第二条因原指令被搬走而落空：" + row.describe());
        }

        // 链式语义 Outer(Inner(bump))：x=2 → outer 传 3 → inner 传 9 → bump(9)=10 → outer 乘 10 = 100。
        assertEquals(100, ((Integer) runMethod(outcome, "compute", new Class<?>[]{int.class}, new Object[]{2})).intValue());
    }

    // ------------------------------------------------------------------ 夹具辅助

    private static InjectionEngine.MixinSource mixinWithName(String internalName, byte[] bytes) {
        return new InjectionEngine.MixinSource(internalName, bytes);
    }

    private static InjectionEngine.Outcome install(byte[] host, List<InjectionEngine.MixinSource> mixins,
            boolean withOperationRuntime) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        if (withOperationRuntime) {
            hosts.put(OP, ExtrasFixture.operationInterface());
            hosts.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        }
        MIXIN_BYTES_BY_NAME.clear();
        for (InjectionEngine.MixinSource ms : mixins) {
            MIXIN_BYTES_BY_NAME.put(ms.className(), ms.bytes());
        }
        return ExtrasStage.install(new InjectionEngine.Outcome(Map.of(), List.of()), mixins,
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static List<InjectionEngine.LedgerEntry> rowsOf(InjectionEngine.Outcome outcome) {
        List<InjectionEngine.LedgerEntry> rows = new ArrayList<>();
        for (InjectionEngine.LedgerEntry row : outcome.ledger()) {
            if (row.kind().equals(ExtrasKind.WRAP_OPERATION.name())) {
                rows.add(row);
            }
        }
        return rows;
    }


    private static Object runMethod(InjectionEngine.Outcome outcome, String methodName, Class<?>[] paramTypes,
            Object[] args) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        classes.put("bench.ChainHost", outcome.transformedClasses().get(HOST));
        classes.put(OP, ExtrasFixture.operationInterface());
        classes.put(ExtrasFixture.OPERATION_RUNTIME, ExtrasFixture.operationRuntime());
        classes.putAll(MIXIN_BYTES_BY_NAME);
        // 把 Mixin 类也放进类表：非静态处理器若被合并或直接引用时不缺类；本测试处理器为静态，一并放入无害。
        for (Map.Entry<String, byte[]> e : outcome.transformedClasses().entrySet()) {
            classes.put(e.getKey().replace('/', '.'), e.getValue());
        }
        ClassLoader loader = ExtrasFixture.loaderOf(classes);
        Class<?> hostClass = Class.forName("bench.ChainHost", true, loader);
        Object instance = hostClass.getDeclaredConstructor().newInstance();
        Method method = hostClass.getMethod(methodName, paramTypes);
        return method.invoke(instance, args);
    }
}
