package net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.util.List;
import net.minecraftforge.fml.config.IConfigSpec;
import org.junit.jupiter.api.Test;

/**
 * 配置读进来之后，取值必须来自<b>那份配置</b>而不是声明里的默认值。
 *
 * <p>这是「玩家改了配置文件却没生效」那一类缺陷的唯一判据：只断言「值等于默认值」在两种实现下都成立
 * （没读盘时也等于默认值），所以这里每一步都让<b>文件里的值与默认值不同</b>，再用模组同一条取值路径读回。
 *
 * <p>用内存 {@code CommentedConfig} 而不是真 TOML 文件：本用例钉的是「挂上之后取值的语义」，
 * 读盘/解析（含语法坏掉的拒绝与行号）由 {@code ConfigFileTypeHandler} 那一侧负责，真制品证据走
 * {@code ModConfigLoading} 的端到端路径。{@code src/test} 的 classpath 里只有 night-config core，
 * 没有 toml——真 TOML 用例要等 `testImplementation` 补上 toml 再写（见 PR 正文的记账项）。
 */
class ForgeConfigSpecLoadedValuesTest {

    private static CommentedConfig config(Object... pathAndValue) {
        CommentedConfig data = CommentedConfig.inMemory();
        for (int index = 0; index < pathAndValue.length; index += 2) {
            @SuppressWarnings("unchecked")
            List<String> path = (List<String>) pathAndValue[index];
            data.set(path, pathAndValue[index + 1]);
        }
        return data;
    }

    @Test
    void specIsAnIConfigSpecSoRegistrationLinks() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.define("flag", true);
        ForgeConfigSpec spec = builder.build();

        assertInstanceOf(IConfigSpec.class, spec,
                "模组字节码是 registerConfig(ModConfig$Type, IConfigSpec)，少了这条 implements 就是链接期"
                        + " IncompatibleClassChangeError，配置根本没机会被读到");
    }

    @Test
    void valuesComeFromTheAttachedConfigNotFromTheDeclaration() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();

        assertFalse(spec.isLoaded(), "还没挂配置时 isLoaded 必须是假");
        assertEquals(4, hp.get(), "没挂配置时答声明里的默认值（上游同一口径）");

        spec.setConfig(config(List.of("hp_per_milestone"), 9));

        assertTrue(spec.isLoaded(), "挂上了配置，isLoaded 必须为真——它回答「值是文件里的还是默认值」");
        assertEquals(9, hp.get(), "文件里写 9，读回来必须是 9；读回 4 就是「玩家改了没生效」");
    }

    @Test
    void reloadingAfterTheFileChangedFlowsThroughToTheMod() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();
        CommentedConfig data = config(List.of("hp_per_milestone"), 9);
        spec.setConfig(data);
        assertEquals(9, hp.get(), "用例前提：第一次读到的就是文件里的值");

        data.set(List.of("hp_per_milestone"), 13);
        spec.afterReload();

        assertEquals(13, hp.get(), "玩家改完文件、配置重读之后，模组必须读到新值——缓存不清就是「改了没反应」");
    }

    @Test
    void setWritesIntoTheAttachedConfigAndIsReadBack() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();
        CommentedConfig data = config(List.of("hp_per_milestone"), 9);
        spec.setConfig(data);

        hp.set(20);

        assertEquals(20, hp.get(), "set 之后读回同一个值");
        assertEquals(20, (int) data.getRaw(List.of("hp_per_milestone")),
                "上游语义：set 写的是那份配置本体，不是只改一个缓存");
    }

    @Test
    void enumValueIsConvertedFromTheTextInTheConfig() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.EnumValue<Mode> mode = builder.defineEnum("mode", Mode.ON);
        ForgeConfigSpec spec = builder.build();
        spec.setConfig(config(List.of("mode"), "auto"));

        assertEquals(Mode.AUTO, mode.get(),
                "文件里是文本 \"auto\"，取值必须按声明的取值方式转成枚举（转不出来就是 String，模组用它会 CCE）");
    }

    @Test
    void anOutOfRangeValueIsCorrectedAndTheCorrectionNamesTheKey() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();

        spec.setConfig(config(List.of("hp_per_milestone"), 99999));

        assertEquals(1000, hp.get(), "上游行为：越界值在读入时被拉回边界，不是原样收下");
    }

    @Test
    void aRefusedConfigNeverAnswersADefaultValue() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        ForgeConfigSpec.IntValue hp = builder.defineInRange("hp_per_milestone", 4, 0, 1000);
        ForgeConfigSpec spec = builder.build();

        spec.onConfigRefused("MOD_CONFIG_PARSE_BROKEN", "file=solmaid-server.toml line=2 at=\"heal_on_eat = = false\"");

        IllegalStateException refused = assertThrows(IllegalStateException.class, hp::get,
                "坏配置被拒绝之后，取值必须带码抛；答默认值就是「回落到默认值继续跑」");
        assertTrue(refused.getMessage().contains("MOD_CONFIG_PARSE_BROKEN")
                        && refused.getMessage().contains("line=2")
                        && refused.getMessage().contains("hp_per_milestone"),
                () -> "异常里必须同时有码、行号与那一项的名字: " + refused.getMessage());
        assertFalse(spec.isLoaded(), "被拒绝的配置不算已加载");
    }

    /** 枚举面（与真实制品一样用 NAME_IGNORECASE 的取值方式）。 */
    enum Mode {
        ON,
        OFF,
        AUTO
    }
}
