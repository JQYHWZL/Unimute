package cpw.mods.modlauncher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.RegistryBridge;
import org.junit.jupiter.api.Test;

/**
 * modlauncher 垫片的五个 {@code find*}（加 {@link Launcher#findLayerManager()}）答空时，每一次都要记一行缺口。
 *
 * <h2>为什么</h2>
 *
 * <p>空 {@code Optional} 在上游既是「没有这个服务」，也可能是「宿主没做这一块」——调用方看不出来。
 * 本宿主这六处都是后者（launch plugin 生命周期、启动处理器、模块层、modlauncher 形状的映射都不存在）。
 * 只答空不记账，这一块永远不会出现在启动摘要里；这一组把「答空」与「记账」绑在一起，
 * 并钉住 {@code findNameMapping} 的语义：**映射的唯一判据在我们自己的投影链路上**，不从这里出。
 */
class ModlauncherShimAbsenceTest {

    @Test
    void everyFindStarAnswersEmptyAndRecordsWhy() {
        Environment environment = Launcher.INSTANCE.environment();

        assertEquals(java.util.Optional.empty(), environment.findLaunchPlugin("anything"));
        assertEquals(java.util.Optional.empty(), environment.findLaunchHandler("anything"));
        assertEquals(java.util.Optional.empty(), environment.findModuleLayerManager());
        assertEquals(java.util.Optional.empty(), environment.findNameMapping("srg"));
        assertEquals(java.util.Optional.empty(), Launcher.INSTANCE.findLayerManager());

        StringBuilder recorded = new StringBuilder();
        for (var gap : RegistryBridge.gapsForTest()) {
            recorded.append(gap).append('\n');
        }
        String text = recorded.toString();
        for (String member : new String[] {"Environment#findLaunchPlugin", "Environment#findLaunchHandler",
                "Environment#findModuleLayerManager", "Environment#findNameMapping",
                "Launcher#findLayerManager"}) {
            assertTrue(text.contains(member), "答空必须伴随记录：" + member + " 不在 " + text);
        }
    }

    @Test
    void propertiesStillRoundTrip() {
        Environment environment = Launcher.INSTANCE.environment();
        // 属性表是真的（不是空表）：这条防的是「为了记账把正常读写的路也堵了」。
        TypesafeMap.Key<String> key = TypesafeMap.Key.getOrCreate(Launcher.INSTANCE.blackboard(), "test.property",
                String.class);
        environment.computePropertyIfAbsent(key, ignored -> "value");
        assertEquals(java.util.Optional.of("value"), environment.getProperty(key));
    }
}
