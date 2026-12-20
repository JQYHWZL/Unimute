package dev.unimute.inject.injectAt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionKind;
import dev.unimute.inject.InjectionPlan;
import dev.unimute.inject.InjectionPoint;
import dev.unimute.inject.LocalsCapture;
import dev.unimute.inject.SourceRef;
import dev.unimute.inject.verify.ByteVerifier;
import dev.unimute.inject.verify.ClassVerdict;
import dev.unimute.inject.verify.VerifyCheck;
import dev.unimute.inject.verify.VerifyStep;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 取消短路那一刻的<b>出口栈平衡</b>：{@code @Inject} 的落点上可能还压着这一条指令的操作数
 * （{@code @At("INVOKE")} 的接收者与实参、{@code PUT_FIELD} 的接收者与值…），取消路径要在那一刻
 * {@code xRETURN}，多一个没被消费的值就让整类过不了校验。
 *
 * <p>为什么这条必须在这里钉：HotSpot 的运行期<b>不会</b>因为出口多一个值就崩，所以这条坏字节不会在游戏里
 * 暴露——它只会在后续改动上继续算错。真实事故是 {@code ExplosionStartHook} 的三条钩子：{@code @At("INVOKE")}
 * 落在 {@code explode()V} 上，`aload 15`（接收者）留在栈上，取消时 {@code ARETURN} 前栈上有两个值。
 *
 * <p>正例证明「丢的个数与宽度按原始字节码的栈形算」（{@code INVOKE} 丢 2 个、{@code RETURN} 一个都不丢），
 * 反例证明「把这几条 POP 拿掉，闸门就必须报出来」——只做正例等于把「校验器能抓到」这句话当成假设。
 */
class InjectCancelStackBalanceTest {

    private static final String HOST = "probe/CancelHost";
    private static final String MIXIN = "probe.CancelMixin";
    private static final String HANDLER = "probe/CancelHandler";
    private static final String CI = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String CIR =
            "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";

