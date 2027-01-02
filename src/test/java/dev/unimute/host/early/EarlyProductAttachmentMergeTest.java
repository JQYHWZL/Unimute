package dev.unimute.host.early;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.testsupport.PluginJarFixture;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 同一制品里的多个模组（jar-in-jar）各自把注入产物交给共用的早期加载器，产物必须<b>并集</b>。
 *
 * <p>真机形态（create-fabric 外层模组 + 嵌套 registrate-fabric）：外层先交 14 格，嵌套模组的
 * {@code BlockEntityRenderersAccessor} 那一格被「先到先得」丢掉，于是它在早期加载器里按 jar 原字节
 * 定义（{@code throw new RuntimeException("Mixin not applied!")} 桩），注入层 APPLIED、宿主桥也生成了，
 * 运行期却仍走桩。
 */
class EarlyProductAttachmentMergeTest {

    @Test
    void productsFromLaterAttachmentsAreMergedNotDropped(@TempDir Path directory) throws Exception {
        Path jar = PluginJarFixture.writePluginJar(directory.resolve("early-products.jar"), List.of());
        try (MixinPluginHost host = MixinPluginHost.open(jar, "early-products.jar",
                PluginJarFixture.PLUGIN_CLASS)) {
            assertTrue(host.available(), "插件必须建得起来: " + host.failureDetail());

            MixinPluginHost.attachInjectionProducts(jar, Map.of("outer/First", new byte[] {1}));
            MixinPluginHost.attachInjectionProducts(jar, Map.of("nested/Second", new byte[] {2}));

            assertArrayEquals(new byte[] {1}, MixinPluginHost.injectionProduct(jar, "outer/First"),
                    "先交的那一份产物必须还在");
            assertArrayEquals(new byte[] {2}, MixinPluginHost.injectionProduct(jar, "nested/Second"),
                    "后交的嵌套模组产物必须并进来，不能因为先到先得被丢掉");
        }
    }
}
