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
                () -> registry.loadIds(null, java.util.Map.of(), null, java.util.Map.of(), null, null));
        assertTrue(thrown.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"),
                "未实现必须带码抛：静默跳过会让读档后的 id 与存档对不上: " + thrown.getMessage());
    }

    @Test
    void makeSnapshotAndSnapshotsMembersMatchTheUpstreamSurface() throws Exception {
        Method makeSnapshot = ForgeRegistry.class.getDeclaredMethod("makeSnapshot");
        assertEquals(ForgeRegistry.Snapshot.class, makeSnapshot.getReturnType(),
                "上游返回 ForgeRegistry$Snapshot（类级缺口那一行就是因为它）");

        // 类的成员面按上游 javap -p 逐条钉住：四个字段 + 构造器 + 四个方法。
        // 不实例化 Snapshot —— 它的字段类型来自 fastutil，而 fastutil 只在主编译期（测试运行期没有它）。
        assertEquals(java.util.Map.class, ForgeRegistry.Snapshot.class.getField("aliases").getType());
        assertEquals(it.unimi.dsi.fastutil.ints.IntSet.class,
                ForgeRegistry.Snapshot.class.getField("blocked").getType());
        assertEquals(it.unimi.dsi.fastutil.objects.Object2IntMap.class,
                ForgeRegistry.Snapshot.class.getField("ids").getType());
        assertEquals(java.util.Map.class, ForgeRegistry.Snapshot.class.getField("overrides").getType());
        assertTrue(Modifier.isPublic(ForgeRegistry.Snapshot.class.getDeclaredConstructor().getModifiers()),
                "上游 <init>()V 是 public");
        assertTrue(Modifier.isPublic(ForgeRegistry.Snapshot.class
                .getDeclaredMethod("getPacketData").getModifiers()), "上游 getPacketData() 是 public");
        assertEquals(ForgeRegistry.Snapshot.class, ForgeRegistry.Snapshot.class
                .getDeclaredMethod("read", net.minecraft.class_2487.class).getReturnType(),
                "上游 read(CompoundTag) 是 static 且返回 Snapshot");
        assertEquals(ForgeRegistry.Snapshot.class, ForgeRegistry.Snapshot.class
                .getDeclaredMethod("read", net.minecraft.class_2540.class).getReturnType(),
                "上游 read(FriendlyByteBuf) 是 static 且返回 Snapshot");
        assertEquals(net.minecraft.class_2487.class, ForgeRegistry.Snapshot.class
                .getDeclaredMethod("write").getReturnType(), "上游 write() 返回 CompoundTag");

        // 取值层：新表拍出来的快照就是空表（上游在没有被改过的表上也给空），序列化带码抛。
        ForgeRegistry<Object> registry = new ForgeRegistry<>("minecraft:item");
        ForgeRegistry.Snapshot snapshot = registry.makeSnapshot();
        assertEquals(0, snapshot.ids.size(), "新表没有 id：空就是空，不编");
        assertTrue(snapshot.aliases.isEmpty());
        UnsupportedOperationException packet = assertThrows(UnsupportedOperationException.class,
                snapshot::getPacketData);
        assertTrue(packet.getMessage().contains("SHIM_MEMBER_UNIMPLEMENTED"), "同步链路未实现必须带码抛");
        assertThrows(UnsupportedOperationException.class, snapshot::write, "NBT 持久化未实现必须带码抛");
    }
}
