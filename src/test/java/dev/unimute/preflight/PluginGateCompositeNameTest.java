package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.unimute.inject.PluginMixinGate;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.PluginJarFixture;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 复合制品名（{@code outer.jar!/META-INF/jars/inner.jar}）下，计划期与装配期必须用同一份「插件在哪个 jar」的收敛规则。
 *
 * <p><b>这条用例在证什么</b>（审④ R4-A2）：装配期（{@code host/InjectionWiring}）走
 * {@code ArtifactSources.outerPath} 把复合名收敛到顶层 jar；计划期（{@code inject/PluginMixinGate}）
 * 原来直接 {@code Map.get(复合名)}——每一种合法 JiJ 的复合名都查不到路径，于是计划期判「插件无从打开」、
 * 装配期却打开了同一个插件，两边答案分叉。原有的对齐用例用常量名 {@code probemod.jar}，永远覆盖不到复合名。
 */
class PluginGateCompositeNameTest {

    private static final String OUTER = "outer.jar";
    private static final String COMPOSITE = OUTER + "!/META-INF/jars/inner.jar";
    private static final String MIXIN = "com.example.mixin.ProbeMixin";
    private static final String CONFIG = "probe.mixins.json";

    @Test
    void aCompositeArtifactNameResolvesThePluginFromTheOuterJar(@TempDir Path dir) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("com/example/plugin/ProbePlugin.class", PluginJarFixture.pluginClass(List.of()));
        entries.put("META-INF/jars/inner.jar", emptyJarBytes());
        Path outer = PluginJarFixture.writeJar(dir.resolve(OUTER), entries);

        PluginMixinGate.Verdicts verdicts = PluginMixinGate.evaluate(List.of(mod()), Map.of(OUTER, outer), false);
        PluginMixinGate.Decision decision = verdicts
                .of(MIXIN)
                .orElseThrow(() -> new AssertionError("复合名下也要给出插件答案：" + verdicts.evidenceLines()));

        assertEquals(
                PluginMixinGate.State.ALLOWED,
                decision.state(),
                "复合名 outer.jar!/… 的制品，插件在顶层 jar 里：计划期必须与装配期一样按 outerPath 找到它，"
                        + "不能因为直接 get 复合名拿不到路径就判成 UNDECIDABLE：" + decision.evidenceLine());
    }

    private static UmIr.Mod mod() {
        UmIr.MixinClass mixin = new UmIr.MixinClass(
                MIXIN,
                "com/example/mixin/ProbeMixin.class",
                List.of(IrFixtures.target(
                        "net.example.HostWidget", "marker()Ljava/lang/String;", UmIr.InjectionStrategy.INJECT)),
                new UmIr.Origin("FABRIC", CONFIG, "/mixins/0"));
        UmIr.MixinConfig config = new UmIr.MixinConfig(
                CONFIG,
                CONFIG,
                "com.example.mixin",
                true,
                UmIr.MixinConfig.DEFAULT_REQUIRED_COUNT,
                List.of("mixinConfig.plugin (=" + PluginJarFixture.PLUGIN_CLASS + ") (" + CONFIG + ")"),
                List.of(mixin),
                new UmIr.Origin("FABRIC", CONFIG, "/mixins/0"),
                UmIr.MixinConfig.DEFAULT_PRIORITY,
                UmIr.MixinConfig.DEFAULT_PRIORITY,
                PluginJarFixture.PLUGIN_CLASS);
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(COMPOSITE, "0".repeat(63) + "9", 2048L),
                new UmIr.Identity("probemod", "1.0.0", "probemod"),
                List.of(),
                List.of(config),
                List.of(),
                List.of());
    }

    private static byte[] emptyJarBytes() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }
}
