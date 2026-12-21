package net.minecraftforge.fml.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 配置面的三处「记一行 + 继续」必须带码，处置仍照上游。
 *
 * <p>这三处失败都不该中断加载（上游同一判断）：卸载时监听摘不掉、备份轮转失败、玩家手改后热重载解析失败。
 * 但此前它们是**裸文本**：报表按码聚合时这个位置不存在，于是「这一局没有备份」「玩家改的配置没生效」
 * 在数据里没有任何痕迹。本用例盯的那一件事是「那一行里有登记的码」——
 * 行为（不抛、保住上一份值）另有用例在 {@code ConfigFileTypeHandlerTomlTest} 里钉。
 */
class ConfigFileDegradationCodeTest {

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

    /** 三处码都在事件码表里（登记 ⇒ 产出点必须跟上，反之亦然）。 */
    @Test
    void everyConfigDegradationCodeIsRegistered() {
        assertTrue(dev.unimute.failure.EventCodes.isEventCode(dev.unimute.failure.EventCodes.CONFIG_WATCH_REMOVAL_FAILED));
        assertTrue(dev.unimute.failure.EventCodes.isEventCode(dev.unimute.failure.EventCodes.CONFIG_BACKUP_FAILED));
        assertTrue(dev.unimute.failure.EventCodes.isEventCode(dev.unimute.failure.EventCodes.CONFIG_RELOAD_BROKEN));
    }

    /** 修前红的这一条：备份失败打的是裸文本（码未登记，报表看不见）。 */
    @Test
    void backupFailureIsReportedWithItsCode(@TempDir Path directory) throws Exception {
        Path configPath = directory.resolve("degraded-common.toml");
        CommentedFileConfig config = CommentedFileConfig.builder(directory.resolve("degraded-common.toml"))
                .build();
        Files.deleteIfExists(configPath); // 文件不存在：Files.copy 必然失败

        String printed = captured(() -> ConfigFileTypeHandler.backUpConfig(config));

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.CONFIG_BACKUP_FAILED),
                "备份失败必须带码： " + printed);
        assertTrue(printed.contains("effect="), "还要说清后果（本次没有备份）： " + printed);
        assertFalse(Files.exists(directory.resolve("degraded-common.toml.bak")), "用例前提：确实没备份成功");
    }

    /** 热重载失败：码必须在，且旧值仍生效（那条行为在上游同形，这里只验码与「不抛」）。 */
    @Test
    void brokenReloadIsReportedWithItsCodeAndKeepsRunning(@TempDir Path directory) throws Exception {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue value = builder.defineInRange("reload_code_hp", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();
        ModContainer container = dev.unimute.host.shims.ForgeModContainers.forMod("reloadcode");
        ModConfig modConfig = new ModConfig(ModConfig.Type.COMMON, spec, container, "reloadcode-common.toml");
        Path file = directory.resolve("reloadcode-common.toml");
        Files.writeString(file, "reload_code_hp = 7\n", StandardCharsets.UTF_8);
        CommentedFileConfig data = ConfigFileTypeHandler.TOML.reader(directory).apply(modConfig);
        modConfig.setConfigData(data);
        assertEquals(7, value.get(), "用例前提：先按文件里的 7 生效");

        Files.writeString(file, "reload_code_hp = = 9\n", StandardCharsets.UTF_8);
        String printed = captured(() -> new ConfigFileTypeHandler.ConfigWatcher(modConfig, data, null).run());

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.CONFIG_RELOAD_BROKEN),
                "热重载坏掉必须带码： " + printed);
        assertEquals(7, value.get(), "上游处置：保住上一份已加载的值");
    }

    /** 监听摘除失败这一支：码在源码里被引用（它的触发要 FileWatcher 真的抛，本批不做假触发）。 */
    @Test
    void watchRemovalCodeHasAProducingSite() throws Exception {
        String source = Files.readString(
                Path.of("src/main/java/net/minecraftforge/fml/config/ConfigFileTypeHandler.java"),
                StandardCharsets.UTF_8);

        assertTrue(source.contains("EventCodes.CONFIG_WATCH_REMOVAL_FAILED"),
                "登记一个码就要有产出点：事件码表里有一条，产品里必须真抛它");
    }
}
