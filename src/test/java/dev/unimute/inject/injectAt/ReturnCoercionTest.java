package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.AtKind;
import dev.unimute.inject.TypeAssignability;
import dev.unimute.inject.arg.ArgAt;
import dev.unimute.inject.arg.ArgKind;
import dev.unimute.inject.arg.ArgPlan;
import dev.unimute.inject.arg.ArgPoint;
import dev.unimute.inject.arg.HandlerRef;
import dev.unimute.inject.arg.MemberRef;
import dev.unimute.inject.arg.ArgTransform;
import dev.unimute.inject.arg.Slice;
import dev.unimute.inject.redirect.RedirectTransform;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 处理器返回值与落点类型不一致时，字节码里到底写了什么指令。
 *
 * <p>来由是 P0-3：{@code @Redirect} 的处理器的返回类型与被替换调用不一致时（目标返回 {@code long}、
 * 处理器返回 {@code int} 是最常见的一种），此前的实现要么整条拒绝，要么在别的入口漏过判据、留下缺
 * {@code I2L} 的坏字节码。后者是「注入期不报、加载期不报、直到那一段真的被执行才炸」的典型：
 * 矩阵只要测「能启动」，这类错误会全部漏过。
 *
 * <p>用例按「宽化 / 窄化 / 引用 / 装箱 / 拆箱 / 不可转」各一条，<b>每条的判据是反编译可见的指令</b>，
 * 不是"返回成功"。同一个探针还会被真的加载执行一次：{@code int} 处理器替 {@code long} 调用返回 7，
 * 宿主方法读回来必须是 {@code 7L}——结构性证据与运行期证据都要有。
 */
class ReturnCoercionTest {

    private static final String HOST = "bench.Host";
    private static final String HANDLER = "bench.Handler";
    private static final String CLOCK = "bench/Clock";
    private static final String CLOCK_CURRENT = "L" + CLOCK + ";current()J";
    private static final String COERCE = "Lorg/spongepowered/asm/mixin/injection/Coerce;";

    // ---------------------------------------------------------------- 指令采集

    /** 一个方法的指令序列：基本指令、调用、类型转换分开记，断言时才分得清「插了 I2L」与「插了 CHECKCAST」。 */
    private record Steps(List<String> items) {

        boolean has(String item) {
            return items.contains(item);
        }

        long count(String item) {
            return items.stream().filter(item::equals).count();
        }

        @Override
        public String toString() {
            return items.toString();
        }
    }

