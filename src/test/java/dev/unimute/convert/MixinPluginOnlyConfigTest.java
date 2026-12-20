package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * {@code "package": ""} 的 <b>plugin-only</b> Mixin 配置：合法形态，不许按「缺必填字段」判死。
 *
 * <p>真实来源：MixinExtras 的每一份发行件都带一份 {@code mixinextras.init.mixins.json}，内容只有
 * {@code minVersion} 与 {@code plugin}，包名留空。上游 Mixin 照常接受它；我们此前一律判
 * {@code MIXIN_CONFIG_MISSING_FIELD}，于是 create-fabric-6.0.8.1 里 6 个内嵌层被整层放弃，
 * 连带 {@code mixinextras} 与 {@code com_github_llamalad7_mixinextras} 两个 id 从清单里消失。
 *
 * <p>两条用例必须成对——放行的方向证明不误杀，拒绝的方向证明我们没有顺手把「写了 mixin 列表却没有包名」
 * 也放过（那种配置的相对类名没有包名可解析，是制品自己的形态错误）。
 */
class MixinPluginOnlyConfigTest {

    @Test
    void pluginOnlyConfigWithEmptyPackageStillLoadsTheMod(@TempDir Path directory) throws IOException {
        Path jar = mod(directory, """
                {"minVersion":"0.8","plugin":"com.example.Plugin","package":""}
                """);

        NestedModules.Result.Collected collected = assertInstanceOf(
                NestedModules.Result.Collected.class,
                NestedModules.collect(jar),
                () -> "plugin-only 配置是上游合法形态，不许把整件制品判死");

        assertEquals(1, collected.entries().size(), () -> "模组照常进清单：" + collected.entries());
        assertEquals("plugin-only-mod", collected.entries().get(0).modId());
    }

    @Test
    void emptyPackageWithAMixinListStillRefuses(@TempDir Path directory) throws IOException {
        Path jar = mod(directory, """
                {"package":"","mixins":["ExampleMixin"]}
                """);

        NestedModules.Result.Refused refused = assertInstanceOf(
                NestedModules.Result.Refused.class,
                NestedModules.collect(jar),
                () -> "写了 mixin 列表却没有包名：相对类名无从解析，仍是制品缺陷");

        assertEquals(Refusals.MIXIN_CONFIG_MISSING_FIELD, refused.refusal().code());
        assertTrue(refused.refusal().detail().contains("package"), () -> refused.refusal().detail());
    }

    private static Path mod(Path directory, String mixinConfig) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                ("""
                {"schemaVersion":1,"id":"plugin-only-mod","version":"1.0.0","name":"plugin-only",
                 "entrypoints":{"main":["com.example.PluginOnlyMod"]},
                 "mixins":["plugin-only.mixins.json"]}
                """).getBytes(StandardCharsets.UTF_8));
        entries.put("plugin-only.mixins.json", mixinConfig.getBytes(StandardCharsets.UTF_8));
        entries.put("com/example/PluginOnlyMod.class", plain("com/example/PluginOnlyMod"));
        entries.put("com/example/ExampleMixin.class", plain("com/example/ExampleMixin"));
        return ModJarBuilder.write(Files.createDirectories(directory.resolve("mod")), "plugin-only.jar", entries);
    }

    private static byte[] plain(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
