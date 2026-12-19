package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LedgerCodes;
import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 带 {@code MixinConfigPlugin} 的配置：里面的 mixin 应不应用由插件的
 * {@code shouldApplyMixin} / {@code shouldApplyEnvironment} 在 {@code onLoad} 里决定，**我们不执行插件**，
 * 所以静态判不了。它的注入计划只能是 {@code UNKNOWN(reason=plugin-gated)}：
 *
 * <ul>
 *   <li>记 {@code APPLIED} 是「静态判不了却当成做了」；</li>
 *   <li>记 {@code GAP} 是「静态判不了却当成没做」；</li>
 *   <li>两种都是编造，所以单列一档，并在启动摘要里点名是哪些模组。</li>
 * </ul>
 *
 * <p>三条判据，缺一条这个结论就是单向的：
 *
 * <ul>
 *   <li>带 plugin 的配置 ⇒ 出现 {@code UNKNOWN reason=plugin-gated} 且摘要行点名模组；</li>
 *   <li>不带 plugin 的同等配置 ⇒ **不出现**（反例：不许把普通配置也记成视野债）；</li>
 *   <li>带 plugin 不改变判决（同样解析结果下，拒/收与不带 plugin 时一致）。</li>
 * </ul>
 */
class PluginGatedMixinUnknownTest {

    private static final String CONFIG = "examplemod.mixins.json";
    private static final String MIXIN_CLASS = "com.example.mixin.ExampleMixin";
    private static final String MIXIN_ENTRY = "com/example/mixin/ExampleMixin.class";
    private static final String TARGET_CLASS = "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer";
    private static final String TARGET_MEMBER = "render()V";
    private static final String PLUGIN_CLASS = "com.example.mixin.ExampleMixinPlugin";

    /** 转换器留下的那条事实：{@code mixinConfig.plugin (=类名) (条目)}。 */
    private static final String PLUGIN_KEY = "mixinConfig.plugin (=" + PLUGIN_CLASS + ") (" + CONFIG + ")";

    @Test
    void aPluginGatedConfigIsRecordedAsUnknownWithItsModNamed() {
        MixinPreflight.Result result = new MixinPreflight().check(List.of(mod(PLUGIN_KEY)), resolvedRegistry());

        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, result, "插件闸门不改变判决：目标解析得到就该收");

        assertEquals(
                1,
                accepted.plan().pluginGated().size(),
                "带 plugin 的配置必须被记下来：0 会让「判据没生效」看起来像「本来就没有」");

        List<String> entries = accepted.plan().pluginGatedUnknownEntries();
        assertEquals(1, entries.size(), "每条插件闸门的配置一行台账: " + entries);
        String entry = entries.get(0);
        assertTrue(
                entry.startsWith("UNKNOWN code=" + LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN
                        + " reason=plugin-gated"),
                "台账那一档必须是 UNKNOWN(code+reason=plugin-gated)，不是 APPLIED/GAP: " + entry);
        assertTrue(entry.contains("mod=examplemod"), "台账要点名模组: " + entry);
        assertTrue(entry.contains("config=" + CONFIG), "台账要能回到源配置: " + entry);
        assertTrue(entry.contains("plugin=" + PLUGIN_CLASS), "台账要点名插件类: " + entry);

