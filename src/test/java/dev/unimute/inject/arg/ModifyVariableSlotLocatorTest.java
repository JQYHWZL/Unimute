package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * {@code @ModifyVariable} 的<b>按槽定位</b>：槽号语义、注入点处的局部变量视图、以及 ASM 帧的交叉校验。
 *
 * <p>这一组用例钉的是同一句话：<b>「这个槽号」不等于「这个变量」</b>。LocalVariableTable 是区间表，
 * 同一槽号在不同 pc 上可以是不同类型；{@code long}/{@code double} 占两槽、第二格是 TOP；{@code this}
 * 占一槽但永远不是可捕获的变量。定位只要错一格，写出来的就是错宽度的 {@code xLOAD}/{@code xSTORE}，
 * 运行期表现是 {@code VerifyError}，而首帧指向模组处理器——所以每一条判据都要有「该拒的拒了」与
 * 「该放的放了」两个方向。
 *
 * <p>上游语义依据（{@code net.fabricmc:sponge-mixin:0.13.2+mixin.0.8.5} 源码）：
 * {@code LocalVariableDiscriminator} 的候选从 {@code baseArgIndex} 起（{@code this} 不入候选）、
 * 按槽号顺序数同类型变量的序号；{@code AfterStoreLocal}（{@code opcodeAfter=true}）把检查推迟到
 * store 的下一条指令，{@code BeforeLoadLocal} 就落在 load 指令上。
 */
class ModifyVariableSlotLocatorTest {

    private static final String HOST = "com.example.host.SlotBridge";

    private static ArgPlan plan(String handlerDescriptor, String selector, Consumer<ArgFixture.Elements> extra) {
        byte[] mixin = ArgFixture.mixin("com.example.mixin.SlotMixin")
                .targets(HOST)
                .handler("onVariable", handlerDescriptor, ArgFixture.MODIFY_VARIABLE, elements -> {
                    elements.selectors(selector);
                    extra.accept(elements);
                })
                .build();
        ArgParseResult result = new ArgInjectionParser().parse(mixin);
        return assertInstanceOf(ArgParseResult.Accepted.class, result).plans().get(0);
    }

    private static ArgResolveResult resolve(ArgPlan plan, byte[] host) {
        return new ArgPointResolver().resolve(plan, host);
    }

    private static List<ArgPoint> points(ArgResolveResult result) {
        return assertInstanceOf(ArgResolveResult.Resolved.class, result).points();
    }

    private static List<ArgRefusal> refusals(ArgResolveResult result) {
        return assertInstanceOf(ArgResolveResult.Refused.class, result).refusals();
    }

    private static List<ArgRefusalCode> codes(ArgResolveResult result) {
        return refusals(result).stream().map(ArgRefusal::code).toList();
    }

    // ── 1. 同一个槽号在不同 pc 上是不同类型 ─────────────────────────────────────

