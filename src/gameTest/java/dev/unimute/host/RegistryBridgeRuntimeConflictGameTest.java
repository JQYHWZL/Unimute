package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.gametest.BootstrappedGameTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 运行期注册撞名（{@code RegisterEvent#register} 那条路）：**不许把冲突丢掉，也不许把异常抛进模组字节码**。
 *
 * <h2>为什么这条必须存在（审计 D-05）</h2>
 *
 * <p>此前 {@code RegistryBridge.registerNow} 把冲突写进一个**没有消费方**的局部表就 {@code return}，
 * 接着「既没落地也没记缺口」的守卫抛 {@code IllegalStateException}——调用点在模组字节码里，于是：
 * 冲突两侧（谁先谁后、完整 id）连同那次注册一起消失，玩家看到的是一次崩溃。
 * 项目口径是冲突必须**显式拒绝并点名两侧**，所以这里钉两件事：
 *
 * <ol>
 *   <li>撞名**不抛**（守卫把冲突算作「有事发生」）；</li>
 *   <li>冲突真的进了报告队列（{@link RegistryBridge#drainRuntimeConflicts()}），带完整 id 与两个来源。</li>
 * </ol>
 *
 * <p>夹具是「往原版 ITEM 注册表里再注册一次 {@code minecraft:stone}」——原版自己占着这个 id，
 * 于是走 {@code Adding duplicate key} 那一条（{@code Origin.MOD_VS_VANILLA}）。**修前**：这里抛
 * {@code IllegalStateException}，用例红。
 */
class RegistryBridgeRuntimeConflictGameTest extends BootstrappedGameTest {

    @Test
    void aRuntimeDuplicateIsRecordedWithBothSidesInsteadOfThrown() throws Exception {
        Map<String, Object> registries = RegistryBridge.vanillaRegistries(getClass().getClassLoader());
        Object items = registries.get("minecraft:item");
        assertTrue(items != null, "夹具前提：原版注册表里必须有 minecraft:item，否则这条判据无从谈起");

        // 先清空队列：同 JVM 里前一条用例可能已经攒过东西，不清就分不清「这次记的」与「上次剩的」。
        RegistryBridge.drainRuntimeConflicts();

        // 修前这一行抛 IllegalStateException（「既没落地也没记缺口」），冲突信息随之丢失。
        RegistryBridge.registerNow(items, "minecraft", "stone", () -> net.minecraft.class_1802.field_8545);

        List<RegistryBridge.Conflict> conflicts = RegistryBridge.drainRuntimeConflicts();
        assertFalse(conflicts.isEmpty(),
                "撞名必须进报告队列：丢掉它等于「两个来源抢同一个 id」在日志与报表里都不存在");
        RegistryBridge.Conflict conflict = conflicts.get(0);
        assertTrue(conflict.line().contains("minecraft:stone"),
                "记录要点名完整 id，否则读的人不知道是哪一格: " + conflict.line());
        assertEquals(RegistryBridge.Origin.MOD_VS_VANILLA, conflict.origin(),
                "原版自己占着这个 id：归因是「模组压在原版条目上」，不是模组之间的冲突");
        assertTrue(conflict.secondModId() != null && !conflict.secondModId().isBlank(),
                "后注册的那一侧必须写出来（不许只写「有冲突」）: " + conflict.line());

        assertTrue(RegistryBridge.drainRuntimeConflicts().isEmpty(),
                "取走即清空：同一份报告不该把同一条冲突见到两次");
    }
}
