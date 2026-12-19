package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import org.junit.jupiter.api.Test;

/**
 * {@code ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH}：入口点实参与形参对不上时，归因是本方、detail 必须带下标。
 *
 * <p><b>它替代的是什么</b>：这处 {@code catch (IllegalArgumentException)} 原先抛
 * {@code refuseModDefect(… ENTRYPOINT_DESCRIPTOR_MALFORMED …)}——归因与我们供的实参正好相反（实参来自宿主，
 * 供错了是我们的债），玩家会去删一个正确的模组。修法有两半，缺一半都不成立：
 * <b>码登记</b>（{@link Refusals#ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH} + 玩家文案）与
 * <b>产出点改引用</b>（{@code EntrypointInvoker} 里改成 {@code refuseLoaderGap} + 新码）。
 *
 * <p><b>下标为什么在这里算</b>：{@code Method.invoke} 抛的 {@code IllegalArgumentException} 不带下标，
 * 所以「第几个实参不对」只能我们自己逐个比。本类钉住的就是那一格计算 + 那一行 detail 的措辞，
 * **下标是 0 基**（与 {@code Object[] supplied} 一致），与 {@code EntrypointInvoker#shapeMismatchDetail}
 * 是同一实现（产出点也调它），不是另写一份。
 */
class EntrypointArgumentShapeMismatchTest {

    private static final String PROBE = "com.example.probe.Probe";

    @Test
    void secondArgumentOfWrongTypeIsReportedAsIndexOneZeroBased() {
        Class<?>[] parameters = {String.class, String.class, String.class};
        Object[] supplied = {"a", Integer.valueOf(7), "c"};

        String detail = EntrypointInvoker.shapeMismatchDetail(entrypoint(), parameters, supplied, "argument type mismatch");

        assertTrue(detail.contains("加载器供了 3 个"), "detail 必须写出实参个数：" + detail);
        assertTrue(
                detail.contains("第 1 个（0 基）是 java.lang.Integer"),
                "第二个实参不对时下标必须是 1（0 基），不是 2 也不是「类型不匹配」这一句：" + detail);
        assertTrue(detail.contains("形参要 java.lang.String"), "detail 必须写清形参期望类型：" + detail);
        assertEquals(1, EntrypointInvoker.firstShapeMismatch(supplied, parameters), "第一个不匹配下标是 1（0 基）");
    }

    @Test
    void everyArgumentMatchingTypeHasNoMismatch() {
        Class<?>[] parameters = {String.class, Object.class};
        Object[] supplied = {"a", Integer.valueOf(7)};

        assertEquals(-1, EntrypointInvoker.firstShapeMismatch(supplied, parameters), "类型都对得上时不许报出下标");
    }

    /**
     * 拓宽转换是反射**接受**的形态（{@code Integer} 进 {@code long}）。若这里算成不匹配，detail 就会指错格——
     * 那就成了「算得出来但算错」。
     */
    @Test
    void wideningPrimitiveIsNotReportedAsMismatch() {
        assertEquals(-1, EntrypointInvoker.firstShapeMismatch(new Object[] {Integer.valueOf(7)}, new Class<?>[] {long.class}));
        assertEquals(-1, EntrypointInvoker.firstShapeMismatch(new Object[] {Byte.valueOf((byte) 1)}, new Class<?>[] {double.class}));
        assertEquals(-1, EntrypointInvoker.firstShapeMismatch(new Object[] {Character.valueOf('a')}, new Class<?>[] {int.class}));
        assertEquals(0, EntrypointInvoker.firstShapeMismatch(new Object[] {Long.valueOf(1L)}, new Class<?>[] {int.class}),
                "窄化不是反射接受的形态：long 进 int 必须报第 0 格");
    }

    @Test
    void nullForAPrimitiveParameterIsAMismatch() {
        assertEquals(0, EntrypointInvoker.firstShapeMismatch(new Object[] {null}, new Class<?>[] {int.class}));
        assertEquals(-1, EntrypointInvoker.firstShapeMismatch(new Object[] {null}, new Class<?>[] {String.class}));
    }

    /** 个数就不对时没有「第几格」可言：detail 必须照实说，并带上反射自己的话，不许编一个下标。 */
    @Test
    void countMismatchFallsBackToTheReflectionMessage() {
        String detail = EntrypointInvoker.shapeMismatchDetail(
                entrypoint(), new Class<?>[] {String.class}, new Object[] {"a", "b"}, "argument type mismatch");

        assertTrue(detail.contains("加载器供了 2 个"), "个数以实参为准：" + detail);
        assertTrue(detail.contains("逐个比过类型也没找到不符的那一格"), "个数不符时不许编下标：" + detail);
        assertTrue(detail.contains("argument type mismatch"), "反射自己的话必须原样带出来：" + detail);
    }

    @Test
    void theCodeIsRegisteredAsOurOwnDebtWithAPlayerFacingLabel() {
        assertTrue(
                Refusals.declaredCodes().contains(Refusals.ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH),
                "码必须登记在拒绝码表里，否则产出它的那一行会被报表算成未登记码");
        assertEquals(
                CodeLabels.Owner.LOADER_DEFECT,
                CodeLabels.require(Refusals.ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH).owner().orElseThrow(),
                "实参是我们自己供的：归因必须是加载器缺陷，不是模组缺陷");
    }

    private static UmIr.Entrypoint entrypoint() {
        return new UmIr.Entrypoint(
                UmIr.Slot.INIT,
                PROBE,
                "onInitialize",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
                "net.fabricmc.api.ModInitializer",
                PROBE,
                new UmIr.Origin("FABRIC", "fabric.mod.json", "/entrypoints/main/0"));
    }
}
