package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 配置生命周期事件的**产品路径**：读盘那一步真的把 {@code ModConfigEvent.Loading} 投给了订阅者。
 *
 * <h2>这条补的是什么（与 {@code ModConfigEventBusDispatchTest} 的分工）</h2>
 *
 * <p>那一组用例证明的是「有人调 {@code dispatchConfigEvent} 时，事件会落到正确的那条总线」。
 * 它们全绿的同时，产品里**没有任何东西去读配置文件**：{@code ConfigTracker#loadConfigs} 把
 * reader → setConfigData → fireEvent(Loading) → save 四步都实现了，{@code ModConfigLoading.load}
 * 也把三类配置都遍历了，而 `ModConfigLoading.afterEntrypoints` **全仓零调用方**。
 * 于是订阅 {@code ModConfigEvent$Loading} 的模组在真游戏里一次也收不到——事件投递器没坏，
 * 是**上游那一步没人走**（「已定义但无人消费」的标准形状：能力齐了，入口没接）。
 *
 * <p>所以这里不构造事件、不手动派发，而是**从盘上的配置文件出发**走一遍产品路径：
 * 写一份 TOML → {@code ModConfigLoading.load} → 断言监听器收到 {@code Loading} 且拿到的值是盘上的值。
 * 只有这一条能把「读盘 → 事件 → 监听器」整条链钉住。
 *
 * <p><b>不覆盖</b>的是 `HostLauncher` 里那一行调用（真启动路径）：那需要起客户端，本机不跑。
 * 报告里按「本机验到读盘这一步，启动那一步由 CI/真机取证」写。
 */
class ModConfigLoadingDispatchTest {

    private static final String MOD_ID = "cfgmod-loading-test";

    static final List<String> SEEN = new ArrayList<>();

    static final class Listener {

        @SubscribeEvent
        public static void onLoading(ModConfigEvent.Loading event) {
            Object value = event.getConfig().getConfigData() == null
                    ? "<null>"
                    : event.getConfig().getConfigData().get("probe");
            SEEN.add("loading:" + event.getConfig().getModId() + ":" + value);
        }
    }

    @BeforeEach
    @AfterEach
    void clear() {
        EventDispatch.reset();
        SEEN.clear();
        String fileName = MOD_ID + "-common.toml";
        ConfigTracker.INSTANCE.fileMap().remove(fileName);
        ConfigTracker.INSTANCE.configSets().values().forEach(
                set -> set.removeIf(config -> fileName.equals(config.getFileName())));
        ConfigTracker.INSTANCE.resetOutcomes();
        System.clearProperty(ModConfigLoading.CONFIG_DIR_PROPERTY);
    }

    @Test
    void aConfigFileOnDiskReachesTheSubscriberWithTheOnDiskValue(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(MOD_ID + "-common.toml"),
                "probe = \"FROM-DISK\"\n", StandardCharsets.UTF_8);
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec(), container(MOD_ID));
        EventDispatch.registerStatic(Listener.class, MOD_ID, EventDispatch.BUS_MOD);

        List<String> ledger = new ArrayList<>();
        ModConfigLoading.load(directory, ledger::add);

        assertEquals(List.of("loading:" + MOD_ID + ":FROM-DISK"), SEEN,
                "读盘没有把 Loading 投给订阅者，或者投过去的值不是盘上的值。"
                        + "日志：" + ledger);
        assertTrue(ledger.stream().anyMatch(line -> line.contains("CONFIG_LOADED")),
                "读盘日志里没有 CONFIG_LOADED 那一行：结局没有留痕，玩家与开发者都看不出这次读没读。实际：" + ledger);
        assertTrue(config.getConfigData() != null && config.getConfigData().get("probe").equals("FROM-DISK"),
                "配置对象上没有挂上盘上的值：模组随后读到的仍是声明里的默认值");
    }

    @Test
    void aMissingConfigFileStaysAPlainAbsenceAndStillReportsItsOutcome(@TempDir Path directory) throws Exception {
        Files.createDirectories(directory);
        ModConfig config = new ModConfig(ModConfig.Type.COMMON, spec(), container(MOD_ID));
        EventDispatch.registerStatic(Listener.class, MOD_ID, EventDispatch.BUS_MOD);

        List<String> ledger = new ArrayList<>();
        ModConfigLoading.load(directory, ledger::add);

        assertEquals(List.of(), SEEN,
                "盘上没有文件却投了 Loading：模组会以为自己的配置被读过了");
        assertTrue(ledger.stream().anyMatch(line -> line.contains("CONFIG_FILE_ABSENT")),
                "文件不存在时既没投事件、也没有 FILE_ABSENT 那行——那就分不清「没有文件」与「配置系统没跑」。实际：" + ledger);
        assertTrue(config.getConfigData() == null, "没有文件却挂上了数据：默认值被一个空文件覆盖了");
    }

    private static ModContainer container(String modId) {
        return new ModContainer(modId, modId) {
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
        builder.define("probe", "UNIMUTE-CONFIG-LOADING-DEFAULT");
        return builder.build();
    }
}
