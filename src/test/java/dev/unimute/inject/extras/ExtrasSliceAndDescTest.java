package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 自研单数 {@code slice = @Slice(from=..., to=...)} 与 MixinExtras 侧 {@code @At.desc} 的专项行为测试。
 *
 * <p>覆盖两类最容易「编译过、台账看起来漂亮、实际窗口或筛选错位」的路径：
 * <ol>
 *   <li>区间闭区间边界、缺省 {@code to=TAIL}、显式 {@code id} 与 {@code @At.slice} 指认匹配；
 *       以及三类拒绝路径（id 不匹配、端点不匹配、端点 {@code ONE} 多条候选不唯一），拒绝时必须不改宿主字节。</li>
 *   <li>{@code @At.desc} 按 {@code owner/value/ret/args} 筛选成员、{@code ordinal} 在筛选结果上取第 N 条，
 *       以及 {@code target} 与 {@code desc} 同写时带码拒绝。</li>
 * </ol>
 */
class ExtrasSliceAndDescTest {
    private static final String HOST = "bench/SliceDescHost";
    private static final String HOST_DOT = "bench.SliceDescHost";
    private static final String MIXIN_NAME = "bench/SliceDescMixin";
    private static final String BUMP_TARGET = "L" + HOST + ";bump(I)I";
    private static final String DESC_ANNOTATION = "Lorg/spongepowered/asm/mixin/injection/Desc;";
    private static byte[] lastMixinBytes;

    // ------------------------------------------------------------------ @Slice 正向窗口

