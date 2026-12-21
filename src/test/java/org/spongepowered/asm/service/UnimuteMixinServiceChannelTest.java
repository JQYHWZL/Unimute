package org.spongepowered.asm.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * 注入引擎的两条后置通道（「别再变换这个类」/「这个类坏了」）必须留痕。
 *
 * <p>上游把这两个名字记在宿主侧、由宿主自己的变换链消费。我们的注入目标在装配期就定完了，运行期不改判——
 * 所以**计划不变是正确的**，错的是这两个方法此前是空方法体：注释里写着「不静默」，实际一行都没有，
 * 于是「引擎当时要求跳过谁、判坏了哪个类」事后无从查起，而这恰好是排查「这个模组的注入为什么一条都没生效」
 * 时最该看的两行。
 */
class UnimuteMixinServiceChannelTest {

    private static String captured(Runnable action) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    /** 修前红的这一条：空方法体，一行都没有。 */
    @Test
    void transformerExclusionIsRecordedAndTraced() {
        UnimuteMixinService service = UnimuteMixinService.get();

        String printed = captured(() -> service.getTransformerProvider().addTransformerExclusion(
                "dev.example.Excluded" + System.nanoTime()));

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.MIXIN_HOST_CHANNEL_ABSENT),
                "排除要求必须带码留痕： " + printed);
        assertTrue(printed.contains("channel=transformer-exclusion"), printed);
    }

    /** 同一个名字重复来一次不再打第二行（引擎会对每个类各叫一次，日志不该被重复行淹）。 */
    @Test
    void repeatedExclusionPrintsOnce() {
        UnimuteMixinService service = UnimuteMixinService.get();
        String name = "dev.example.Repeat" + System.nanoTime();

        captured(() -> service.getTransformerProvider().addTransformerExclusion(name));
        String second = captured(() -> service.getTransformerProvider().addTransformerExclusion(name));

        assertTrue(second.isEmpty(), "同名重复要求不该再打一行： " + second);
    }

    /** 坏类那一路同理：先前也是空方法体。 */
    @Test
    void invalidClassRegistrationIsRecordedAndTraced() {
        UnimuteMixinService service = UnimuteMixinService.get();

        String printed = captured(() -> service.getClassTracker().registerInvalidClass(
                "dev.example.Broken" + System.nanoTime()));

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.MIXIN_HOST_CHANNEL_ABSENT), printed);
        assertTrue(printed.contains("channel=invalid-class"), printed);
    }

    /** 码本身在事件码表里（登记 ⟺ 产出点，两边都要有）。 */
    @Test
    void theCodeIsRegisteredAsAnEventCode() {
        assertTrue(dev.unimute.failure.EventCodes.isEventCode(dev.unimute.failure.EventCodes.MIXIN_HOST_CHANNEL_ABSENT));
    }
}
