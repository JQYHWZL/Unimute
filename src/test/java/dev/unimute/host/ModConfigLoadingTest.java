package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 配置文件不存在时的结局：<b>不加载、不假装已加载、留一行点名文件与人话理由</b>。
 *
 * <p>为什么单钉这一条：上游会替玩家建一个空 TOML，于是「文件不存在」与「文件存在但全默认」
 * 在 {@code isLoaded()} 上分不开。我们的口径是「没有就是没有」，这样 {@code isLoaded()} 才有信息量。
 * 判据三件事缺一不可：{@code isLoaded()} 为假、结局是 {@code FILE_ABSENT}、台账行里点得到文件名。
 */
class ModConfigLoadingTest {

    @Test
    void missingConfigFileIsReportedAndLeavesTheSpecUnloaded(@TempDir Path directory) {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();
        ModContainer container = dev.unimute.host.shims.ForgeModContainers.forMod("cfgabsenttest");
        new ModConfig(ModConfig.Type.COMMON, spec, container, "cfgabsenttest-common.toml");

        List<String> ledger = new ArrayList<>();
        List<ConfigTracker.Outcome> outcomes = ModConfigLoading.load(directory, ledger::add);

        assertEquals(1, outcomes.size(), () -> "只登记了一份配置，结局也该只有一条: " + ledger);
        assertEquals(ConfigTracker.Outcome.Kind.FILE_ABSENT, outcomes.get(0).kind(),
                () -> "文件不存在就是 FILE_ABSENT，不是「加载成功」也不是「拒绝」: " + ledger);
        assertFalse(spec.isLoaded(), "没有文件就不能说已加载；说已加载会让「玩家改了没生效」无从查起");
        assertEquals(4, hp.get(), "这一份按声明里的默认值生效（与上游在文件缺席时给的值一致）");
        assertTrue(ledger.stream().anyMatch(line -> line.startsWith(ModConfigCodes.CONFIG_FILE_ABSENT)
                        && line.contains("cfgabsenttest-common.toml")),
                () -> "缺文件必须留一行带码、点名文件的台账，不许静默: " + ledger);
    }
}