    @Test
    void sliceClosedIntervalFromOrdinal0ToOrdinal1ModifiesOnlyFirstTwoCalls() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, null, null);
                    writeSingleSlice(rawAv(ann), null, fromTo(0), fromTo(1));
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // bump(1)=1, bump(2)=2, bump(3)=3；闭区间 [第0处bump, 第1处bump] 内改前两处：10 + 20 + 3 = 33。
        assertEquals(33, invokeInt(outcome, "sliceTarget"));
    }

    @Test
    void sliceDefaultsToTailWhenToOmittedModifiesFromSecondBumpToEnd() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, null, null);
                    writeSingleSlice(rawAv(ann), null, fromTo(1), null);
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // from 在第 1 处 bump、to 缺省 TAIL：改第 1、2 处 → 1 + 20 + 30 = 51。
        assertEquals(51, invokeInt(outcome, "sliceTarget"));
    }

    @Test
    void explicitSliceIdMatchesAtSliceReference() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, "winA", null);
                    writeSingleSlice(rawAv(ann), "winA", fromTo(2), fromTo(2));
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // 只圈第 2 处（ordinal=2）那一处 bump(3) → 1 + 2 + 30 = 33。
        assertEquals(33, invokeInt(outcome, "sliceTarget"));
    }

    // ------------------------------------------------------------------ @Slice 负向拒绝（绝不退化全方法）

    @Test
    void atSliceMismatchingExplicitIdIsRefusedWithoutRewritingBytes() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, "winB", null);
                    writeSingleSlice(rawAv(ann), "winA", fromTo(0), fromTo(1));
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = singleRow(outcome);
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals("AT_SLICE_SELECTION_UNSUPPORTED", row.code(), row.describe());
        assertNull(outcome.transformedClasses().get(HOST), "被拒绝的 slice 不得改写宿主字节");
    }

    @Test
    void sliceEndpointUnmatchedIsRefusedWithoutFallbackToWholeMethod() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, null, null);
                    writeSingleSlice(rawAv(ann), null,
                            new Endpoint("INVOKE", "L" + HOST + ";noSuchCall(I)I", null), null);
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = singleRow(outcome);
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals("SLICE_ENDPOINT_UNMATCHED", row.code(), row.describe());
        assertNull(outcome.transformedClasses().get(HOST), "端点不匹配绝不能退化成全方法注入");
    }

    @Test
    void sliceEndpointOneSpecifierWithMultipleMatchesIsRefused() throws Exception {
        byte[] host = sliceHost();
        byte[] mixin = mixinWith(handlerSpec(
                ann -> {
                    ann.strings("method", "sliceTarget()I");
                    writeAtArray(rawAv(ann), "INVOKE", BUMP_TARGET, null, null, null);
                    writeSingleSlice(rawAv(ann), null,
                            new Endpoint("INVOKE:ONE", BUMP_TARGET, null), null);
                },
                true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = singleRow(outcome);
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals("SLICE_ENDPOINT_NOT_UNIQUE", row.code(), row.describe());
        assertNull(outcome.transformedClasses().get(HOST), "ONE 端点多候选时绝不能猜一条或退化全方法");
    }

    // ------------------------------------------------------------------ @At.desc 正向筛选

    @Test
    void descFiltersByOwnerValueAndReturnType() throws Exception {
        byte[] host = descHost();
        byte[] mixin = mixinWith(descHandlerSpec(
                desc -> {
                    desc.visit("owner", Type.getObjectType(HOST));
                    desc.visit("value", "other");
                    desc.visit("ret", Type.INT_TYPE);
                },
                null, null, "add100", 100, true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // bump(1)=1 + other(2)=20+100 + other(3)=30+100 + pair(5,6)=11 = 262。
        assertEquals(262, invokeInt(outcome, "descTarget"));
    }

    @Test
    void descWithOrdinalSelectsOnlyNthMatchInWindow() throws Exception {
        byte[] host = descHost();
        byte[] mixin = mixinWith(descHandlerSpec(
                desc -> {
                    desc.visit("owner", Type.getObjectType(HOST));
                    desc.visit("value", "other");
                    desc.visit("ret", Type.INT_TYPE);
                },
                1, null, "add100", 100, true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // ordinal=1 只选筛选结果里的第 2 处 other（即 other(3)）：1 + 20 + 130 + 11 = 162。
        assertEquals(162, invokeInt(outcome, "descTarget"));
    }

    @Test
    void descWithoutOwnerFiltersByArgsAndReturnType() throws Exception {
        byte[] host = descHost();
        byte[] mixin = mixinWith(descHandlerSpec(
                desc -> {
                    desc.visit("value", "pair");
                    AnnotationVisitor args = desc.visitArray("args");
                    args.visit(null, Type.INT_TYPE);
                    args.visit(null, Type.INT_TYPE);
                    args.visitEnd();
                    desc.visit("ret", Type.INT_TYPE);
                },
                null, null, "add1000", 1000, true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        assertApplied(outcome);
        // 只有 pair(5,6) 的参数描述符是 (II)、返回 I：1 + 20 + 30 + (11+1000) = 1062。
        assertEquals(1062, invokeInt(outcome, "descTarget"));
    }

    @Test
    void descTogetherWithNonBlankTargetIsRefusedWithoutRewritingBytes() throws Exception {
        byte[] host = descHost();
        byte[] mixin = mixinWith(descHandlerSpec(
                desc -> desc.visit("value", "other"),
                null, BUMP_TARGET, "add100", 100, true));
        InjectionEngine.Outcome outcome = install(host, mixin);
        InjectionEngine.LedgerEntry row = singleRow(outcome);
        assertEquals(InjectionEngine.Status.REFUSED, row.status(), row.describe());
        assertEquals("AT_ELEMENT_UNSUPPORTED", row.code(), row.describe());
        assertNull(outcome.transformedClasses().get(HOST), "target 与 desc 冲突时必须整条拒绝不改字节");
    }

    // ------------------------------------------------------------------ 宿主与 Mixin 夹具构造

    private interface AnnBody {
        void write(ExtrasFixture.AnnotationDraft draft);
    }

    private interface DescBody {
        void write(AnnotationVisitor desc);
    }

    private static byte[] sliceHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("sliceTarget", "()I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.ICONST_3);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }

    private static byte[] descHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("bump", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("other", "(I)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("pair", "(II)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("descTarget", "()I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "bump", "(I)I", false);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "other", "(I)I", false);
                    body.visitInsn(Opcodes.ICONST_3);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "other", "(I)I", false);
                    body.visitIntInsn(Opcodes.BIPUSH, 5);
                    body.visitIntInsn(Opcodes.BIPUSH, 6);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "pair", "(II)I", false);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }

    private record Endpoint(String value, String target, Integer ordinal) {
    }

    private record HandlerSpec(AnnBody body, boolean mul10, String customKind, int addend, boolean useCustom) {
    }

    private static HandlerSpec handlerSpec(AnnBody body, boolean mul10) {
        return new HandlerSpec(body, mul10, null, 0, false);
    }

    private static HandlerSpec descHandlerSpec(DescBody descBody, Integer ordinal, String target,
            String name, int addend, boolean useCustom) {
        return new HandlerSpec(draft -> {
            draft.strings("method", "descTarget()I");
            writeAtArray(rawAv(draft), "INVOKE", target, ordinal, null, descBody);
        }, false, name, addend, useCustom);
    }

    private static byte[] mixinWith(HandlerSpec spec) {
        String handlerDesc = "(I)I";
        return ExtrasFixture.mixin(MIXIN_NAME)
                .target(HOST)
                .handler(spec.customKind != null ? spec.customKind : (spec.mul10 ? "mul10" : "handler"),
                        handlerDesc, ExtrasFixture.MODIFY_EXPRESSION_VALUE,
                        spec.body::write,
                        body -> {
                            body.visitVarInsn(Opcodes.ILOAD, 0);
                            if (spec.customKind != null) {
                                body.visitIntInsn(Opcodes.SIPUSH, spec.addend);
                            } else {
                                body.visitIntInsn(Opcodes.BIPUSH, 10);
                            }
                            body.visitInsn(spec.customKind != null ? Opcodes.IADD : Opcodes.IMUL);
                            body.visitInsn(Opcodes.IRETURN);
                        })
                .build();
    }

    /** 从 AnnotationDraft 里取出它包装的 ASM AnnotationVisitor（同 unnamed module 反射，避免与框架的 at 数组写重）。 */
    private static AnnotationVisitor rawAv(ExtrasFixture.AnnotationDraft draft) {
        try {
            Field f = ExtrasFixture.AnnotationDraft.class.getDeclaredField("annotation");
            f.setAccessible(true);
            return (AnnotationVisitor) f.get(draft);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void writeAtArray(AnnotationVisitor av, String value, String target,
            Integer ordinal, String sliceRef, DescBody descBody) {
        AnnotationVisitor arr = av.visitArray("at");
        AnnotationVisitor at = arr.visitAnnotation(null, ExtrasFixture.AT);
        at.visit("value", value);
        if (target != null) {
            at.visit("target", target);
        }
        if (ordinal != null) {
            at.visit("ordinal", ordinal);
        }
        if (sliceRef != null) {
            at.visit("slice", sliceRef);
        }
        if (descBody != null) {
            AnnotationVisitor desc = at.visitAnnotation("desc", DESC_ANNOTATION);
            descBody.write(desc);
            desc.visitEnd();
        }
        at.visitEnd();
        arr.visitEnd();
    }

    private static Endpoint fromTo(int ordinal) {
        return new Endpoint("INVOKE", BUMP_TARGET, ordinal);
    }

    /** 写单数嵌套注解 slice = @Slice(id=..., from=@At(...), to=@At(...))；from/to 为 null 时不写该属性。 */
    private static void writeSingleSlice(AnnotationVisitor av, String id, Endpoint from, Endpoint to) {
        AnnotationVisitor slice = av.visitAnnotation("slice", ExtrasFixture.SLICE);
        if (id != null) {
            slice.visit("id", id);
        }
        if (from != null) {
            AnnotationVisitor f = slice.visitAnnotation("from", ExtrasFixture.AT);
            writeEndpointFields(f, from);
            f.visitEnd();
        }
        if (to != null) {
            AnnotationVisitor t = slice.visitAnnotation("to", ExtrasFixture.AT);
            writeEndpointFields(t, to);
            t.visitEnd();
        }
        slice.visitEnd();
    }

    private static void writeEndpointFields(AnnotationVisitor at, Endpoint e) {
        at.visit("value", e.value());
        if (e.target() != null) {
            at.visit("target", e.target());
        }
        if (e.ordinal() != null) {
            at.visit("ordinal", e.ordinal());
        }
    }

    // ------------------------------------------------------------------ 安装与运行断言

    private static InjectionEngine.Outcome install(byte[] host, byte[] mixin) {
        lastMixinBytes = mixin;
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host);
        List<InjectionEngine.MixinSource> mixins = List.of(new InjectionEngine.MixinSource(MIXIN_NAME, mixin));
        return ExtrasStage.install(new InjectionEngine.Outcome(Map.of(), List.of()), mixins,
                InjectionEngine.Targets.ofHosts(hosts));
    }

    private static InjectionEngine.LedgerEntry singleRow(InjectionEngine.Outcome outcome) {
        List<InjectionEngine.LedgerEntry> rows = outcome.ledger().stream()
                .filter(r -> r.kind().equals("MODIFY_EXPRESSION_VALUE") || r.mixinClass().contains("SliceDesc"))
                .toList();
        assertEquals(1, rows.size(), "期望该 Mixin 恰有一条台账，实际全部台账：" + outcome.ledger());
        return rows.get(0);
    }

    private static void assertApplied(InjectionEngine.Outcome outcome) {
        InjectionEngine.LedgerEntry row = singleRow(outcome);
        assertEquals(InjectionEngine.Status.APPLIED, row.status(),
                "预期注入落地，实际台账：" + row.describe() + " / 全部：" + outcome.ledger());
        assertNotNull(outcome.transformedClasses().get(HOST), "APPLIED 必须产出改写后的宿主字节");
    }

    private static int invokeInt(InjectionEngine.Outcome outcome, String methodName) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : outcome.transformedClasses().entrySet()) {
            classes.put(e.getKey().replace('/', '.'), e.getValue());
        }
        // 注入后的宿主回调 handler 所在的 Mixin 类：一并放进运行时类表，避免执行注入点时 NoClassDefFoundError
        classes.put(MIXIN_NAME, lastMixinBytes);
        classes.put("bench.SliceDescMixin", lastMixinBytes);
        ClassLoader loader = ExtrasFixture.loaderOf(classes);
        Class<?> hostClass = Class.forName(HOST_DOT, true, loader);
        Object instance = hostClass.getDeclaredConstructor().newInstance();
        Method method = hostClass.getMethod(methodName);
        Object value = method.invoke(instance);
        assertTrue(value instanceof Integer);
        return ((Integer) value).intValue();
    }
}
