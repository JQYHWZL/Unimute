package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code injectors.maxShiftBy} 的承载口径：**校验、留痕、不记缺口**。
 *
 * <p>上游证据（随包源码）：配置级上限，缺省 0（{@code InjectionPoint.DEFAULT_ALLOWED_SHIFT_BY}），
 * 生效值钳在 [0,5]（{@code MAX_ALLOWED_SHIFT_BY}，{@code MixinConfig#getMaxShiftBy}）。
 * 加载器的注入层不实现 {@code by} 平移：任何带 {@code by} 的注入都按
 * {@code AT_SHIFT_BY_UNSUPPORTED} 自己出码，与这个上限取什么值无关——所以承载它不会改变
 * 本次应用的注入集合，落到配置的「认了但没搬运」清单（{@code ignoredKeys}，
 * {@code GapLedger.ignoredConfigKeys} 会逐条打印），既不是缺口也不是静默吞掉。
 *
 * <p>真实语料锚点：fabric-lifecycle-events-v1（{@code maxShiftBy: 3}）、appleskin、architectury、
 * iris/oculus——此前它按 {@code METADATA_KEY_UNSUPPORTED} 记缺口，理由文本还是错抄的
 * 「逐注解覆盖」。
 */
class MixinInjectorsMaxShiftByTest {

    private static final String CONFIG = "shift.mixins.json";

    @Test
    void maxShiftByIsValidatedAndTracedWithoutAGap(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "injectors": {
                    "defaultRequire": 1,
                    "maxShiftBy": 3
                  }
                }
                """);

        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar));

        List<String> ignored = converted.ir().mixins().get(0).ignoredKeys();
        assertTrue(ignored.contains("injectors.maxShiftBy"),
                "认了的键要按「认了但没搬运」留痕：" + ignored);
        assertTrue(
                converted.gaps().stream()
                        .noneMatch(gap -> gap.declaration().startsWith("mixinConfig.injectors.maxShiftBy")),
                "上限在注入层不实现 by 平移的前提下对注入集合无影响，不再是缺口：" + converted.gaps());
        assertTrue(
                converted.gaps().stream()
                        .noneMatch(gap -> gap.code()
                                .equals(CapabilityGapCodes.Code.METADATA_KEY_UNSUPPORTED.code())),
                "这件制品不该再背元数据键缺口：" + converted.gaps());
    }

    /** 取值读不出来（不是整数）就是配置写坏：拒绝，并指出是哪个键——与 defaultRequire 同判。 */
    @Test
    void nonIntegralMaxShiftByIsRefusedAsMalformed(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "injectors": {
                    "maxShiftBy": "three"
                  }
                }
                """);

        FabricConverter.Outcome.Refused refused = assertInstanceOf(
                FabricConverter.Outcome.Refused.class, new FabricConverter().convert(jar));
        assertTrue(refused.refusal().detail().contains("maxShiftBy"), refused.refusal().detail());
    }

    private static Path jar(Path directory, String config) throws IOException {
        return FabricFixtures.mod("shift.jar", """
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
