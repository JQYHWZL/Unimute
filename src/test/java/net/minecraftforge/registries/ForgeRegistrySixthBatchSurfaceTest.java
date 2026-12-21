package net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

/**
 * {@code ForgeRegistry} 真实引用面第六批（装填期与 id 快照那一族）的判据。
 *
 * <p>判据分两层：**字节层**用反射按「名字 + 形参类型」找成员（模组链接就是这条判据），
 * **取值层**断言拿到的不是假值。上游描述符取自 {@code forge-1.20.1-47.4.28-universal.jar}。
 */
class ForgeRegistrySixthBatchSurfaceTest {

    @Test
    void registriesMarkerIsDeclaredWithTheUpstreamName() {
        assertNotNull(ForgeRegistry.REGISTRIES, "REGISTRIES 必须是 public static final 的 Marker 实例");
        assertEquals("REGISTRIES", ForgeRegistry.REGISTRIES.getName(),
                "上游 MarkerManager.getMarker(\"REGISTRIES\")：名字就是 REGISTRIES");
    }

    @Test
    void getRawIsDeclaredReturningObject() throws Exception {
        Method method = ForgeRegistry.class.getDeclaredMethod("getRaw", net.minecraft.class_2960.class);
        assertTrue(Modifier.isPublic(method.getModifiers()), "上游是 public（access=1）");
        assertEquals(Object.class, method.getReturnType(),
                "上游返回 java/lang/Object，不是 V 的擦除结果（描述符 ...)Ljava/lang/Object;）");
    }

    @Test
    void bakeIsANoOpBecauseNoBakeCallbackIsInstalled() throws Exception {
        Method method = ForgeRegistry.class.getDeclaredMethod("bake");
        assertTrue(Modifier.isPublic(method.getModifiers()), "上游是 public（access=1）");
        assertEquals(void.class, method.getReturnType(), "上游返回 void");
        new ForgeRegistry<Object>("minecraft:item").bake();
    }

    @Test
    void freezeRefusesWithCodeInsteadOfFakingALockState() {
        ForgeRegistry<Object> registry = new ForgeRegistry<>("minecraft:item");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class, registry::freeze);
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛，不许静默置一个会与 isLocked() 打架的状态位: " + thrown.getMessage());
        assertTrue(!registry.isLocked(), "抛了就没有改变任何状态：isLocked() 仍是我们承诺的那个真实答案");
    }

    @Test
    void unfreezeRefusesWithTheSameCodeAsFreeze() {
        ForgeRegistry<Object> registry = new ForgeRegistry<>("minecraft:item");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class, registry::unfreeze);
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "freeze 与 unfreeze 必须同一处置：一条抛一条静默，调用方会以为解冻成功了");
        assertTrue(!registry.isLocked(), "抛了就没有改变任何状态");
    }

    @Test
    void getMissingEventIsDeclaredWithTheUpstreamShape() throws Exception {
        Method method = ForgeRegistry.class.getDeclaredMethod("getMissingEvent",
                net.minecraft.class_2960.class, it.unimi.dsi.fastutil.objects.Object2IntMap.class);
        assertEquals(MissingMappingsEvent.class, method.getReturnType(),
                "上游返回 net/minecraftforge/registries/MissingMappingsEvent");
        assertTrue(Modifier.isPublic(method.getModifiers()), "上游是 public（access=1）");
    }

    @Test
    void loadIdsRefusesWithCodeInsteadOfSilentlySkippingTheRemap() {
        ForgeRegistry<Object> registry = new ForgeRegistry<>("minecraft:item");
        UnsupportedOperationException thrown = assertThrows(UnsupportedOperationException.class,
                () -> registry.loadIds(null, java.util.Map.of(), null, java.util.Map.of(), null,
                        new net.minecraft.class_2960("minecraft", "item")));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛：静默跳过会让读档后的 id 与存档对不上: " + thrown.getMessage());
    }

    @Test
    void makeSnapshotReturnsAnEmptyShapedSnapshot() throws Exception {
        ForgeRegistry<Object> registry = new ForgeRegistry<>("minecraft:item");
        ForgeRegistry.Snapshot snapshot = registry.makeSnapshot();
        assertNotNull(snapshot, "makeSnapshot 必须给出一张快照（上游 new Snapshot 后灌值）");
        assertNotNull(snapshot.ids);
        assertNotNull(snapshot.aliases);
        assertNotNull(snapshot.blocked);
        assertNotNull(snapshot.overrides);
        assertEquals(0, snapshot.ids.size(), "新表没有 id：空就是空，不编");

        UnsupportedOperationException packet = assertThrows(UnsupportedOperationException.class,
                snapshot::getPacketData);
        assertTrue(packet.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"), "同步链路未实现必须带码抛");
        assertThrows(UnsupportedOperationException.class, snapshot::write, "NBT 持久化未实现必须带码抛");
    }
}
