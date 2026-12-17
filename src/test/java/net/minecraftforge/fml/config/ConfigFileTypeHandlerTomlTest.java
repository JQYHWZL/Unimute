package net.minecraftforge.fml.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModContainer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 真 TOML 文件上的三条结局：<b>读到文件里的值 / 文件缺席 / 语法坏掉带行号拒绝</b>。
 *
 * <p>为什么这三条必须用真文件而不是内存 {@code CommentedConfig}：判据要的是「玩家改的那份盘上文件」。
 * 内存配置绕过了 {@code CommentedFileConfig} 的解析与编码路径，而「语法坏掉」这件事只在那条路径上才存在。
 * （{@code ForgeConfigSpecLoadedValuesTest} 钉的是挂上之后的取值语义，两者测的不是同一层。）
 *
 * <p>每个用例用**自己的文件名与模组 id**：{@code ConfigTracker} 是进程级单例，同名文件第二次登记会按上游
 * 口径拒绝（`Config conflict detected!`），共用一个名字会让「谁先跑」决定另一个用例的红绿。
 */
class ConfigFileTypeHandlerTomlTest {

    private static ForgeConfigSpec.Builder builder() {
        return new ForgeConfigSpec.Builder();
    }

    /** 用给定的 modId 与文件名登记一份配置（走模组同一条路：ModContainer → ModConfig → ConfigTracker）。 */
    private static ForgeConfigSpec register(String modId, String fileName, ForgeConfigSpec spec) {
        ModContainer container = dev.unimute.host.shims.ForgeModContainers.forMod(modId);
        new ModConfig(ModConfig.Type.COMMON, spec, container, fileName);
        return spec;
    }

    private static void write(Path directory, String fileName, String content) throws IOException {
        Files.writeString(directory.resolve(fileName), content, StandardCharsets.UTF_8);
    }

    @Test
    void aValueInTheFileIsWhatTheModReads(@TempDir Path directory) throws IOException {
        ForgeConfigSpec.Builder builder = builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = register("tomlread", "tomlread-common.toml", builder.build());
        write(directory, "tomlread-common.toml", "hp_per_milestone = 9\n");

        ConfigTracker.INSTANCE.loadConfigs(ModConfig.Type.COMMON, directory);

        assertTrue(spec.isLoaded(), "文件在盘上并被读进来了，isLoaded 必须为真");
        assertEquals(9, hp.get(), "文件里写 9，模组读到的就必须是 9（默认值是 4）");
    }

    @Test
    void aMissingFileIsReportedAsAbsentAndTheDefaultStand(@TempDir Path directory) {
        ForgeConfigSpec.Builder builder = builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = register("tomlabsent", "tomlabsent-common.toml", builder.build());

        ConfigTracker.INSTANCE.loadConfigs(ModConfig.Type.COMMON, directory);

        ConfigTracker.Outcome outcome = outcomeOf("tomlabsent-common.toml");
        assertEquals(ConfigTracker.Outcome.Kind.FILE_ABSENT, outcome.kind(),
                () -> "文件不存在就是 FILE_ABSENT（不是加载成功、也不是拒绝）: " + outcome);
        assertFalse(spec.isLoaded(), "没有文件就不能说已加载");
        assertEquals(4, hp.get(), "缺席时答声明里的默认值");
    }

    @Test
    void brokenSyntaxIsRefusedWithTheLineAndTheRawText(@TempDir Path directory) throws IOException {
        ForgeConfigSpec.Builder builder = builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = register("tomlbroken", "tomlbroken-common.toml", builder.build());
        write(directory, "tomlbroken-common.toml", "hp_per_milestone = 9\nheal_on_eat = = false\n");

        ConfigTracker.INSTANCE.loadConfigs(ModConfig.Type.COMMON, directory);

        ConfigTracker.Outcome outcome = outcomeOf("tomlbroken-common.toml");
        assertEquals(ConfigTracker.Outcome.Kind.PARSE_BROKEN, outcome.kind(),
                () -> "语法坏掉是 PARSE_BROKEN，绝不回落到默认值继续跑: " + outcome);
        assertTrue(outcome.detail().contains("line=2"),
                () -> "必须点名第几行（第 2 行就是坏的那一行）: " + outcome.detail());
        assertTrue(outcome.detail().contains("heal_on_eat = = false"),
                () -> "必须把那一行原文贴出来，玩家才知道该删哪一行: " + outcome.detail());
        assertFalse(spec.isLoaded(), "被拒绝的配置不算已加载");

        IllegalStateException refused = assertThrows(IllegalStateException.class, hp::get,
                "被拒绝之后取值必须带码抛——答默认值就是「最坏的静默降级」");
        assertTrue(refused.getMessage().contains("MOD_CONFIG_PARSE_BROKEN") && refused.getMessage().contains("line=2"),
                () -> "异常里要有码与行号: " + refused.getMessage());
    }

    /** 本次加载里某个文件名的结局；找不到就直接失败，不返回一个「看起来没事」的空值。 */
    private static ConfigTracker.Outcome outcomeOf(String fileName) {
        List<ConfigTracker.Outcome> outcomes = new ArrayList<>(ConfigTracker.INSTANCE.outcomes());
        return outcomes.stream()
                .filter(outcome -> outcome.fileName().equals(fileName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("这次加载里没有 " + fileName + " 的结局: " + outcomes));
    }
}
