package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「上游会因此跳过或改写、我们照旧应用」的声明：{@code minVersion} 与 {@code compatibilityLevel}。
 *
 * <p>它们不是「已经支持」——上游在自身 Mixin 版本低于 {@code minVersion} 时会跳过整个配置，
 * {@code compatibilityLevel} 约束注入后字节码的目标级别。我们照配置全文应用，所以每条都要以缺口键留痕
 * （我方债），而不是静默放行、也不是写进 {@code ignoredKeys}（那一栏是「没认出来、丢了」）。
 *
 * <p>{@code plugin} 已不再属于这一栏：插件类名随配置带进 IR，由宿主的插件门（{@code PluginMixinGate}）
 * 按 {@code shouldApplyMixin}/{@code shouldApplyEnvironment} 逐类判定，因此不记转换期缺口。
 */
class MixinVersionGatesTest {

    private static final String CONFIG = "gates.mixins.json";

    @Test
    void minVersionAboveOurImplementationIsACapabilityGap(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome.Converted converted = convert(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "minVersion": "0.9.0"
                }
                """);

        assertTrue(
                converted.gaps().stream()
                        .anyMatch(gap -> gap.declaration().startsWith("mixinConfig.minVersion (=0.9.0)")
                                && gap.code().equals(CapabilityGapCodes.Code.METADATA_KEY_UNSUPPORTED.code())),
                "上游会跳过这个配置，我们照旧应用：必须是缺口，不许静默放行：" + converted.gaps());
        assertTrue(
                converted.gaps().stream().anyMatch(gap -> gap.reason().contains(MixinVersion.IMPLEMENTED)),
                "缺口理由要写清我们自报的版本：" + converted.gaps());
        assertTrue(
                converted.ir().mixins().get(0).ignoredKeys().isEmpty(),
                "认了的键不许写进「我们放弃了什么」：" + converted.ir().mixins().get(0).ignoredKeys());
    }

    @Test
    void minVersionSatisfiedByOurImplementationIsNotReported(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome.Converted converted = convert(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "minVersion": "0.8"
                }
                """);

        assertTrue(
                converted.gaps().stream().noneMatch(gap -> gap.declaration().startsWith("mixinConfig.minVersion")),
                "0.8 ≤ 我们自报的版本，上游也不会跳过它，不是缺口：" + converted.gaps());
    }

    @Test
    void configPluginIsCarriedIntoTheIrInsteadOfBeingACapabilityGap(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome.Converted converted = convert(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "plugin": "com.example.mixin.ExamplePlugin"
                }
                """);

        UmIr.MixinConfig config = converted.ir().mixins().get(0);
        assertEquals(
                "com.example.mixin.ExamplePlugin",
                config.plugin(),
                "插件类名必须随配置带进 IR，宿主插件门据此逐类判定：");
        assertTrue(
                config.pluginGated(),
                "pluginGated 只由 IR 里的 plugin 字段回答：");
        assertTrue(
                converted.gaps().stream().noneMatch(gap -> gap.declaration().startsWith("mixinConfig.plugin")),
                "插件宿主已执行 shouldApplyMixin，转换期不再把这当作缺口：" + converted.gaps());
    }

    @Test
    void compatibilityLevelAboveOurTargetIsACapabilityGap(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome.Converted converted = convert(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "compatibilityLevel": "JAVA_21"
                }
                """);

        assertTrue(
                converted.gaps().stream()
                        .anyMatch(gap -> gap.declaration().startsWith("mixinConfig.compatibilityLevel (=JAVA_21)")
                                && gap.code().equals(CapabilityGapCodes.Code.METADATA_KEY_UNSUPPORTED.code())),
                "高于目标级别的兼容级别我们不施加，属于能力缺口：" + converted.gaps());
    }

    @Test
    void malformedMinVersionIsRefusedNamingTheKey(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome.Refused refused = assertInstanceOf(
                FabricConverter.Outcome.Refused.class,
                new FabricConverter().convert(jar(directory, """
                        {
                          "package": "com.example.mixin",
                          "mixins": ["ExampleMixin"],
                          "minVersion": "newest"
                        }
                        """)));

        assertTrue(refused.refusal().detail().contains("minVersion"), refused.refusal().detail());
    }

    private static FabricConverter.Outcome.Converted convert(Path directory, String config) throws IOException {
        FabricConverter.Outcome outcome = new FabricConverter().convert(jar(directory, config));
        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class, outcome, "这三条声明都不该让整件制品被拒");
        assertEquals(1, converted.ir().mixins().size());
        return converted;
    }

    private static Path jar(Path directory, String config) throws IOException {
        return FabricFixtures.mod("gates.jar", """
                {
                  "schemaVersion": 1,
                  "id": "examplemod",
                  "version": "1.0.0",
                  "mixins": ["%s"]
                }
                """.formatted(CONFIG))
                .json(CONFIG, config)
                .classEntry("com.example.mixin.ExampleMixin")
                .write(directory);
    }
}
