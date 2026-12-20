package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.injectAt.TransformFixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * 逐源依次应用（CREW 23 装配侧）：同一个方法被两家改是常态，按确定顺序一家一家落，每落一家就校验字节。
 *
 * <p>三条判据：
 * <ol>
 *   <li><b>两家都真的应用上去了</b>——不是「没报错」，而是改写后的宿主字节里两条注入都在，
 *       台账里两条 {@code APPLIED} 也都在；</li>
 *   <li><b>顺序确定</b>：同一输入两次运行，台账逐条相同、字节逐字节相同；</li>
 *   <li><b>记账只增不减</b>：逐源调用之后，两家各自的台账行都还在（拆成多次 {@code transformClass}
 *       最容易把前一家的记录冲掉，那正是这条要钉的）。</li>
 * </ol>
 */
class PerSourceApplicationTest {

    private static final String HOST = "bench.SharedHost";
    private static final String FIRST = "com.example.mixin.FirstTickMixin";
    private static final String SECOND = "com.example.mixin.SecondTickMixin";

    @Test
    void twoMixinSourcesBothLandOnTheSameMethodInOrder() {
        InjectionEngine.Outcome outcome = apply();

        List<InjectionEngine.LedgerEntry> applied = outcome.of(InjectionEngine.Status.APPLIED);
        assertEquals(2, applied.size(),
                "两家改同一个方法都该落地（同方法多模组叠加是常态，不是冲突）：" + outcome.ledger());
        assertEquals(List.of(FIRST, SECOND), applied.stream().map(InjectionEngine.LedgerEntry::mixinClass).toList(),
                "应用顺序必须等于声明源的确定顺序，实得：" + applied);
        assertTrue(outcome.transformedClasses().containsKey(HOST.replace('.', '/')),
                "两个源都应用成功，必须带回改写后的宿主字节");
    }

    @Test
    void theSameInputProducesTheSameOrderAndTheSameBytes() {
        InjectionEngine.Outcome first = apply();
        InjectionEngine.Outcome second = apply();

        assertEquals(describe(first.ledger()), describe(second.ledger()),
                "同一输入两次运行的应用顺序与台账必须逐条相同");
        assertArrayEqualsOfFirstVsSecond(first, second, HOST.replace('.', '/'));
    }

    @Test
    void theMergedBytesCarryBothHandlers() {
        InjectionEngine.Outcome outcome = apply();
        byte[] host = outcome.transformedClasses().get(HOST.replace('.', '/'));

        String dumped = new String(host, java.nio.charset.StandardCharsets.ISO_8859_1);
        assertNotEquals(-1, dumped.indexOf("firstOnTick"),
                "第一个源的处理器必须写进宿主字节，否则这条只证明了「没报错」");
        assertNotEquals(-1, dumped.indexOf("secondOnTick"),
                "第二个源的处理器也必须写进宿主字节（顺序叠加，后一家不许把前一家冲掉）");
    }

    private static void assertArrayEqualsOfFirstVsSecond(InjectionEngine.Outcome first,
            InjectionEngine.Outcome second, String internalName) {
        byte[] left = first.transformedClasses().get(internalName);
        byte[] right = second.transformedClasses().get(internalName);
        assertTrue(left != null && right != null, "两次运行都必须带回宿主字节");
        assertEquals(left.length, right.length, "同一输入两次运行的宿主字节长度必须相同");
        for (int index = 0; index < left.length; index++) {
            if (left[index] != right[index]) {
                throw new AssertionError("同一输入两次运行的宿主字节在第 " + index + " 字节处不同");
            }
        }
    }

    private static List<String> describe(List<InjectionEngine.LedgerEntry> entries) {
        List<String> lines = new ArrayList<>();
        for (InjectionEngine.LedgerEntry entry : entries) {
            lines.add(entry.mixinClass() + "|" + entry.kind() + "|" + entry.targetMember() + "|"
                    + entry.status() + "|" + entry.code() + "|" + entry.site());
        }
        return lines;
    }

    private InjectionEngine.Outcome apply() {
        return InjectionEngine.applyPerSourceWithChoices(
                List.of(source(FIRST, "firstOnTick"), source(SECOND, "secondOnTick")),
                new InjectionEngine.Targets(
                        Map.of(HOST.replace('.', '/'),
                                TransformFixtures.host(HOST, "tick", "()V", TransformFixtures.EMPTY_VOID)),
                        Map.of(), null),
                false, Map.of());
    }

    /**
     * 登记序：同一个测试里按调用顺序递增。
     *
     * <p>旧期望（不给全序键也按处理器名/声明顺序落地）已过期：跨 mixin 的同一落点，上游按
     * priority 升序再按配置登记序，键算不出来就没有定义，引擎现在会**出见证并拒绝**。
     * 给键之后这几条用例判的仍是它们本来的命题（顺序、确定性、两个处理器都在）。
     */
    private final java.util.concurrent.atomic.AtomicInteger registrationRank =
            new java.util.concurrent.atomic.AtomicInteger();

    private InjectionEngine.MixinSource source(String mixinClass, String handler) {
        MixinFixture fixture = MixinFixture.of(mixinClass).targets(HOST)
                .handler(handler, "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, MixinFixture.INJECT,
                        elements -> elements.selectors("tick()V").at("HEAD"));
        return new InjectionEngine.MixinSource(mixinClass, fixture.build(), 0, true,
                new InjectionEngine.Ordering(java.util.OptionalInt.of(1000),
                        java.util.OptionalInt.of(registrationRank.getAndIncrement()), java.util.Map.of()));
    }
}
