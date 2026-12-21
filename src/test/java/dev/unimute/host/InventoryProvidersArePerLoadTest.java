package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「只当提供方」的那批制品必须是**这一次装载**的事实（审④ ⑭）。
 *
 * <p>缺陷原形：{@code LoaderPipeline.inventoryMods} 只增不减（{@code convert} 追加、依赖判定把它当第二实参），
 * 于是同一个 pipeline 跑第二次装载时，上一次的提供方还算数：一件声明了必需依赖的模组，
 * 在提供方并不在这一次装载集合里的时候，也被判成「有人提供」——**缺依赖被静默放行**，
 * 而报表上写的是干干净净地通过。
 *
 * <p>判据用「同一实例的两次装载」直接打：第一次只为提供方转换（{@code othermod}），第二次只判依赖它的那件，
 * 且这一次的提供方集合是空的。结论必须是「缺依赖被拒」，不是放行。
 */
class InventoryProvidersArePerLoadTest {

    @Test
    void aProviderFromAnEarlierLoadIsNotCountedAgain(@TempDir Path directory) throws IOException {
        Path host = ModJarBuilder.write(directory.resolve("host"), "host.jar", Map.of(
                "net/minecraft/client/MinecraftClient.class",
                ModJarBuilder.classBytes("net.minecraft.client.MinecraftClient")));
        Path provider = ModJarBuilder.otherMod(directory.resolve("providers"));
        Path requirer = modRequiringOtherMod(directory.resolve("mods"));

        LoaderPipeline pipeline = new LoaderPipeline();
        // 第一次：othermod 只当提供方（不判、不进分母）。
        pipeline.convert(List.of(), List.of(provider));
        // 第二次：同一个实例，提供方集合为空——上一次那一件**不许**还算数。
        LoaderPipeline.Verdict verdict =
                pipeline.load(List.of(requirer), JarInjectionTargetRegistry.fromHostJar(host));

        LoaderPipeline.Verdict.Refused refused = assertInstanceOf(LoaderPipeline.Verdict.Refused.class, verdict,
                "这一次没有任何制品提供 othermod，必需依赖缺失必须拒绝；放行就说明上一次的提供方还留在实例里: "
                        + verdict);
        assertTrue(refused.refusals().stream().anyMatch(r -> r.code().contains("DEPENDENCY")),
                "拒绝记录必须点名缺依赖，取到的码: "
                        + refused.refusals().stream().map(r -> r.code()).toList());
    }

    /** examplemod 的同一份字节，只把 {@code othermod} 加进必需依赖。 */
    private static Path modRequiringOtherMod(Path directory) throws IOException {
        Path template = ModJarBuilder.minimalFabricMod(directory);
        Map<String, byte[]> entries = entriesOf(template);
        String metadata = ModJarBuilder.MINIMAL_METADATA.replace(
                "\"fabricloader\": \">=0.15.0\"",
                // 用 Maven 区间写法（{@code [2.0,)}）：它已在求值器里实现，不会落到「区间解析不了」那条缺口上，
                // 于是这条用例判的是「提供方算不算数」，不是「版本区间我们实现没有」。
                "\"fabricloader\": \">=0.15.0\",\n    \"othermod\": \"[2.0,)\"");
        entries.put("fabric.mod.json", metadata.getBytes(StandardCharsets.UTF_8));
        return ModJarBuilder.write(directory, "examplemod-requires-othermod.jar", entries);
    }

    private static Map<String, byte[]> entriesOf(Path jar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                try (InputStream in = zip.getInputStream(entry)) {
                    entries.put(entry.getName(), in.readAllBytes());
                }
            }
        }
        return entries;
    }
}
