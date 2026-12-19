package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import java.lang.reflect.InvocationTargetException;
import org.junit.jupiter.api.Test;

/**
 * 运行期注册重名是**模组间冲突**，不是我们的能力缺口。
 *
 * <p><b>为什么这条用例存在</b>：{@code RegistryBridge} 把落地时抛的 {@link InvocationTargetException}
 * 一律记成 {@code LANDING_GAP_CODE}（我方能力缺口），而原版注册表对「这个 id 已经有了」抛的是
 * {@code IllegalStateException("Adding duplicate key ...")}（{@code class_2370} 里的原文，逐字节核过）。
 * 于是两个模组装了同一个物品 id 时，报表写的是「我们的加载器少功能」——坏的那件制品因此永远查不出来。
 *
 * <p>判据刻意认**原版自己那句话**而不是异常类别：同一个语义在不同注册表实现里可能换异常类别，
 * 换不掉的是那句话。两条用例各钉一半：真重名被认出来；别的失败不许被误认成重名。
 */
class RegistryDuplicateIsAConflictTest {

    @Test
    void theVanillaDuplicateMessageIsRecognisedThroughWrapping() {
        IllegalStateException vanilla = new IllegalStateException("Adding duplicate key 'minecraft:foo' to registry");
        InvocationTargetException wrapped = new InvocationTargetException(vanilla);

        assertTrue(RegistryBridge.isDuplicateRegistration(wrapped),
                "原版的重名异常被 InvocationTargetException 包着也必须认出来");
        assertTrue(RegistryBridge.isDuplicateRegistration(new RuntimeException(new ExceptionInInitializerError(vanilla))),
                "多层包装也要落到首因上：首因才是事实");
    }

    @Test
    void anUnrelatedFailureIsNotMistakenForADuplicate() {
        assertFalse(RegistryBridge.isDuplicateRegistration(
                        new IllegalStateException("注册表没装好")),
                "别的失败不许被记成重名：那会把我们的能力缺口洗成模组冲突");
        assertFalse(RegistryBridge.isDuplicateRegistration(null), "没有首因就是没有");
    }

    @Test
    void aConflictMustNameBothSourcesAndTheFullId() {
        RegistryBridge.Conflict conflict = new RegistryBridge.Conflict(
                Refusals.REGISTRY_DUPLICATE, "minecraft:foo", "moda", "modb", "两件都注册了 minecraft:foo",
                RegistryBridge.Origin.MOD_VS_MOD);

        String line = conflict.line();
        assertTrue(line.contains("REGISTRY_DUPLICATE") && line.contains("minecraft:foo")
                        && line.contains("moda") && line.contains("modb"),
                "一行里必须同时有码、完整 id 与两个来源: " + line);
        assertThrows(IllegalArgumentException.class,
                () -> new RegistryBridge.Conflict(Refusals.REGISTRY_DUPLICATE, "", "moda", "modb", "x",
                        RegistryBridge.Origin.MOD_VS_MOD),
                "没有完整 id 的冲突记录不该存在");
        assertEquals(Refusals.REGISTRY_DUPLICATE, conflict.code());
    }
}
