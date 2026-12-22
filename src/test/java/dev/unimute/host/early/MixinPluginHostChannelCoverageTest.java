package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.PluginJarFixture;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 插件用到了我们「只问了两个问题」之外、尚未接线的通道时，必须留一句覆盖说明。
 *
 * <p><b>这条用例在证什么</b>（审④ R4-A4）：{@code getMixins()} 是上游「插件追加 mixin 类」的通道——
 * 不调它，那批追加类整条消失，而日志里干干净净，读者分不清「插件没追加」与「我们没问」。
 * 修法把这条通道问出来、写成一句覆盖说明（由装配层记成带码缺口），这里钉住两档：用到就报、没用到不臆造。
 */
class MixinPluginHostChannelCoverageTest {

    @Test
    void aPluginThatAppendsMixinsViaGetMixinsIsReported(@TempDir Path dir) throws Exception {
        Path jar = PluginJarFixture.writePluginJar(
                dir.resolve("plugin.jar"), List.of("com.example.mixin.Extra"));
        MixinPluginHost host = MixinPluginHost.open(jar, "plugin.jar", PluginJarFixture.PLUGIN_CLASS);
        try {
            assertTrue(host.available(), "插件类应能从这个 jar 里加载：" + host.failureDetail());
            assertTrue(host.onLoad("cfg.mixins.json"), "onLoad 应成功");
            Optional<String> note = host.unsupportedChannelNote();
            assertTrue(note.isPresent(), "插件用 getMixins 追加了类，必须留一句覆盖说明，不许静默吞掉");
            assertTrue(note.get().contains("getMixins"), "说明里要点名是哪条通道消失了：" + note.get());
            assertTrue(note.get().contains("com.example.mixin.Extra"), "说明里要点名消失的追加类：" + note.get());
        } finally {
            host.close();
        }
    }

    @Test
    void aPluginThatUsesNoTruncatedChannelHasNoCoverageNote(@TempDir Path dir) throws Exception {
        Path jar = PluginJarFixture.writePluginJar(dir.resolve("plain.jar"), List.of());
        MixinPluginHost host = MixinPluginHost.open(jar, "plain.jar", PluginJarFixture.PLUGIN_CLASS);
        try {
            assertTrue(host.onLoad("cfg.mixins.json"));
            assertTrue(
                    host.unsupportedChannelNote().isEmpty(),
                    "没用到被裁掉的通道时不许凭空记缺口——那会把每次插件放行都变成一条假债");
        } finally {
            host.close();
        }
    }
}
