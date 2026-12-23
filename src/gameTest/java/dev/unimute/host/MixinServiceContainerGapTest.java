package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.service.UnimuteMixinService;

/**
 * {@code UnimuteMixinService} 的三处「上游有、我们没有」：返回值是**上游对「没有」的表示**，
 * 同时每一处都要在缺口表里留下一条可数记录，且「没记录」不许答成「没有」。
 *
 * <h2>为什么这三条</h2>
 *
 * <p>容器与「平台加的访问限制」都是 mixin 平台代理的概念，本宿主没有平台代理。此前它们分别答
 * {@code null} / 空表 / 空串，**一个码都没有**：玩家看到「一切正常」，而事实是这两块我们没做。
 * 这一组钉两件事——返回值仍是上游的空表示（抛出去会让注入在装配前就停），以及缺口表里真的多了这一行。
 *
 * <p>放在 {@code src/gameTest}：{@code UnimuteMixinService} 一被链接就要宿主的类加载器与
 * {@code dev.unimute.host} 那一整套类型，{@code src/test} 的原版视图装不下这条链。
 * 用例本身不启动游戏：只取单例、调四个方法、读缺口表。
 */
class MixinServiceContainerGapTest {

    @Test
    void containersAnswerUpstreamsEmptyButRecordTheGap() {
        UnimuteMixinService service = UnimuteMixinService.get();

        assertNull(service.getPrimaryContainer(), "上游对「没有主容器」的答案就是 null");
        Collection<?> containers = service.getMixinContainers();
        assertTrue(containers.isEmpty(), "上游对「一个容器也没有」的答案是空表");

        String recorded = gaps();
        assertTrue(recorded.contains("IMixinService#getPrimaryContainer"),
                "主容器缺席必须留下一条可数记录：" + recorded);
        assertTrue(recorded.contains("IMixinService#getMixinContainers"),
                "容器表缺席必须留下一条可数记录：" + recorded);
    }

    @Test
    void classRestrictionsDoNotPretendThereAreNone() {
        String restrictions = UnimuteMixinService.get().getClassTracker()
                .getClassRestrictions("net.minecraft.class_310");

        assertFalse(restrictions.isEmpty(),
                "空串在上游读作「没有任何访问限制」；我们只是没记录，不许答成没有");
        assertEquals("unimute:class-restrictions-not-recorded", restrictions,
                "这个串同时是缓存键：同一状态必须给出同一个值");
        assertTrue(gaps().contains("IMixinService#getClassRestrictions"), "「没记录」也要进缺口表：" + gaps());
    }

    /** 缺口表原样：走的是产品也读的那一份（{@code RegistryBridge.gapLines()}），不是另建一份事实。 */
    private static String gaps() {
        return String.join("\n", RegistryBridge.gapLines());
    }
}