    private static Steps steps(byte[] bytes, String method, String descriptor) {
        List<String> items = new ArrayList<>();
        new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String methodDescriptor, String signature, String[] exceptions) {
                if (!name.equals(method) || !methodDescriptor.equals(descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitInsn(int opcode) {
                        items.add("insn " + opcode);
                    }

                    @Override
                    public void visitMethodInsn(
                            int opcode, String owner, String name, String methodDescriptor, boolean isInterface) {
                        items.add("call " + owner + "." + name + methodDescriptor);
                    }

                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        items.add("type " + opcode + " " + type);
                    }
                };
            }
        }, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        return new Steps(List.copyOf(items));
    }

    // ---------------------------------------------------------------- 合成的宿主与处理器

    /** 处理器类：一个 static 方法，返回类型由调用方给，方法体是常量 {@code value}；可选择在方法上标 {@code @Coerce}。 */
    private static byte[] handler(String name, String descriptor, Object value, boolean coerce) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HANDLER.replace('.', '/'), null,
                "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        if (coerce) {
            AnnotationVisitor annotation = method.visitAnnotation(COERCE, false);
            annotation.visitEnd();
        }
        method.visitCode();
        Type returned = Type.getReturnType(descriptor);
        switch (returned.getSort()) {
            case Type.LONG -> {
                method.visitLdcInsn(((Number) value).longValue());
                method.visitInsn(Opcodes.LRETURN);
            }
            case Type.FLOAT -> {
                method.visitLdcInsn(((Number) value).floatValue());
                method.visitInsn(Opcodes.FRETURN);
            }
            case Type.DOUBLE -> {
                method.visitLdcInsn(((Number) value).doubleValue());
                method.visitInsn(Opcodes.DRETURN);
            }
            case Type.ARRAY, Type.OBJECT -> {
                method.visitInsn(Opcodes.ACONST_NULL);
                method.visitInsn(Opcodes.ARETURN);
            }
            default -> {
                method.visitLdcInsn(((Number) value).intValue());
                method.visitInsn(Opcodes.IRETURN);
            }
        }
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * 宿主：一个 static 方法，方法体是「调用桩 → 丢掉返回值 → return」。
     *
     * <p>桩方法的返回类型由 {@code stubDescriptor} 决定，所以同一条宿主能承载宽化与窄化两个方向。
     */
    private static byte[] host(String method, String methodDescriptor, String stubDescriptor) {
        return TransformFixtures.classFile(HOST, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec(
                        method, methodDescriptor, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        visitor -> {
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, CLOCK, "current", stubDescriptor, false);
                            Type returned = Type.getReturnType(stubDescriptor);
                            if (returned.getSort() == Type.VOID) {
                                visitor.visitInsn(Opcodes.RETURN);
                                return;
                            }
                            visitor.visitInsn(returned.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
                            visitor.visitInsn(Opcodes.RETURN);
                        })));
    }

    private static TransformResult redirect(byte[] host, byte[] handlerBytes, String handlerMember,
            String stubDescriptor, TypeAssignability types) {
        return redirect(host, "run", "()V", handlerBytes, handlerMember, stubDescriptor, types);
    }

    private static TransformResult redirect(byte[] host, String targetMethod, String targetDescriptor,
            byte[] handlerBytes, String handlerMember, String stubDescriptor, TypeAssignability types) {
        return redirect(host, targetMethod, targetDescriptor, TransformFixtures.handlers(handlerBytes),
                handlerMember, stubDescriptor, types);
    }

    private static TransformResult redirect(byte[] host, String targetMethod, String targetDescriptor,
            HandlerLookup handlers, String handlerMember, String stubDescriptor, TypeAssignability types) {
        String atTarget = CLOCK_CURRENT.substring(0, CLOCK_CURRENT.length() - 1)
                + stubDescriptor.substring(stubDescriptor.lastIndexOf(')') + 1);
        return RedirectTransform.apply(
                host,
                List.of(TransformFixtures.redirectPlan(
                        targetMethod, targetDescriptor, handlerMember, AtKind.INVOKE, atTarget, null)),
                handlers,
                Map.of(),
                types);
    }

    private static TransformResult.Transformed accepted(TransformResult result) {
        String detail = result instanceof TransformResult.Rejected rejected
                ? rejected.rejections().stream().map(TransformRejection::summary).toList().toString()
                : "";
        return assertInstanceOf(TransformResult.Transformed.class, result, detail);
    }

    private static List<String> codesOf(TransformResult result) {
        return assertInstanceOf(TransformResult.Rejected.class, result).rejections().stream()
                .map(rejection -> rejection.code().name())
                .toList();
    }

    private static TypeAssignability hierarchy(TypeAssignability.Answer answer) {
        return (from, to) -> answer;
    }

    // ---------------------------------------------------------------- 用例

    @Test
    void identicalReturnTypesWriteNoInstructionAtAll() {
        // 唯一变量就是返回类型：同型时连 CHECKCAST 都不该出现（多一条指令就是多一份「我们改过它」的假象）。
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()J"), handler("current", "()J", 0L, false), "current()J", "()J",
                TypeAssignability.NONE));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertEquals(List.of("call " + HANDLER.replace('.', '/') + ".current()J", "insn " + Opcodes.POP2, "insn " + Opcodes.RETURN),
                steps.items(), "同型返回不该插任何转换指令，实际：" + steps);
    }

    @Test
    void intHandlerForLongCallGetsI2L() {
        // P0-3 的证伪探针：处理器返回 int，目标返回 long。没有 I2L，校验器判的是「找到 int、要 long」。
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()J"), handler("current", "()I", 7, false), "current()I", "()J",
                TypeAssignability.NONE));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertEquals(List.of(
                        "call " + HANDLER.replace('.', '/') + ".current()I",
                        "insn " + Opcodes.I2L,
                        "insn " + Opcodes.POP2,
                        "insn " + Opcodes.RETURN),
                steps.items(), "int 处理器替 long 调用必须补 I2L，实际：" + steps);
    }

    @Test
    void intHandlerForLongCallRunsAndReturnsTheWidenedValue() throws Exception {
        // 结构性证据之上补一条运行期证据：7 读回来必须是 7L。
        byte[] hostBytes = TransformFixtures.classFile(HOST, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec(
                        "read", "()J", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        visitor -> {
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, CLOCK, "current", "()J", false);
                            visitor.visitInsn(Opcodes.LRETURN);
                        })));
        byte[] handlerBytes = handler("current", "()I", 7, false);
        String member = "current()I";
        HandlerLookup merged = new MergedHandlerLookup(
                TransformFixtures.handlers(handlerBytes),
                Map.of(HANDLER + "#" + member, new HandlerMethod(
                        HANDLER.replace('.', '/'), "current", "()I",
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, false)));
        TransformResult.Transformed transformed = accepted(redirect(
                hostBytes, "read", "()J", merged, member, "()J", TypeAssignability.NONE));

        Map<String, byte[]> classes = Map.of(HOST, transformed.bytes(), HANDLER, handlerBytes);
        ClassLoader loader = new ClassLoader("return-coercion-fixture", ClassLoader.getPlatformClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                byte[] bytes = classes.get(name);
                if (bytes == null) {
                    return super.findClass(name);
                }
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        Class<?> hostClass = loader.loadClass(HOST);
        Method read = hostClass.getMethod("read");
        assertEquals(7L, read.invoke(null), "宽度转换之后的返回值必须还是那个数：I2L 是放大不是截断");
    }

    @Test
    void longHandlerForIntCallGetsL2I() {
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()I"), handler("current", "()J", 5L, false), "current()J", "()I",
                TypeAssignability.NONE));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertTrue(steps.items().contains("insn " + Opcodes.L2I),
                "long 处理器替 int 调用必须补 L2I（截断是 JVM 规定的语义，不是我们选的），实际：" + steps);
    }

    @Test
    void narrowerReferenceHandlerGetsCheckcastToTheTargetType() {
        // 引用方向的窄化仍然以 @Coerce 为前提：处理器声明返回父类型 Base，落点要 Ticker。
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()Lbench/Ticker;"), handler("current", "()Lbench/Base;", 0, true),
                "current()Lbench/Base;", "()Lbench/Ticker;", hierarchy(TypeAssignability.Answer.YES)));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertTrue(steps.items().contains("type " + Opcodes.CHECKCAST + " bench/Ticker"),
                "@Coerce 的宽返回必须补 CHECKCAST 到落点类型，实际：" + steps);
    }

    @Test
    void subtypeReturnNeedsNoCheckcast() {
        // 反过来那一档：处理器声明的是落点类型的子类型，JVM 直接接受，插 CHECKCAST 是多余指令。
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()Lbench/Base;"), handler("current", "()Lbench/Ticker;", 0, true),
                "current()Lbench/Ticker;", "()Lbench/Base;",
                (from, to) -> "bench/Ticker".equals(from) ? TypeAssignability.Answer.YES
                        : TypeAssignability.Answer.NO));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertTrue(!steps.items().contains("type " + Opcodes.CHECKCAST + " bench/Base"),
                "子类型赋给父类型不需要强转，实际：" + steps);
    }

    @Test
    void primitiveReturnIsBoxedForAWrapperCallsite() {
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()Ljava/lang/Integer;"), handler("current", "()I", 3, false), "current()I",
                "()Ljava/lang/Integer;", TypeAssignability.NONE));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertTrue(steps.items().contains("call java/lang/Integer.valueOf(I)Ljava/lang/Integer;"),
                "int 处理器替 Integer 落点必须装箱（valueOf），实际：" + steps);
    }

    @Test
    void wrapperReturnIsUnboxedForAPrimitiveCallsite() {
        TransformResult.Transformed transformed = accepted(redirect(
                host("run", "()V", "()I"), handler("current", "()Ljava/lang/Integer;", 0, false),
                "current()Ljava/lang/Integer;", "()I", TypeAssignability.NONE));

        Steps steps = steps(transformed.bytes(), "run", "()V");
        assertTrue(steps.items().contains("call java/lang/Integer.intValue()I"),
                "Integer 处理器替 int 落点必须拆箱（intValue），实际：" + steps);
    }

    @Test
    void unboxingFromObjectWithoutCoerceIsOurOwnDebt() {
        // Object → int 要「强转 + 拆箱」两步，上游不认这种签名：归我方债，不许当成模组写错。
        List<String> codes = codesOf(redirect(
                host("run", "()V", "()I"), handler("current", "()Ljava/lang/Object;", 0, false),
                "current()Ljava/lang/Object;", "()I", TypeAssignability.NONE));

        assertTrue(codes.contains("HANDLER_COERCION_UNSUPPORTED"),
                "从 Object 拆箱没标 @Coerce 是我们的能力边界，归我方债：" + codes);
    }

    @Test
    void incompatiblePrimitiveReturnIsAModDefect() {
        // 基本类型 → String 之间没有任何 JVM 转换：模组写错了签名，不能由我们猜一个。
        List<String> codes = codesOf(redirect(
                host("run", "()V", "()Ljava/lang/String;"), handler("current", "()I", 0, false), "current()I",
                "()Ljava/lang/String;", TypeAssignability.NONE));

        assertTrue(codes.contains("REDIRECT_HANDLER_DESCRIPTOR_MISMATCH"),
                "没有转换方向就是模组缺陷（装箱到 Integer 之后仍是不可赋值），实际：" + codes);
    }

    @Test
    void modifyArgReturnIsWidenedToTheArgumentType() {
        // @ModifyArg 一侧同一条判据：那一格是 long，处理器收 long 却返回 int，得在处理器调用后补 I2J。
        byte[] hostBytes = TransformFixtures.classFile(HOST, "java/lang/Object", List.of(),
                List.of(new TransformFixtures.MethodSpec(
                        "sink", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        visitor -> {
                            visitor.visitLdcInsn(1L);
                            visitor.visitMethodInsn(Opcodes.INVOKESTATIC, "bench/Downstream", "take", "(J)V", false);
                            visitor.visitInsn(Opcodes.RETURN);
                        })));
        ArgPlan plan = new ArgPlan(
                ArgKind.MODIFY_ARG, "bench.Host", "sink", "()V",
                new ArgAt(AtKind.INVOKE,
                        Optional.of(MemberRef.parseMethod("Lbench/Downstream;take(J)V").orElseThrow()),
                        OptionalInt.empty(), ArgAt.Shift.NONE, ArgAt.Specifier.DEFAULT),
                Slice.whole(), OptionalInt.of(0), OptionalInt.empty(), OptionalInt.empty(), List.of(), false,
                new HandlerRef("current", "(J)I"), "bench.Mixin", "ModifyArg");
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "bench/Mixin", null,
                "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "current", "(J)I",
                null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.LLOAD, 0);
        method.visitInsn(Opcodes.L2I);
        method.visitInsn(Opcodes.IRETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        byte[] handlerBytes = writer.toByteArray();
        HandlerMethod handler = TransformFixtures.handlers("bench.Mixin", handlerBytes)
                .find("bench.Mixin", "current(J)I")
                .orElseThrow(() -> new AssertionError("处理器表里必须有刚合成的 current(J)I"));

        TransformResult argResult = ArgTransform.apply(hostBytes, plan,
                        List.of(new ArgPoint(1, Opcodes.INVOKESTATIC, "INVOKESTATIC Lbench/Downstream;take(J)V",
                                OptionalInt.of(0), OptionalInt.empty())),
                        handler, Map.of(), TypeAssignability.NONE);
        TransformResult.Transformed transformed = assertInstanceOf(
                TransformResult.Transformed.class, argResult,
                argResult instanceof TransformResult.Rejected rejected
                        ? rejected.rejections().stream().map(TransformRejection::summary).toList().toString()
                        : "");

        Steps steps = steps(transformed.bytes(), "sink", "()V");
        assertTrue(steps.items().contains("insn " + Opcodes.I2L),
                "@ModifyArg 的处理器返回 int、那一格是 long，必须补 I2J（ASM 里写作 I2L），实际：" + steps
                        + "；指令序列里没有 I2J 就等于这一格会以错误的宽度递下去");
    }

    @Test
    void conversionUnitKeepsSameTypeUntouched() {
        ReturnConversion.Outcome outcome = ReturnConversion.between(
                "probe", Type.LONG_TYPE, Type.LONG_TYPE, false, TypeAssignability.NONE,
                TransformRejectionCode.REDIRECT_HANDLER_DESCRIPTOR_MISMATCH);

        assertTrue(outcome.accepted());
        assertTrue(outcome.conversion().isEmpty(), "同型必须给出空转换，实际：" + outcome.conversion().describe());
    }
}
