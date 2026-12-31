package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * refmap 通配键的承载口径：**原样键命中 = 表值就是运行期事实**，不再记通配缺口。
 *
 * <p>上游证据（随包源码）：{@code ReferenceMapper.remap} 只有原样键查找
 * （{@code classMappings.get(reference)}，查不到原样返回）；{@code MemberInfo.parse(input, context)}
 * 先 {@code context.remap(name)} 再解析 owner/name/量词——选择器 {@code "tick*"} 被表值整串替换，
 * 量词随替换消失（或随值保留）。所以转换器在 refmap 原样键命中时照表承载；
 * 前缀兜底（我们自己的启发式，上游没有）保持选择器原文，交给预检逐落点解析。
 *
 * <p>真实语料锚点：create-fabric 的 {@code "setupAnim*"}、indium 的 {@code "<init>*"}、
 * supplementaries 的 {@code "getTextureLocation*"}——此前这一档整条注入被缺口跳过，
 * 连代表落点都没承载（比上游少做）。
 */
class RefmapWildcardSelectorCarryTest {

    private static final String CONFIG = "wild.mixins.json";
    private static final String REFMAP = "wild-refmap.json";
    private static final String MIXIN_CLASS = "com.example.mixin.WildcardInjectMixin";

    @Test
    void refmapExactWildcardKeyCarriesTheRepresentativeMember(@TempDir Path directory) throws IOException {
        Path jar = jar(directory, """
                {
                  "mappings": {
                    "com/example/mixin/WildcardInjectMixin": {
                      "tick*": "Lnet/minecraft/class_310;method_1504()V"
                    }
                  }
                }
                """);

        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar));

        List<dev.unimute.ir.UmIr.InjectionTarget> targets =
                converted.ir().mixins().get(0).mixins().get(0).injectionTargets();
        assertEquals(1, targets.size(), "原样键命中的通配选择器必须承载，不许整条跳过");
        assertEquals("method_1504()V", targets.get(0).member(),
                "refmap 的代表落点就是运行期事实（上游 remap 先于量词解析）：照表承载");
        assertTrue(
                converted.gaps().stream()
                        .noneMatch(gap -> gap.declaration().startsWith("mixinSelector.wildcard")),
                "原样键命中不再是通配缺口：" + converted.gaps());
    }

    @Test
    void wildcardSelectorWithoutRefmapEntryStaysCarriedForPreflightExpansion(@TempDir Path directory)
            throws IOException {
        // refmap 是空表：上游 remap 查不到 → 选择器保持原文（量词活着），
        // 预检的通配展开按前缀对目标类自己声明的方法逐落点展开。
        Path jar = jar(directory, """
                {
                  "mappings": {}
                }
                """);

        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class, new FabricConverter().convert(jar));

        List<dev.unimute.ir.UmIr.InjectionTarget> targets =
                converted.ir().mixins().get(0).mixins().get(0).injectionTargets();
        assertEquals(1, targets.size(), "量词选择器必须交到预检，不许在转换期丢掉");
        assertEquals("tick*", targets.get(0).member(), "没有映射时选择器原文保持不动");
        assertTrue(
                converted.gaps().stream()
                        .noneMatch(gap -> gap.declaration().startsWith("mixinSelector.wildcard")),
                "量词是合法语法且预检已实现展开，不再是缺口：" + converted.gaps());
    }

    private static Path jar(Path directory, String refmap) throws IOException {
        return FabricFixtures.mod("wild.jar", """
                {
                  "schemaVersion": 1,
                  "id": "examplemod",
                  "version": "1.0.0",
                  "mixins": ["%s"]
                }
                """.formatted(CONFIG))
                .json(CONFIG, """
                        {
                          "package": "com.example.mixin",
                          "mixins": ["WildcardInjectMixin"],
                          "refmap": "%s"
                        }
                        """.formatted(REFMAP))
                .json(REFMAP, refmap)
                .classEntry(MIXIN_CLASS)
                .write(directory);
    }
}