    /**
     * <pre>
     * 0 iload 0        ← 形参 arg（I），作用域 [0,6)
     * 1 istore 1
     * 2 fconst_0       -- i（I）作用域 [2,4)
     * 3 fstore 1
     * 4 fload 1        -- f（F）作用域 [4,6)
     * 5 return
     * </pre>
     *
     * <p>槽 1 先放 {@code int i} 再放 {@code float f}。要 {@code I} 的处理器指同一个槽号 1、注入点是第 4 条的
     * {@code fload}：那里这个槽已经是 {@code F}。「取这个槽号的第一条条目」会拿到 {@code i}（{@code I}）并
     * 直接放行，于是写出 {@code ILOAD 1} 去读一个 float 槽。
     */
    private static byte[] hostWithSlotReusedByTwoTypes() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .fconst0()
                        .fstore(1)
                        .fload(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .localRange("i", "I", 1, 2, 4)
                        .localRange("f", "F", 1, 4, 6))
                .build();
    }

    @Test
    void aSlotReusedByAnotherTypeIsReadAtThePointNotFromTheFirstEntry() {
        ArgResolveResult result = resolve(plan("(I)I", "tick(I)V", elements -> elements.at("LOAD").index(1)),
                hostWithSlotReusedByTwoTypes());

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH), codes(result));
        String reason = refusals(result).get(0).reason();
        assertTrue(reason.contains("F") && reason.contains("I"), "两侧的类型都要点名: " + reason);
    }

    @Test
    void theOtherRegionOfTheSameSlotResolvesWhenTheTypeMatchesThere() {
        List<ArgPoint> found = points(resolve(plan("(F)F", "tick(I)V", elements -> elements.at("LOAD").index(1)),
                hostWithSlotReusedByTwoTypes()));

        assertEquals(List.of(4), found.stream().map(ArgPoint::instructionIndex).toList(),
                "第 4 条 fload 1 是槽 1 在 F 那一段里的取指令");
        assertEquals(1, found.get(0).variableSlot().orElseThrow());
    }

    // ── 2. long/double 占两槽，第二格是 TOP ────────────────────────────────────

    private static byte[] hostWithWideParameter() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(J)V", steps -> steps
                        .lconst0()
                        .lstore(2)
                        .returnVoid()
                        .local("wide", "J", 0)
                        .local("copy", "J", 2))
                .build();
    }

    @Test
    void theSecondHalfOfAWideParameterIsNotACapturableSlot() {
        ArgResolveResult result = resolve(plan("(J)J", "tick(J)V", elements -> elements.at("HEAD").index(1)),
                hostWithWideParameter());

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_TYPE_MISMATCH), codes(result));
        assertTrue(refusals(result).get(0).reason().contains("第二格"),
                "拒绝理由要说出这是两格变量的第二格: " + refusals(result).get(0).reason());
    }

    @Test
    void theFirstHalfOfAWideParameterIsCapturable() {
        List<ArgPoint> found = points(resolve(plan("(J)J", "tick(J)V", elements -> elements.at("HEAD").index(0)),
                hostWithWideParameter()));

        assertEquals(1, found.size());
        assertEquals(0, found.get(0).variableSlot().orElseThrow());
    }

    @Test
    void parametersTakeSlotsByTheirDescriptorWidth() {
        // (J I)：long 占槽 0..1，int 在槽 2。
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("tick", "(JI)V", steps -> steps
                        .iload(2)
                        .returnVoid()
                        .local("wide", "J", 0)
                        .local("small", "I", 2))
                .build();

        List<ArgPoint> found = points(resolve(plan("(I)I", "tick(JI)V",
                elements -> elements.at("LOAD").ordinal(0)), host));

        assertEquals(List.of(0), found.stream().map(ArgPoint::instructionIndex).toList());
        assertEquals(2, found.get(0).variableSlot().orElseThrow(),
                "long 占两槽，所以 int 形参在槽 2——槽号不是形参序号");
    }

    // ── 3. ordinal 只在注入点的作用域内数 ─────────────────────────────────────

    /**
     * <pre>
     * 0 iload 0        ← HEAD 的注入点
     * 1 istore 1       ← later 由这条 store 声明，作用域 [2,4)
     * 2 iload 1
     * 3 return
     * </pre>
     *
     * <p>形参 {@code arg} 占槽 0、整段在作用域内；{@code later} 占槽 1、只在第 2 条之后才算数。
     */
    private static byte[] hostWithLateVariable() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .iload(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .localRange("later", "I", 1, 2, 4))
                .build();
    }

    @Test
    void ordinalCountsOnlyTheVariablesInScopeAtTheInjectionPoint() {
        ArgResolveResult atHead = resolve(plan("(I)I", "tick(I)V", elements -> elements.at("HEAD").ordinal(1)),
                hostWithLateVariable());
        assertEquals(List.of(ArgRefusalCode.VARIABLE_ORDINAL_NOT_FOUND), codes(atHead),
                "HEAD 那一处作用域里只有形参一个 I；第 2 个同类型变量还没声明");

        List<ArgPoint> found = points(resolve(plan("(I)I", "tick(I)V",
                elements -> elements.at("LOAD").ordinal(1)), hostWithLateVariable()));
        assertEquals(List.of(2), found.stream().map(ArgPoint::instructionIndex).toList(),
                "第 2 条 iload 1 是 later：在那一处它已经在作用域里，序号 1 应当命中它");
        assertEquals(1, found.get(0).variableSlot().orElseThrow());
    }

    // ── 4. 帧与局部变量表打架：拒绝，不挑一边照做 ──────────────────────────────

    /**
     * 局部变量表说槽 3 是 {@code float}，字节码往这个槽里存的却是 {@code int}。
     *
     * <p>这正是「映射/重写之后类型名与字节码对不上」的形态：两套证据都有确定答案且不同。挑 LVT 走会写出
     * {@code FLOAD 3} 去读一个 int 槽（{@code VerifyError}）；挑帧走又与模组写的捕获类型不符。所以拒绝。
     */
    private static byte[] hostWithLyingLocalVariableTable() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iconst(5)
                        .istore(3)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .local("f", "F", 3))
                .build();
    }

    @Test
    void aFrameThatContradictsTheLocalVariableTableIsRefusedWithItsOwnCode() {
        ArgResolveResult result = resolve(plan("(F)F", "tick(I)V", elements -> elements.at("STORE").index(3)),
                hostWithLyingLocalVariableTable());

        assertEquals(List.of(ArgRefusalCode.VARIABLE_FRAME_CONFLICTS_WITH_LVT), codes(result));
        String reason = refusals(result).get(0).reason();
        assertTrue(reason.contains("不一致"), "理由要写明两套校验结论不一致: " + reason);
        assertTrue(reason.contains("F") && reason.contains("I"), "理由要点名两侧各自的结论: " + reason);
    }

    // ── 5. 槽号越界 / 方法没有方法体：各有各的码 ───────────────────────────────

    @Test
    void anIndexBeyondTheSlotSpaceIsNotTheSameCodeAsAMissingEntry() {
        // 方法真的用到槽 7（max_locals 因此是 8）：槽 6 在空间内、却从来没有条目；槽 8 在空间之外。
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iconst(5)
                        .istore(7)
                        .returnVoid()
                        .local("arg", "I", 0))
                .build();

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_OUT_OF_RANGE),
                codes(resolve(plan("(I)I", "tick(I)V", elements -> elements.at("HEAD").index(8)), host)));
        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_NOT_FOUND),
                codes(resolve(plan("(I)I", "tick(I)V", elements -> elements.at("HEAD").index(6)), host)));
    }

    @Test
    void aMethodWithoutABodyIsRefusedWithItsOwnCode() {
        ArgResolveResult result = resolve(plan("(I)I", "tick(I)V", elements -> elements.at("HEAD").index(0)),
                hostWithAbstractTarget());

        assertEquals(List.of(ArgRefusalCode.TARGET_METHOD_WITHOUT_BODY), codes(result));
        assertTrue(refusals(result).get(0).reason().contains("方法体"), refusals(result).get(0).reason());
    }

    /** 抽象方法：有声明、没有 {@code Code} 属性（指令、局部变量表、帧三者都不存在）。 */
    private static byte[] hostWithAbstractTarget() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, HOST.replace('.', '/'),
                null, "java/lang/Object", null);
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "tick", "(I)V", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    // ── 6. this 占一槽，但永不入候选 ──────────────────────────────────────────

    @Test
    void thisIsNeverACandidateEvenWhenItsTypeEqualsTheCaptureType() {
        String selfDescriptor = "L" + HOST.replace('.', '/') + ";";
        byte[] host = ArgFixture.host(HOST)
                .method("tick", "(I)V", steps -> steps.returnVoid()
                        .local("this", selfDescriptor, 0)
                        .local("arg", "I", 1))
                .build();

        assertEquals(List.of(ArgRefusalCode.VARIABLE_IMPLICIT_NOT_FOUND),
                codes(resolve(plan("(" + selfDescriptor + ")" + selfDescriptor, "tick(I)V",
                        elements -> elements.at("HEAD")), host)),
                "this 占槽 0，但它不是可捕获的局部变量，隐式模式不该把它当成候选");

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_THIS),
                codes(resolve(plan("(" + selfDescriptor + ")" + selfDescriptor, "tick(I)V",
                        elements -> elements.at("HEAD").index(0)), host)));
    }

    // ── 7. 取不到帧时要在台账上说出来 ──────────────────────────────────────────

    @Test
    void aMethodTheAnalyzerCannotAnalyzeIsRefusedInsteadOfQuietlyTrustingTheLocalVariableTable() {
        // 夹具里 `istore 1` 前面没有值：栈算不平，分析器给不出帧。这种方法体 JVM 的校验器同样过不了；
        // 把它当成「没有帧就算了」，等于把一条注定失败的注入记成已落地。
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .istore(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .local("v", "I", 1))
                .build();

        ArgResolveResult result = resolve(plan("(I)I", "tick(I)V", elements -> elements.at("STORE").index(1)), host);

        assertEquals(List.of(ArgRefusalCode.VARIABLE_FRAME_UNVERIFIABLE), codes(result));
        assertTrue(refusals(result).get(0).reason().contains("栈帧"),
                "理由要说出是取不到帧: " + refusals(result).get(0).reason());
    }

    // ── 8. STORE 的证据点取 store 之后的那一条（javac 的写法）────────────────

    @Test
    void aStorePointValidatesAtTheInstructionAfterTheStore() {
        // javac 的形态：变量的作用域从 store **之后**开始（`double x = d();` 的条目 start_pc 在 dstore 之后）。
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .iload(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .localRange("v", "I", 1, 2, 4))
                .build();

        List<ArgPoint> found = points(resolve(plan("(I)I", "tick(I)V",
                elements -> elements.at("STORE").index(1)), host));

        assertEquals(List.of(1), found.stream().map(ArgPoint::instructionIndex).toList(),
                "store 落在第 1 条；证据点是它之后那一条（v 的作用域起点）");
        assertEquals(1, found.get(0).variableSlot().orElseThrow());
    }

    // ── 9. LOAD 的证据点就是 load 指令本身 ─────────────────────────────────────

    @Test
    void aLoadPointValidatesOnTheLoadItself() {
        byte[] host = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .iload(1)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .local("v", "I", 1))
                .build();

        List<ArgPoint> found = points(resolve(plan("(I)I", "tick(I)V",
                elements -> elements.at("LOAD").index(1)), host));

        assertEquals(List.of(2), found.stream().map(ArgPoint::instructionIndex).toList(),
                "槽 1 的取指令是第 2 条 iload 1；第 0 条 iload 0 是形参槽，不该被选中");
    }
}
