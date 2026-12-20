package dev.unimute.inject.verify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;

/**
 * 四类检查的正反例：正例证明正常变换后的类一项都不过警，反例证明「第几步坏、坏在哪一项」说得准。
 *
 * <p>反例的口径是<b>唯一变量</b>：每一条反例都从同一份正例字节出发，只动一处（删一条 {@code POP}、
 * 改一个成员名、写坏一个槽位、改一个 catch 类型），并逐项断言另外三项仍然是 PASS——
 * 四条反例要证明的不是「能报出来」，而是「报在正确的那一项上」，四个检查项不许互相顶替。
 */
class ByteVerifierTest {

    /** 字段 {@code count:I} 与方法 {@code ping()V}：被引用的一方，放在类表里。 */
    private static final String HOST = "com/example/Host";

    /** 被校验的类：只做 {@code Host.count} 与 {@code Host.ping()} 这两个引用。 */
    private static final String PROBE = "com/example/Probe";

    // ------------------------------------------------------------------ 正例

    @Test
    void realJavacBytecodePassesAllFourChecks() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());
        table.put(PROBE, reader(true));

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertEquals(PROBE, verdict.classInternal());
        assertFalse(verdict.failed(), "正常变换后的字节码不许被任何一项拦下：" + verdict.failureLine());
        for (VerifyStep step : verdict.steps()) {
            assertEquals(VerifyStep.Result.PASS, step.result(),
                    "这一项不该报出来：" + step.describe() + " " + step.detail());
        }
        assertEquals(4, verdict.steps().size(), "四类检查每次都要跑满，漏一项等于那一项从来没生效");
    }

    @Test
    void javacCompiledFixtureWithBranchesAndCatchPassesAllFourChecks() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(Fixtures.HOST_TYPE, classBytes(Fixtures.Host.class));
        table.put(Fixtures.TARGET_TYPE, classBytes(Fixtures.Target.class));

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(Fixtures.TARGET_TYPE));

        assertFalse(verdict.failed(),
                "javac 产出的真实字节码（含分支、异常表、调试表）必须在四项上全过：" + verdict.failureLine());
    }

    // ------------------------------------------------------------------ 反例 1：帧

    @Test
    void removedPopIsReportedAtStepOneAsFrames() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict good = ByteVerifier.of(table).verify(reader(true));
        assertFalse(good.failed(), "删 POP 之前的同一份字节必须全过，否则这条反例证明不了任何事");

        ClassVerdict broken = ByteVerifier.of(table).verify(reader(false));

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.FRAMES, failed.check(), "栈不平必须报在帧这一项上");
        assertEquals(1, failed.check().step(), "帧是第 1 步");
        assertEquals("frames", failed.check().wire(), "失败行里的 check= 必须是帧的那个词");
        // 断的是**我们自己那一段判据**的措辞，不是「报了个栈字」：
        // ASM 的 Analyzer 不判出口处的栈形状（多留一个值它能一路推到 VerifyError），
        // 所以这一项必须由出口栈形状判据给出，不许靠 JVM 兜底。
        assertTrue(failed.detail().contains("出口处栈上应为"),
                "必须由我们自己的出口栈形状判据报出来（而不是等 JVM 抛 VerifyError）：" + failed.detail());
    }

    // ------------------------------------------------------------------ 反例 2：成员索引

    @Test
    void unknownMemberIsReportedAtStepFourAsMemberIndex() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict good = ByteVerifier.of(table).verify(caller("ping"));
        assertFalse(good.failed(), "改成员之前的同一份字节必须全过");

        // 名字与描述符**都不存在**（这里没有 long 返回值那一族成员）：这是正面否定，必须拒绝。
        ClassVerdict broken = ByteVerifier.of(table).verify(callWithDescriptor("gone", "()J"));

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.MEMBER_INDEX, failed.check(), "成员引用解析不到必须报在成员索引这一项上");
        assertEquals(4, failed.check().step(), "成员索引是第 4 步");
        assertEquals("member-index", failed.check().wire(), "失败行里的 check= 必须是成员索引的那个词");
        assertTrue(failed.detail().contains("gone"), "理由里必须带上解析不到的那个名字：" + failed.detail());
    }

    /**
     * 只有名字对不上、同描述符的成员确实存在时：记「判不了」，不记拒绝，也不记通过。
     *
     * <p>为什么不能拒绝：注入产物在装配层还要过一遍成员改名（{@code host/MemberNamespace}），它**只改名字、
     * 描述符一个字节不动**。在这个时点按名字判死，等于拿「还没改名」当「引用了不存在的成员」——
     * 内置钩子读 {@code class_2818.sentZ}（宿主表里是 {@code field_xxxxx}）就是这个形态，误杀会当场
     * 把内置钩子整类拒掉。而描述符对不上改名改不出来，所以那一档照旧拒绝。
     */
    @Test
    void aNameOnlyMismatchIsUnjudgedNotRefused() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict verdict = ByteVerifier.of(table).verify(callWithDescriptor("gone", "()V"));

        assertFalse(verdict.failed(), "名字可能只是在投影前命名空间里，不许据此拒绝：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.UNJUDGED, verdict.step(VerifyCheck.MEMBER_INDEX).result(),
                "也不许记成通过：这一条我们确实判不了");
        assertTrue(verdict.step(VerifyCheck.MEMBER_INDEX).detail().contains("投影前"),
                "理由要说出为什么判不了：" + verdict.step(VerifyCheck.MEMBER_INDEX).detail());
    }

    @Test
    void memberIndexRejectsWrongDescriptor() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        // 名字对、描述符错：上游映射里同描述符两个成员是常态，所以判据必须「名字 + 描述符」逐字比。
        ClassVerdict broken = ByteVerifier.of(table).verify(callWithDescriptor("ping", "()I"));

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.MEMBER_INDEX, failed.check(), "描述符不等也是成员索引这一项的问题");
    }

    /**
     * 复刻 CI 上真实踩到的形态：内置钩子读 {@code class_2818.sentZ}，而宿主表里那个字段叫 {@code field_xxxxx}。
     *
     * <p>装配层随后会按改名表把名字投影过去（{@code host/MemberNamespace}，只改名字、描述符不动），
     * 所以在引擎这一侧按名字判死 = 拿「还没改名」当「引用了不存在的成员」，会把内置钩子整类拒掉。
     * 这一条钉住：同描述符、名字不同 → 判不了；同名字、描述符不同 → 才是真缺陷。
     */
    @Test
    void aMemberNameInAnotherNamespaceIsUnjudged() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put("net/minecraft/class_2818", obfuscatedHost());
        table.put(PROBE, readObfuscatedField("sentZ", "I"));

        ClassVerdict verdict = ByteVerifier.of(table).verify(table.get(PROBE));

        assertFalse(verdict.failed(), "名字可能只是在投影前命名空间里，不许据此拒绝：" + verdict.failureLine());
        assertEquals(VerifyStep.Result.UNJUDGED, verdict.step(VerifyCheck.MEMBER_INDEX).result(),
                "也不许记成通过：这一条我们确实判不了");
    }

    @Test
    void aSameNameButWrongDescriptorIsStillRefused() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put("net/minecraft/class_2818", obfuscatedHost());
        table.put(PROBE, readObfuscatedField("sentZ", "J"));

        VerifyStep failed = singleFailure(ByteVerifier.of(table).verify(table.get(PROBE)));

        assertEquals(VerifyCheck.MEMBER_INDEX, failed.check(), "描述符对不上改名改不出来，必须拒绝");
    }

    // ------------------------------------------------------------------ 反例 3：局部变量表

    @Test
    void outOfRangeLocalVariableSlotIsReportedAtStepTwo() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict broken = ByteVerifier.of(table).verify(readerWithStraySlot());

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.LOCAL_VARIABLE_TABLE, failed.check(), "槽位越界必须报在局部变量表这一项上");
        assertEquals(2, failed.check().step(), "局部变量表是第 2 步");
        assertTrue(failed.detail().contains("maxLocals"), "理由要写出越界到哪儿：" + failed.detail());
    }

    @Test
    void sameSlotTwoTypesInOverlappingScopesIsReportedAtStepTwo() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict broken = ByteVerifier.of(table).verify(readerWithClashingSlotTypes());

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.LOCAL_VARIABLE_TABLE, failed.check(), "同一槽两种类型是局部变量表这一项的问题");
        assertTrue(failed.detail().contains("两种类型"), "理由要说得出是类型冲突：" + failed.detail());
    }

    // ------------------------------------------------------------------ 反例 4：异常表

    @Test
    void arrayCatchTypeIsReportedAsExceptionTable() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict broken = ByteVerifier.of(table).verify(guarded("[Ljava/lang/Exception;"));

        // 数组 catch 类型同时让类型那道闸判不过（处理块的帧元素不合法），所以这里只断言
        // 「异常表这一项自己报了」——四条反例的「一步一项」口径由 reversedExceptionRange 那条钉住。
        VerifyStep exceptionTable = broken.step(VerifyCheck.EXCEPTION_TABLE);
        assertEquals(VerifyStep.Result.FAIL, exceptionTable.result(), "catch 类型写坏必须报在异常表这一项上");
        assertTrue(exceptionTable.detail().contains("catch"), "理由要指出是 catch 类型：" + exceptionTable.detail());
    }

    @Test
    void reversedExceptionRangeIsReportedAtStepThree() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict broken = ByteVerifier.of(table).verify(reversedTryRange());

        VerifyStep failed = singleFailure(broken);
        assertEquals(VerifyCheck.EXCEPTION_TABLE, failed.check(), "区间反向必须报在异常表这一项上");
        assertTrue(failed.detail().contains("区间"), "理由要指出是区间：" + failed.detail());
    }

    @Test
    void catchTypeOutsideThrowableIsReportedAsExceptionTable() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());

        ClassVerdict broken = ByteVerifier.of(table).verify(guarded("com/example/Host"));

        VerifyStep exceptionTable = broken.step(VerifyCheck.EXCEPTION_TABLE);
        assertEquals(VerifyStep.Result.FAIL, exceptionTable.result(), "catch 类型不在 Throwable 下也是异常表这一项");
        assertTrue(exceptionTable.detail().contains("Throwable"), "理由要指出 Throwable：" + exceptionTable.detail());
    }

    // ------------------------------------------------------------------ 装配接入

    @Test
    void refuseInvalidDropsClassAndRewritesAppliedRow() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());
        Map<String, byte[]> verified = new LinkedHashMap<>(table);
        verified.put(PROBE, callWithDescriptor("gone", "()J"));

        List<dev.unimute.inject.InjectionEngine.LedgerEntry> ledger = new ArrayList<>();
        ledger.add(new dev.unimute.inject.InjectionEngine.LedgerEntry("com.example.Mixin", "Inject", "INJECT",
                "com.example.Probe", "touch()V", "HEAD", "", dev.unimute.inject.InjectionEngine.Status.APPLIED,
                "", "INVOKE 第 1 条指令", ""));
        ledger.add(new dev.unimute.inject.InjectionEngine.LedgerEntry("com.example.Mixin", "Inject", "INJECT",
                "com/example/Host", "ping()V", "HEAD", "", dev.unimute.inject.InjectionEngine.Status.APPLIED,
                "", "INVOKE 第 1 条指令", ""));

        VerifyTally tally = ByteVerifier.of(table).refuseInvalid(verified, ledger);

        assertFalse(verified.containsKey(PROBE), "坏类必须从交付表里摘掉：字节交不出去才对");
        assertTrue(verified.containsKey(HOST), "没坏的类不许被顺手摘掉");
        assertEquals(1, tally.failed(), "失败数按类算");
        assertEquals(List.of(PROBE), tally.refusedClasses());
        assertEquals(1, tally.failuresOf(VerifyCheck.MEMBER_INDEX), "失败必须落在成员索引这一项上");

        assertEquals(dev.unimute.inject.InjectionEngine.Status.REFUSED, ledger.get(0).status(),
                "这一类上已写「已落地」的台账行必须当场改成拒绝：台账说做了而字节被丢掉是最坏的一种");
        assertEquals(dev.unimute.inject.LedgerCodes.INJECT_OUTPUT_BYTECODE_INVALID, ledger.get(0).code());
        assertTrue(ledger.get(0).detail().contains("INJECTION_OUTPUT_INVALID step=4 check=member-index"),
                "台账 detail 里必须能 grep 到码 + 步号 + 检查项：" + ledger.get(0).detail());
        assertEquals(dev.unimute.inject.InjectionEngine.Status.APPLIED, ledger.get(1).status(),
                "与失败类无关的行一个字都不许动");
        tally.requireConsistent();
    }

    @Test
    void tallyWritesDenominatorPerCheck() {
        Map<String, byte[]> table = new LinkedHashMap<>();
        table.put(HOST, host());
        Map<String, byte[]> verified = new LinkedHashMap<>();
        verified.put(PROBE, reader(true));
        verified.put("com/example/Broken", callWithDescriptor("gone", "()J"));

        VerifyTally tally = ByteVerifier.of(table).refuseInvalid(verified, new ArrayList<>());

        assertEquals(2, tally.classes(), "分母是本次装载被校验的类数");
        assertTrue(tally.reportLine().contains("verified classes=2"),
                "零作用也要留痕：没问题的类也要有一行说「验了几个」：" + tally.reportLine());
        assertTrue(tally.reportLine().contains("member-index=1/2"),
                "逐项分母要写出来，读的人才知道这一项上跑了几类：" + tally.reportLine());
        assertEquals("frames=0 lvt=0 exception-table=0 member-index=1", tally.failureDistribution(),
                "失败按检查项的分布要能单独读出来");
    }

    // ------------------------------------------------------------------ 夹具

    /** 反例的断言口径：恰好一处失败，且失败项由调用方指定——「报出来」还不够，要报对项。 */
    private static VerifyStep singleFailure(ClassVerdict verdict) {
        List<VerifyStep> failures = verdict.steps().stream().filter(VerifyStep::failed).toList();
        assertEquals(1, failures.size(), "这一份坏字节只许在**一项**上报出来，报两项说明四项在互相顶替："
                + failures.stream().map(VerifyStep::describe).toList());
        return failures.get(0);
    }

    /** 宿主表里的形态：混淆类名 + 混淆成员名（{@code class_2818.field_9121}）。 */
    private static byte[] obfuscatedHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "net/minecraft/class_2818", null,
                "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "field_9121", "I", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 读 {@code class_2818.sentZ}：读的就是「投影前的名字」。 */
    private static byte[] readObfuscatedField(String member, String descriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitFieldInsn(Opcodes.GETSTATIC, "net/minecraft/class_2818", member, descriptor);
        touch.visitInsn(descriptor.equals("J") ? Opcodes.POP2 : Opcodes.POP);
        touch.visitInsn(Opcodes.RETURN);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 类表里被引用的那一方。 */
    private static byte[] host() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "count", "I", null, null).visitEnd();
        MethodVisitor ping = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "ping", "()V", null, null);
        ping.visitCode();
        ping.visitInsn(Opcodes.RETURN);
        ping.visitMaxs(0, 0);
        ping.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 读一次 {@code Host.count}：{@code keepPop} 为假就是「删掉那条 POP」。 */
    private static byte[] reader(boolean keepPop) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitFieldInsn(Opcodes.GETSTATIC, HOST, "count", "I");
        if (keepPop) {
            touch.visitInsn(Opcodes.POP);
        }
        touch.visitInsn(Opcodes.RETURN);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 调一次 {@code Host.<member>()V}。 */
    private static byte[] caller(String member) {
        return callWithDescriptor(member, "()V");
    }

    private static byte[] callWithDescriptor(String member, String descriptor) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        touch.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, member, descriptor, false);
        if (org.objectweb.asm.Type.getReturnType(descriptor).getSize() > 0) {
            // 返回值按调用点自己的描述符消费掉：这一份反例只许在「成员解析不到」这一项上失败，
            // 漏了这一步就会顺带把栈压不平，四项就顶替了。
            touch.visitInsn(org.objectweb.asm.Type.getReturnType(descriptor).getSize() == 2
                    ? Opcodes.POP2
                    : Opcodes.POP);
        }
        touch.visitInsn(Opcodes.RETURN);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一张越界的调试表：槽位 99 装不进 {@code maxLocals}（这个类的 maxLocals 只有 1）。 */
    private static byte[] readerWithStraySlot() {
        ClassNode node = read(readerWithOneLocal());
        MethodNode method = node.methods.get(0);
        LocalVariableNode first = method.localVariables.get(0);
        method.localVariables.add(new LocalVariableNode("stray", "J", null, first.start, first.end, 99));
        return write(node);
    }

    /** 同一槽被两条重叠作用域声明成两种类型：这正是「局部变量表与类型不一致」。 */
    private static byte[] readerWithClashingSlotTypes() {
        byte[] good = readerWithOneLocal();
        ClassNode node = read(good);
        MethodNode method = node.methods.get(0);
        LocalVariableNode first = method.localVariables.get(0);
        // 同一个槽、同一段作用域、两种类型（I 与 F）：装得进 maxLocals，类型却互相矛盾。
        method.localVariables.add(new LocalVariableNode("shadow", "F", null, first.start, first.end, first.index));
        return write(node);
    }

    private static byte[] readerWithOneLocal() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        org.objectweb.asm.Label start = new org.objectweb.asm.Label();
        org.objectweb.asm.Label end = new org.objectweb.asm.Label();
        touch.visitLabel(start);
        touch.visitInsn(Opcodes.ICONST_0);
        touch.visitInsn(Opcodes.POP);
        touch.visitInsn(Opcodes.RETURN);
        touch.visitLabel(end);
        touch.visitLocalVariable("value", "I", null, start, end, 0);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 带一个 try/catch 的类；catch 类型由调用方给（写坏的那几条反例改的就是它）。 */
    private static byte[] guarded(String catchType) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PROBE, null, "java/lang/Object", null);
        MethodVisitor touch = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "touch", "()V", null, null);
        touch.visitCode();
        org.objectweb.asm.Label start = new org.objectweb.asm.Label();
        org.objectweb.asm.Label end = new org.objectweb.asm.Label();
        org.objectweb.asm.Label handler = new org.objectweb.asm.Label();
        touch.visitTryCatchBlock(start, end, handler, catchType);
        touch.visitLabel(start);
        touch.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "ping", "()V", false);
        touch.visitLabel(end);
        touch.visitInsn(Opcodes.RETURN);
        touch.visitLabel(handler);
        touch.visitInsn(Opcodes.RETURN);
        touch.visitMaxs(0, 0);
        touch.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 起止写反的异常表区间。 */
    private static byte[] reversedTryRange() {
        byte[] good = guarded("java/lang/RuntimeException");
        ClassNode node = read(good);
        MethodNode method = node.methods.get(0);
        TryCatchBlockNode block = method.tryCatchBlocks.get(0);
        LabelNode start = block.start;
        LabelNode end = block.end;
        method.tryCatchBlocks.set(0, new TryCatchBlockNode(end, start, block.handler, block.type));
        return write(node);
    }

    /**
     * ASM 的写回口：只重算 maxs，别的原样落盘。
     *
     * <p>用 {@code COMPUTE_FRAMES} 会顺手把写坏的栈图修好，反例就再也复现不出来——这是「夹具自己
     * 把靶子修好」的经典形态，所以这里必须是 {@code 0}。
     */
    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, 0);
        return node;
    }

    /** 读一个用 javac 编译过的类的字节：正例要站在真实字节码上，而不是我们自己拼出来的形状。 */
    private static byte[] classBytes(Class<?> type) {
        String resource = type.getName().substring(type.getPackageName().length() + 1) + ".class";
        try (InputStream stream = type.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("取不到 " + type.getName() + " 的字节（资源 " + resource + "）");
            }
            return stream.readAllBytes();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /** 用 javac 编译出来的真实字节码：分支、异常表、调试表都在，正例不许被它们误伤。 */
    static final class Fixtures {

        static final String HOST_TYPE = "dev/unimute/inject/verify/ByteVerifierTest$Fixtures$Host";

        static final String TARGET_TYPE = "dev/unimute/inject/verify/ByteVerifierTest$Fixtures$Target";

        static final class Host {

            static int count;

            static int ping() {
                return count + 1;
            }
        }

        static final class Target {

            void run(int value) {
                if (value > 0) {
                    Host.ping();
                } else {
                    Host.count = 2;
                }
                try {
                    Host.ping();
                } catch (RuntimeException failure) {
                    Host.count = failure.hashCode();
                }
            }
        }
    }

    /** 反向确认：{@code MethodInsnNode} 的成员名确实是被引用的那一个（防止夹具改名后反例悄悄失效）。 */
    @Test
    void fixtureReferencesTheMemberItClaimsTo() {
        ClassNode node = read(caller("gone"));
        MethodNode method = node.methods.get(0);
        MethodInsnNode call = assertInstanceOf(MethodInsnNode.class, method.instructions.get(0));
        assertEquals("gone", call.name);
        assertEquals(HOST, call.owner);
    }
}
