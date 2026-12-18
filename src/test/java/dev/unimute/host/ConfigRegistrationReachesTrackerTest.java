package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 「写进容器的那一份必须同时进读盘账本」——一条只会走产品路径的判据。
 *
 * <h2>这条用例要防的事故（2026-12-18 探针实测）</h2>
 *
 * <p>`ModLoadingContext#registerConfig` 的垫片把配置写进 {@code ModContainer#addConfig}，
 * 而 `ModConfigLoading.load` 从 {@link ConfigTracker#configSets()} 读——<b>两张表互不喂</b>。
 * 症状是「模组按上游写法登记了配置，台账却说这一轮没有模组登记」，于是 TOML 一次都不会被读。
 *
 * <p>所以这里不走任何夹具捷径：**先按模组的方式登记**（{@code ModContainer#addConfig}，也就是
 * {@code registerConfig} 委托的那一步），再看读盘那一侧能不能查到同一份 spec。
 * 反向用例同样重要：不登记时账本必须为空——否则「空」与「有」在报表上分不开。
 */
class ConfigRegistrationReachesTrackerTest {

    private static final String MOD_ID = "probe-config-test";
    private static final String FILE_NAME = MOD_ID + "-common.toml";

    @AfterEach
    void clearTracker() {
        ConfigTracker.INSTANCE.fileMap().remove(FILE_NAME);
        ConfigTracker.INSTANCE.configSets().values().forEach(set -> set.removeIf(
                config -> FILE_NAME.equals(config.getFileName())));
    }

    @Test
    void aConfigRegisteredThroughTheContainerIsVisibleToTheReadSide() {
        ForgeConfigSpec spec = spec();
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec, container());
        ModContainer container = container();

        container.addConfig(config);

        assertSame(config, ConfigTracker.INSTANCE.fileMap().get(config.getFileName()),
                "容器收下的那一份必须在读盘账本里：两张表互不喂时 TOML 永远不会被读");
        assertTrue(ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.COMMON).contains(config),
                "按类型那张表里也要有它（loadConfigs 就是遍历这一张）");
        assertEquals(MOD_ID, ConfigTracker.INSTANCE.configsByMod().get(MOD_ID).get(ModConfig.Type.COMMON).getModId(),
                "按模组那张表里也要有它（台账按模组打印）");
    }

    @Test
    void registeringTheSameInstanceTwiceIsIdempotent() {
        ForgeConfigSpec spec = spec();
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec, container());
        ModContainer container = container();

        container.addConfig(config);
        container.addConfig(config);

        assertEquals(1, ConfigTracker.INSTANCE.fileMap().size(),
                "同一份对象重复登记不该变成两条（幂等这一层在 ConfigRegistration 里）: "
                        + ConfigTracker.INSTANCE.fileMap().keySet());
    }

    @Test
    void nothingRegisteredLeavesTheLedgerEmptySoTheReportCanSaySo() {
        assertTrue(ConfigTracker.INSTANCE.fileMap().isEmpty(),
                "没登记就是空——「空」与「有」必须是两个值，否则台账会把空读成有");
        assertFalse(ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.COMMON).stream()
                        .anyMatch(config -> FILE_NAME.equals(config.getFileName())),
                "按类型那张表里也不许凭空出现这一份");
    }

    /** {@code ModContainer} 是抽象类（上游只有 {@code protected ModContainer(String,String)}）：测试用匿名子类拿到真实例。 */
    private static ModContainer container() {
        // ModContainer 的两个抽象成员是上游就有的（matches/getMod）；夹具只需要一个能承载配置的真实例。
        return new ModContainer(MOD_ID, MOD_ID) {
            @Override
            public boolean matches(Object mod) {
                return mod == this;
            }

            @Override
            public Object getMod() {
                return this;
            }
        };
    }

    private static ForgeConfigSpec spec() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.define("probe", "UNIMUTE-TOML-DEFAULT");
        return builder.build();
    }
}
