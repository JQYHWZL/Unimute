package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 实体属性注册窗口（{@code EntityAttributeCreationEvent}）的接线证明。
 *
 * <p>模组在我们的宿主里只写一行 {@code event.put(type, supplier)}，这一行有两半必须都成立：
 * ① 事件真的被投出去（{@link DispatchSites} 与 {@link PostedForgeEvents} 两张表都认得它）；
 * ② 模组交上来的 supplier 真的落进原版 {@code DefaultAttributes}（{@code class_5135.field_23730}）。
 * 只有前半截会出现「模组调了、日志说投了、建出来的实体属性全空」——那正是这条用例要挡的形态。
 *
 * <p>原版 {@code class_5135} 在本模块的测试类路径上没有，所以这里用一个同形状的替身：
 * 静态字段就叫 {@code field_23730}、持有不可变表，判据（换表写回同一字段）与生产那一份逐字相同。
 */
class EntityAttributeCreationWindowTest {

    /** 替身：形状对齐原版 {@code DefaultAttributes}（静态表，初值不可变）。 */
    private static final class FakeDefaults {
        static Map<Object, Object> field_23730 = Map.of("vanilla:zombie", "vanilla-supplier");

        private FakeDefaults() {}
    }

    @Test
    void modRegisteredSupplierMergesIntoTheVanillaTable() {
        Map<Object, Object> registered = new LinkedHashMap<>();
        registered.put("mod:foo", "mod-supplier");

        int merged = RegistryBridge.publishEntityAttributes(FakeDefaults.class, registered);

        assertEquals(1, merged, "写回条数必须是模组登记的那一条");
        Map<Object, Object> table = FakeDefaults.field_23730;
        assertEquals("mod-supplier", table.get("mod:foo"), "模组登记的 AttributeSupplier 必须真的落进实体属性表");
        assertEquals("vanilla-supplier", table.get("vanilla:zombie"),
                "原版已有的条目必须还在：换表是抄过去再写回，不是把原版表顶掉");
    }

    @Test
    void emptyRegistrationLeavesTheVanillaTableUntouched() {
        Map<Object, Object> before = FakeDefaults.field_23730;

        int merged = RegistryBridge.publishEntityAttributes(FakeDefaults.class, Map.of());

        assertEquals(0, merged, "没有模组登记就哪条都不该写");
        assertSame(before, FakeDefaults.field_23730, "没有模组登记时不许动原版那张表");
    }

    @Test
    void postingWindowIsRegisteredAsDispatchSiteAndPostedEvent() {
        String event = "net/minecraftforge/event/entity/EntityAttributeCreationEvent";

        assertTrue(DispatchSites.isDispatched(event),
                "实体属性注册事件必须有可追溯的投递点，否则订阅它的模组会被记成没承载");
        assertTrue(PostedForgeEvents.posted().containsKey(event),
                "已投递表里没有这条，订阅扫描会把它记成 EVENT_UNMAPPED——模组没写错，是我们没接上");
    }
}
