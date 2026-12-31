package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 生产类集合（{@code LoaderPipeline.Collector} 建的那份 {@link LoadClassSet}）必须下钻到
 * {@code SourceJar.MAX_NESTED_DEPTH}，与夹具路径 {@link LoadClassSet#ofJar} 同一口径。
 *
 * <p>真机后果（create-fabric + createaddition，run45-r8）：2026-12-20 那次「下钻到第 2 层」只修了
 * 夹具那条路，生产 Collector 仍只枚举第 1 层嵌套——第 2 层容器里的 18 个模组（porting_lib_fluids 在
 * {@code create-fabric.jar!/META-INF/jars/base-…jar!/META-INF/jars/porting_lib_fluids-…jar}、
 * mixinextras 在 Registrate!/data!/…）全部 {@code MOD_ARTIFACT_UNRESOLVED} 没建加载器。宿主随后把
 * porting_lib 的接口挂上原版 {@code class_3611}，引导期解析这个模组接口时 {@code HOST_CLASS_ABSENT}，
 * 整件以 {@code REGISTRY_NOT_BOOTSTRAPPED} 拒绝。
 */
class LoaderPipelineNestedDepthTest {

    @Test
    void productionClassSetReachesSecondLevelNestedContainers(@TempDir Path directory) throws IOException {
        // 第 2 层：真正被引用的类在这里（对应真机的 porting_lib_fluids）。
        Map<String, byte[]> inner = new LinkedHashMap<>();
        inner.put("deeplib/DeepLib.class", ModJarBuilder.classBytes("com.example.other.OtherMod"));
        Path innerJar = ModJarBuilder.write(directory.resolve("nest"), "inner.jar", inner);

        // 第 1 层：随包库（对应真机的 base-2.3.13，自带 fabric.mod.json 的嵌套模组）。
        Map<String, byte[]> middle = new LinkedHashMap<>();
        middle.put("fabric.mod.json", ("{"
                + "\"schemaVersion\":1,\"id\":\"middlelib\",\"version\":\"1.0.0\"}").getBytes("UTF-8"));
        middle.put("META-INF/jars/inner.jar", java.nio.file.Files.readAllBytes(innerJar));
        Path middleJar = ModJarBuilder.write(directory.resolve("nest"), "middle.jar", middle);

        // 顶层制品：fabric 模组，第 1 层嵌套在 META-INF/jars/ 下。
        Map<String, byte[]> outer = new LinkedHashMap<>();
        outer.put("fabric.mod.json", ("{"
                + "\"schemaVersion\":1,\"id\":\"outernest\",\"version\":\"1.0.0\"}").getBytes("UTF-8"));
        outer.put("META-INF/jars/middle.jar", java.nio.file.Files.readAllBytes(middleJar));
        Path outerJar = ModJarBuilder.write(directory.resolve("nest"), "outer.jar", outer);

        Path host = ModJarBuilder.write(directory.resolve("host"), "host.jar",
                Map.of("net/minecraft/client/MinecraftClient.class",
                        ModJarBuilder.classBytes("net.minecraft.client.MinecraftClient")));

        LoaderPipeline pipeline = new LoaderPipeline();
        LoaderPipeline.Verdict verdict = pipeline.load(
                List.of(outerJar), JarInjectionTargetRegistry.fromHostJar(host));
        LoaderPipeline.Verdict.Planned planned = assertInstanceOf(
                LoaderPipeline.Verdict.Planned.class, verdict,
                () -> "三层结构的制品不许被类集合口径拒绝: " + verdict);

        // 顶层、第 1 层、第 2 层三个容器都要在集合里；缺任何一层，那个模组的加载器就建不出来
        // （openModLoaders 只拿「自己那层」，集合里没有就是 ARTIFACT_UNRESOLVED）。
        List<String> containers = planned.classSet().containers();
        assertTrue(containers.stream().anyMatch(name -> name.equals("outer.jar")),
                "顶层容器必须在: " + containers);
        assertTrue(containers.stream().anyMatch(name -> name.contains("middle.jar") && name.contains("!/")),
                "第 1 层嵌套容器必须在: " + containers);
        assertTrue(containers.stream().anyMatch(name -> name.contains("inner.jar") && name.contains("middle.jar")),
                "第 2 层嵌套容器必须在——缺它就是真机 REGISTRY_NOT_BOOTSTRAPPED 的根因: " + containers);
        assertTrue(planned.classSet().find("deeplib/DeepLib").isPresent(),
                "第 2 层容器里的类必须可按名找到（宿主兜底 modClass() 靠 contains() 答话）");

        // 嵌套模组有自己的身份：合并后的 IR 里要有 middlelib，否则它的类没有定义者。
        List<String> modIds = planned.modIds();
        assertTrue(modIds.contains("outernest"), "顶层模组必须进计划: " + modIds);
        assertTrue(modIds.contains("middlelib"), "第 1 层嵌套模组必须进计划: " + modIds);
        assertEquals(2, modIds.size(), "同一批里不许出现计划外的模组: " + modIds);
    }
}