        String line = accepted.plan().pluginGatedUnknownLine();
        assertTrue(line.startsWith("mixin.unknown.plugin-gated=1"), "摘要行要能数出来: " + line);
        assertTrue(line.contains("mods=[examplemod]"), "摘要行要点名模组: " + line);
        assertTrue(line.contains("静态检查覆盖不到"), "摘要行要说人话：这是我们的视野债: " + line);
        assertTrue(
                line.contains("code=" + LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN),
                "摘要行必须带码，否则报表按码聚合时这一档会消失在「其它」里: " + line);
        assertTrue(
                entry.contains("code=" + LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN),
                "台账行必须带码: " + entry);
        assertEquals(
                "该 mixin 的应用由配置 plugin 在运行期决定，静态判不了：记加载器没看清，不记成做了、也不记成没做",
                LedgerCodes.describe(LedgerCodes.MIXIN_PLUGIN_GATED_UNKNOWN).orElseThrow(),
                "码必须已在台账码族登记（登记一个码就要有产出点，反之亦然）");
    }

    @Test
    void aConfigWithoutPluginIsNotRecordedAtAll() {
        MixinPreflight.Result result = new MixinPreflight().check(List.of(mod(null)), resolvedRegistry());

        MixinPreflight.Result.Accepted accepted =
                assertInstanceOf(MixinPreflight.Result.Accepted.class, result, "普通配置照常收");

        assertTrue(accepted.plan().pluginGated().isEmpty(), "没有 plugin 的配置不许记成视野债");
        String line = accepted.plan().pluginGatedUnknownLine();
        assertTrue(line.startsWith("mixin.unknown.plugin-gated=0"), "反例方向：这一行仍要印，但数是 0: " + line);
        assertTrue(line.contains("reason="), "N=0 必须写清为什么是 0: " + line);
    }

    @Test
    void aPluginGatedConfigDoesNotChangeTheVerdict() {
        MixinPreflight.Result gated = new MixinPreflight().check(List.of(mod(PLUGIN_KEY)), absentClassRegistry());
        MixinPreflight.Result plain = new MixinPreflight().check(List.of(mod(null)), absentClassRegistry());

        MixinPreflight.Result.Refused gatedRefused = assertInstanceOf(
                MixinPreflight.Result.Refused.class,
                gated,
                "插件闸门不是「目标可以不在」的通行证：那条判据是 @Pseudo / 条件适用，不是 plugin");
        MixinPreflight.Result.Refused plainRefused =
                assertInstanceOf(MixinPreflight.Result.Refused.class, plain, "没有 plugin 时同样拒");

        assertEquals(
                plainRefused.refusals().get(0).code(),
                gatedRefused.refusals().get(0).code(),
                "加不加 plugin，判决码必须一致——这一档只加记录，不改判据");
    }

    private static UmIr.Mod mod(String pluginKeyOrNull) {
        UmIr.MixinClass mixin = new UmIr.MixinClass(
                MIXIN_CLASS,
                MIXIN_ENTRY,
                List.of(IrFixtures.target(TARGET_CLASS, TARGET_MEMBER, UmIr.InjectionStrategy.INJECT)),
                new UmIr.Origin("FABRIC", CONFIG, "/mixins/0"));
        List<String> ignoredKeys = pluginKeyOrNull == null ? List.of() : List.of(pluginKeyOrNull);
        UmIr.MixinConfig config = new UmIr.MixinConfig(
                CONFIG,
                CONFIG,
                "com.example.mixin",
                true,
                ignoredKeys,
                List.of(mixin),
                new UmIr.Origin("FABRIC", CONFIG, "/mixins/0"));
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact("examplemod.jar", "0".repeat(64), 128L),
                new UmIr.Identity("examplemod", "1.0.0", null),
                List.of(),
                List.of(config),
                List.of(),
                List.of());
    }

    private static InjectionTargetRegistry resolvedRegistry() {
        return registryReturning(null);
    }

    private static InjectionTargetRegistry absentClassRegistry() {
        return registryReturning(dev.unimute.failure.CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code());
    }

    private static InjectionTargetRegistry registryReturning(String code) {
        return new InjectionTargetRegistry() {
            @Override
            public UmIr.Side hostSide() {
                return UmIr.Side.BOTH;
            }

            @Override
            public Resolution resolve(String targetClass, String member) {
                if (code == null) {
                    return new Resolution.Resolved(targetClass, member, "夹具注册表：目标可解析");
                }
                return new Resolution.Unresolved(Refusals.capabilityGap(
                        "mixin-preflight",
                        "夹具注册表：按指定码回答目标不可解析",
                        "CLS-005",
                        code,
                        targetClass + "#" + member,
                        "夹具注册表按 " + code + " 回答 " + targetClass + "#" + member));
            }
        };
    }
}