    /** {@code tick(String)String}：调用那一刻栈上是「接收者 + 实参」两个值。 */
    private static byte[] instanceInvokeHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, HOST, "helper", "(Ljava/lang/String;)Ljava/lang/String;", false);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        MethodVisitor helper = writer.visitMethod(Opcodes.ACC_PUBLIC, "helper",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        helper.visitCode();
        helper.visitVarInsn(Opcodes.ALOAD, 1);
        helper.visitInsn(Opcodes.ARETURN);
        helper.visitMaxs(0, 0);
        helper.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code tick(String)V} 静态：{@code PUT_FIELD} 那一刻栈上是「接收者 + 值」两个值。 */
    private static byte[] staticFieldWriteHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "value", "Ljava/lang/String;", null, null).visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick",
                "(L" + HOST + ";Ljava/lang/String;)V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitVarInsn(Opcodes.ALOAD, 1);
        method.visitFieldInsn(Opcodes.PUTFIELD, HOST, "value", "Ljava/lang/String;");
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code tick(String)String} 静态：调用那一刻栈上只有那个实参（没有接收者）。 */
    private static byte[] staticInvokeHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        MethodVisitor helper = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "helper",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        helper.visitCode();
        helper.visitVarInsn(Opcodes.ALOAD, 0);
        helper.visitInsn(Opcodes.ARETURN);
        helper.visitMaxs(0, 0);
        helper.visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick",
                "(Ljava/lang/String;)Ljava/lang/String;", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "helper", "(Ljava/lang/String;)Ljava/lang/String;", false);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code tick()V} 静态：HEAD 那一刻栈上什么也没有。 */
    private static byte[] headHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** {@code tick()I} 静态：RETURN 那一刻栈上是返回值本身（它由暂存槽交给 ci，取消路径上不该再丢）。 */
    private static byte[] returnValueHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HOST, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()I", null, null);
        method.visitCode();
        method.visitIntInsn(Opcodes.BIPUSH, 7);
        method.visitInsn(Opcodes.IRETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 处理器类 {@code probe/CancelHandler}：成员静态，返回该描述符的默认值。 */
    private static byte[] handler(String... members) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, HANDLER, null, "java/lang/Object", null);
        for (String member : members) {
            int parenthesis = member.indexOf('(');
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                    member.substring(0, parenthesis), member.substring(parenthesis), null, null);
            method.visitCode();
            method.visitInsn(Opcodes.RETURN);
            method.visitMaxs(0, 0);
            method.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static InjectionPlan plan(String member, dev.unimute.inject.AtKind kind, String atTarget,
            String handlerMember) {
        int parenthesis = member.indexOf('(');
        return new InjectionPlan(
                HOST.replace('/', '.'),
                member.substring(0, parenthesis),
                Optional.of(member.substring(parenthesis)),
                InjectionKind.INJECT,
                handlerMember,
                Optional.of(new InjectionPoint(kind, Optional.ofNullable(atTarget), OptionalInt.empty())),
                Optional.empty(),
                new SourceRef(MIXIN, "@Inject", handlerMember),
                true,
                member,
                Optional.empty(),
                OptionalInt.empty(),
                OptionalInt.empty(),
                Optional.empty(),
                OptionalInt.empty(),
                Optional.empty(),
                LocalsCapture.NO_CAPTURE);
    }

    private static byte[] transform(byte[] host, byte[] handlerBytes, InjectionPlan plan) {
        TransformResult result = InjectTransform.apply(host, List.of(plan),
                HandlerTable.of(Map.of(MIXIN, handlerBytes)), Map.of());
        return assertInstanceOf(TransformResult.Transformed.class, result, () -> "变换应当成功: " + result).bytes();
    }

    private static ClassVerdict verify(byte[] host, byte[] handlerBytes, byte[] transformed) {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host);
        table.put(HANDLER, handlerBytes);
        return ByteVerifier.of(table).verify(transformed);
    }

    /** 方法里的 {@code POP}/{@code POP2} 条数（按落点在该方法里的第几条指令，从 0 起）。 */
    private static int pops(byte[] bytes, String member) {
        String[] split = split(member);
        int[] count = {0};
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                if (!name.equals(split[0]) || !descriptor.equals(split[1])) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.POP || opcode == Opcodes.POP2) {
                            count[0]++;
                        }
                    }
                };
            }
        }, 0);
        return count[0];
    }

    /** 把方法里的 POP/POP2 全部拿掉：还原成修之前那份「多留一个值」的字节码。 */
    private static byte[] withoutPops(byte[] bytes, String member) {
        String[] split = split(member);
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        ClassVisitor stripper = new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                MethodVisitor plain = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (plain == null || !name.equals(split[0]) || !descriptor.equals(split[1])) {
                    return plain;
                }
                return new MethodVisitor(Opcodes.ASM9, plain) {
                    @Override
                    public void visitInsn(int opcode) {
                        if (opcode == Opcodes.POP || opcode == Opcodes.POP2) {
                            return;
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        };
        reader.accept(stripper, 0);
        return writer.toByteArray();
    }

    private static String[] split(String member) {
        int parenthesis = member.indexOf('(');
        return new String[] {member.substring(0, parenthesis), member.substring(parenthesis)};
    }

    // ── 正例：四个落点形态各自的出口栈平衡 ────────────────────────────────────

    @Test
    void aCancellableInjectAtAnInvokeDropsBothPendingOperandsOnTheCancelPath() {
        byte[] host = instanceInvokeHost();
        byte[] handlerBytes = handler("cancel(Ljava/lang/String;" + CIR + ")V");
        InjectionPlan plan = plan("tick(Ljava/lang/String;)Ljava/lang/String;", dev.unimute.inject.AtKind.INVOKE,
                "L" + HOST + ";helper(Ljava/lang/String;)Ljava/lang/String;", "cancel(Ljava/lang/String;" + CIR + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(2, pops(transformed, "tick(Ljava/lang/String;)Ljava/lang/String;"),
                "调用那一刻栈上是「接收者 + 实参」两个值，取消路径要各丢一个");
        ClassVerdict verdict = verify(host, handlerBytes, transformed);
        assertEquals(VerifyStep.Result.PASS, verdict.step(VerifyCheck.FRAMES).result(),
                () -> "改写后必须过帧校验: " + verdict.failureLine().orElse(""));
    }

    @Test
    void aCancellableInjectAtAFieldWriteDropsTheReceiverAndTheValue() {
        byte[] host = staticFieldWriteHost();
        byte[] handlerBytes = handler("cancel(L" + HOST + ";Ljava/lang/String;" + CI + ")V");
        InjectionPlan plan = plan("tick(L" + HOST + ";Ljava/lang/String;)V", dev.unimute.inject.AtKind.FIELD,
                "L" + HOST + ";value:Ljava/lang/String;", "cancel(L" + HOST + ";Ljava/lang/String;" + CI + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(2, pops(transformed, "tick(L" + HOST + ";Ljava/lang/String;)V"),
                "PUTFIELD 那一刻栈上是「接收者 + 值」，两个都要丢");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result());
    }

    @Test
    void aCancellableInjectAtHeadDropsNothingBecauseTheStackIsEmpty() {
        byte[] host = headHost();
        byte[] handlerBytes = handler("cancel(" + CI + ")V");
        InjectionPlan plan = plan("tick()V", dev.unimute.inject.AtKind.HEAD, null, "cancel(" + CI + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(0, pops(transformed, "tick()V"), "HEAD 那一刻栈是空的，一条 POP 都不该有");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result());
    }

    @Test
    void aCancellableInjectAtReturnKeepsTheValueItTookOffTheStack() {
        byte[] host = returnValueHost();
        byte[] handlerBytes = handler("cancel(" + CIR + ")V");
        InjectionPlan plan = plan("tick()I", dev.unimute.inject.AtKind.RETURN, null, "cancel(" + CIR + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(0, pops(transformed, "tick()I"),
                "返回值先被存进暂存槽、取消时再从 ci 取回，取消路径上没有多余的值可丢——多丢一条就是把返回值丢了");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result());
    }

    @Test
    void aCancellableInjectAtAStaticInvokeDropsOnlyTheArguments() {
        byte[] host = staticInvokeHost();
        byte[] handlerBytes = handler("cancel(Ljava/lang/String;" + CIR + ")V");
        InjectionPlan plan = plan("tick(Ljava/lang/String;)Ljava/lang/String;", dev.unimute.inject.AtKind.INVOKE,
                "L" + HOST + ";helper(Ljava/lang/String;)Ljava/lang/String;",
                "cancel(Ljava/lang/String;" + CIR + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(1, pops(transformed, "tick(Ljava/lang/String;)Ljava/lang/String;"),
                "static 调用那一刻栈上只有实参一个值：只丢一个，多丢就是把形参也丢了");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result());
    }

    @Test
    void aCancellableInjectAtTailTreatsTheReturnValueTheSameWayAsReturn() {
        byte[] host = returnValueHost();
        byte[] handlerBytes = handler("cancel(" + CIR + ")V");
        InjectionPlan plan = plan("tick()I", dev.unimute.inject.AtKind.TAIL, null, "cancel(" + CIR + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);

        assertEquals(0, pops(transformed, "tick()I"),
                "TAIL 落在 xRETURN 前时返回值先被暂存，取消路径上没有多余的值");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result());
    }

    // ── 反例：把丢操作数的那几条拿掉，闸门必须报出来 ──────────────────────────

    @Test
    void withoutTheDropsTheGateReportsTheExtraValueAtTheExit() {
        byte[] host = instanceInvokeHost();
        byte[] handlerBytes = handler("cancel(Ljava/lang/String;" + CIR + ")V");
        InjectionPlan plan = plan("tick(Ljava/lang/String;)Ljava/lang/String;", dev.unimute.inject.AtKind.INVOKE,
                "L" + HOST + ";helper(Ljava/lang/String;)Ljava/lang/String;", "cancel(Ljava/lang/String;" + CIR + ")V");

        byte[] transformed = transform(host, handlerBytes, plan);
        byte[] broken = withoutPops(transformed, "tick(Ljava/lang/String;)Ljava/lang/String;");

        ClassVerdict verdict = verify(host, handlerBytes, broken);
        assertTrue(verdict.failed(), "少了这几条 POP，xRETURN 前栈上就多一个值，校验必须报出来");
        assertEquals(VerifyCheck.FRAMES, verdict.failure().orElseThrow().check(),
                "报的必须是帧这一项（step=1），不是成员索引或异常表");
        assertEquals(VerifyStep.Result.PASS, verify(host, handlerBytes, transformed).step(VerifyCheck.FRAMES).result(),
                "同一份改写加上这几条 POP 就是通过的：差别只在丢没丢那几个值");
    }

    /** 这一组用例的判据自身也要有一条：{@code ByteVerifier} 真的会在「出口多一个值」上报帧错。 */
    @Test
    void theGateItselfRejectsAMethodThatReturnsWithTwoValues() {
        byte[] broken = new ClassWriter(ClassWriter.COMPUTE_MAXS) {
            {
                visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "probe/BrokenHost", null, "java/lang/Object", null);
                MethodVisitor method = visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()I", null, null);
                method.visitCode();
                method.visitInsn(Opcodes.ICONST_1);
                method.visitInsn(Opcodes.ICONST_2);
                method.visitInsn(Opcodes.IRETURN);
                method.visitMaxs(0, 0);
                method.visitEnd();
                visitEnd();
            }
        }.toByteArray();

        ClassVerdict verdict = ByteVerifier.of(Map.of("probe/BrokenHost", broken)).verify(broken);
        assertTrue(verdict.failed(), "出口栈上多一个值必须被判出来");
        assertEquals(VerifyCheck.FRAMES, verdict.failure().orElseThrow().check());
        assertEquals(List.of(), new ArrayList<>(verdict.unjudged()), "这一条不该落成「判不了」");
    }
}
