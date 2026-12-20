package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/**
 * {@code @ModifyVariable} 的落地用例：判别器优先级（ordinal &gt; index &gt; name &gt; 隐式）、
 * 没有 LocalVariableTable 时的边界，以及"槽位在该处是另一个变量"的作用域拒绝。
 *
 * <p>宿主 {@code tick(I)V}（静态）：
 * <pre>
 * 0 iload 0
 * 1 istore 1    ← 局部变量 v（int，槽位 1）
 * 2 iload 1
 * 3 istore 2    ← 局部变量 w（int，槽位 2）
 * 4 return
 * </pre>
 */
class ModifyVariableTest {

    private static final String HOST = "com.example.host.RenderBridge";

    private static byte[] hostWithTable() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .iload(1)
                        .istore(2)
                        .returnVoid()
                        .local("arg", "I", 0)
                        .local("v", "I", 1)
                        .local("w", "I", 2))
                .build();
    }

    private static byte[] hostWithoutTable() {
        return ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .iload(1)
                        .istore(2)
                        .returnVoid())
                .build();
    }

    private static byte[] mixin(String handlerDescriptor, Consumer<ArgFixture.Elements> extra) {
        return ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onVariable", handlerDescriptor, ArgFixture.MODIFY_VARIABLE, elements -> {
                    elements.selectors("tick(I)V");
                    extra.accept(elements);
                })
                .build();
    }

    private static ArgPlan plan(byte[] mixinBytes) {
        ArgParseResult result = new ArgInjectionParser().parse(mixinBytes);
        return assertInstanceOf(ArgParseResult.Accepted.class, result).plans().get(0);
    }

    private static List<ArgRefusal> parseRefusals(byte[] mixinBytes) {
        ArgParseResult result = new ArgInjectionParser().parse(mixinBytes);
        return assertInstanceOf(ArgParseResult.Rejected.class, result).refusals();
    }

    private static List<ArgRefusal> resolveRefusals(ArgPlan plan, byte[] hostBytes) {
        ArgResolveResult result = new ArgPointResolver().resolve(plan, hostBytes);
        return assertInstanceOf(ArgResolveResult.Refused.class, result).refusals();
    }

    @Test
    void explicitIndexCarriesTheSlotAndMatchesTheStoreInstruction() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("STORE").index(1)));

        ArgPoint point = assertInstanceOf(ArgResolveResult.Resolved.class,
                new ArgPointResolver().resolve(plan, hostWithTable())).points().get(0);

        assertEquals(1, point.instructionIndex());
        assertEquals(1, point.variableSlot().orElseThrow());
        assertTrue(point.match().contains("ISTORE 1"), point.match());
    }

    @Test
    void debugNameResolvesThroughTheLocalVariableTable() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("HEAD").names("w")));

        ArgPoint point = assertInstanceOf(ArgResolveResult.Resolved.class,
                new ArgPointResolver().resolve(plan, hostWithTable())).points().get(0);

        assertEquals(0, point.instructionIndex());
        assertEquals(2, point.variableSlot().orElseThrow());
    }

    @Test
    void ordinalBeyondTheSameTypedVariablesIsRefused() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("STORE").ordinal(3)));

        List<ArgRefusal> refusals = resolveRefusals(plan, hostWithTable());

        assertEquals(List.of(ArgRefusalCode.VARIABLE_ORDINAL_NOT_FOUND),
                refusals.stream().map(ArgRefusal::code).toList());
        assertTrue(refusals.get(0).reason().contains("ordinal=3"), refusals.get(0).reason());
    }

    @Test
    void printDirectiveIsRefusedBecauseItIsNotAnInjection() {
        List<ArgRefusal> refusals = parseRefusals(mixin("(I)I", elements -> elements.at("STORE").print(true)));

        assertEquals(List.of(ArgRefusalCode.VARIABLE_PRINT_UNSUPPORTED),
                refusals.stream().map(ArgRefusal::code).toList());
        assertTrue(refusals.get(0).reason().contains("print=true"), refusals.get(0).reason());
    }

    @Test
    void nameWithoutLocalVariableTableIsRefusedNotGuessed() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("STORE").names("v")));

        assertEquals(List.of(ArgRefusalCode.VARIABLE_NAME_WITHOUT_LVT),
                resolveRefusals(plan, hostWithoutTable()).stream().map(ArgRefusal::code).toList());
    }

    @Test
    void nonArgumentSlotWithoutLocalVariableTableIsRefusedBecauseItsTypeIsUnprovable() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("STORE").index(1)));

        List<ArgRefusal> refusals = resolveRefusals(plan, hostWithoutTable());

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_WITHOUT_LVT),
                refusals.stream().map(ArgRefusal::code).toList());
        assertTrue(refusals.get(0).reason().contains("index=1"), refusals.get(0).reason());
    }

    @Test
    void indexZeroOnANonStaticMethodIsThisAndIsRefused() {
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("STORE").index(0)));

        byte[] instanceHost = ArgFixture.host(HOST)
                .method("tick", "(I)V", steps -> steps.returnVoid())
                .build();

        assertEquals(List.of(ArgRefusalCode.VARIABLE_INDEX_THIS),
                resolveRefusals(plan, instanceHost).stream().map(ArgRefusal::code).toList());
    }

    @Test
    void capturedVariableOutsideItsTableScopeIsRefused() {
        // 输入取 HEAD：槽 1 上的 v 从第 2 条指令起才有作用域，方法开头那一处这个槽还不是它。
        // （此前这里用 `at=STORE` + index=1：store 写进槽 1、v 的作用域照 javac 的写法从 store 之后开始，
        // 按上游 `AfterStoreLocal` 的语义那正是「这个 store 声明的变量」，本就不该拒——判据改成
        // 「按注入点求」之后，那个输入不再是越界形态，改由这一条继续钉住越界这一档。）
        byte[] scopedHost = ArgFixture.host(HOST)
                .staticMethod("tick", "(I)V", steps -> steps
                        .iload(0)
                        .istore(1)
                        .localFromHere("v", "I", 1)
                        .iload(1)
                        .istore(2)
                        .returnVoid())
                .build();
        ArgPlan plan = plan(mixin("(I)I", elements -> elements.at("HEAD").index(1)));

        List<ArgRefusal> refusals = resolveRefusals(plan, scopedHost);

        assertEquals(List.of(ArgRefusalCode.VARIABLE_OUT_OF_SCOPE),
                refusals.stream().map(ArgRefusal::code).toList());
        assertTrue(refusals.get(0).reason().contains("槽位 1"), refusals.get(0).reason());
    }
}
