package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code overwrites}（{@code conformVisibility} / {@code requireAnnotations}）的承载口径：
 * <b>读、校验、不记缺口</b>——读法与裁决只有一份，在 {@link MixinOverwriteOptions}。
 *
 * <p>语料锚：是 12 件 1.20.1 制品上 {@code METADATA_KEY_UNSUPPORTED} 的绝大多数（16 条），
 * 写法只有 {@code conformVisibility: true}（embeddium/iris/oculus/sodium/supplementaries/modernfix/c2me）
 * 与 {@code requireAnnotations: true}（fabric-tag-api-v1）两种——都是「要求声明后的那一档」，
 * 而本加载器的覆写实现（只认 {@code @Overwrite}、覆写保留宿主方法访问标志）本来就在那一档上。
 */
class MixinOverwriteOptionsTest {

    private static final String CONFIG = "overwrite-options.mixins.json";

    @Test
    void conformVisibilityAndRequireAnnotationsAreReadNotDebts(@TempDir Path directory) throws IOException {
        for (String options : List.of(
                "\"overwrites\": {\"conformVisibility\": true}",
                "\"overwrites\": {\"requireAnnotations\": true}",
                "\"overwrites\": {\"conformVisibility\": false, \"requireAnnotations\": false}")) {
            Path jar = jar(directory, """
                    {
                      "package": "com.example.mixin",
                      "mixins": ["ExampleMixin"],
                      %s
                    }
                    """.formatted(options));

            FabricConverter.Outcome.Converted converted = assertInstanceOf(
                    FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar),
                    "overwrites 的两个字段都是上游 true/false 的合法写法：" + options);

            assertTrue(
                    converted.gaps().stream().noneMatch(gap -> gap.declaration().startsWith("mixinConfig.overwrites")),
                    "读得懂、也已经按 true 档做的开关，不许再记成缺口：" + converted.gaps());
            assertFalse(
                    converted.ir().mixins().get(0).ignoredKeys().stream().anyMatch(key -> key.startsWith("overwrites")),
                    "读过并校验的键不进「我们放弃了什么」那一栏：" + converted.ir().mixins().get(0).ignoredKeys());
        }
    }

    /** 取值不是布尔：上游 Gson 反序列化直接抛，按配置写坏拒绝（与 {@code required}/{@code maxShiftBy} 同判）。 */
    @Test
    void nonBooleanSwitchIsRefusedAsMalformed(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "overwrites": {"conformVisibility": "yes"}
                }
                """);

        FabricConverter.Outcome.Refused refused = assertInstanceOf(
                FabricConverter.Outcome.Refused.class, new FabricConverter().convert(jar));

        assertTrue(refused.refusal().detail().contains("conformVisibility"), refused.refusal().detail());
    }

    /** {@code overwrites} 整个不是对象：同样写坏。 */
    @Test
    void nonObjectOverwritesIsRefusedAsMalformed(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "overwrites": true
                }
                """);

        FabricConverter.Outcome.Refused refused = assertInstanceOf(
                FabricConverter.Outcome.Refused.class, new FabricConverter().convert(jar));

        assertTrue(refused.refusal().detail().contains("overwrites"), refused.refusal().detail());
    }

    /** 多出来的子键我们读不懂：那是缺口（我方债），不是放行、也不是制品缺陷。 */
    @Test
    void unknownSubkeyIsStillAGap(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "package": "com.example.mixin",
                  "mixins": ["ExampleMixin"],
                  "overwrites": {"conformVisibility": true, "futureSwitch": true}
                }
                """);

        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar));

        assertTrue(
                converted.gaps().stream().anyMatch(gap ->
                        gap.declaration().startsWith("mixinConfig.overwrites.futureSwitch")
                                && gap.code().equals(CapabilityGapCodes.Code.METADATA_KEY_UNSUPPORTED.code())),
                "不认识的子键仍要逐条挂缺口码：" + converted.gaps());
        assertTrue(
                converted.gaps().stream().noneMatch(gap -> gap.declaration().equals("mixinConfig.overwrites ("
                        + CONFIG + ")")),
                "父键本身已被读取，不该再被白名单拦下记一条：" + converted.gaps());
    }

    private static Path jar(Path directory, String config) throws IOException {
        return FabricFixtures.mod("overwrite-options.jar", """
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
