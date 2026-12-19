package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 产物里 {@code net/fabricmc/fabric/**} 的类数必须是 <b>0</b>。
 *
 * <p><b>为什么这条用例存在</b>：2026-12-13 的裁决（fabric-api 是独立模组，我们不垫它的类）只被
 * {@link RetiredFabricApiEventShimsTest} 钉住了 36 个事件类，剩下 110 个同名类在产物里活到 2026-12-19：
 * 我们的 dist jar 里 {@code net/fabricmc/fabric/**} 有 137 个类，其中 136 个与 fabric-api 的同名。
 * 同一个 FQN 两份定义比缺类更坏——模组可能链到我们的桩，而 {@code instanceof} 与私有字段布局按我们的来，
 * 最后症状都指向模组。名单式门禁只能证明「名单里那些名字不在」，证明不了「这一族没有长回来」；
 * 所以这里钉的是<b>整族</b>。
 *
 * <p>判据用类加载器资源而不是「源码里删了」：删了源码但旧 class 还在产物里，是最典型的假绿。
 * 同时保留一条反方向断言（我们仍然提供的 fabric-loader 面必须取得到），否则「全删干净」也会让第一条绿。
 */
class FabricApiShimsRetiredGateTest {

    /** 这一族里随便挑两个：一个 API 面、一个 impl 面。都取不到才算干净。 */
    private static final List<String> MUST_BE_ABSENT = List.of(
            "net/fabricmc/fabric/api/renderer/v1/RendererAccess",
            "net/fabricmc/fabric/api/biome/v1/BiomeSelectors",
            "net/fabricmc/fabric/impl/lookup/block/BlockApiLookupImpl");

    @Test
    void theWholeFabricApiFamilyIsGoneFromOurBuildOutput() {
        ClassLoader loader = getClass().getClassLoader();
        for (String name : MUST_BE_ABSENT) {
            assertNull(loader.getResource(name + ".class"),
                    "Fabric API 由 fabric-api 那个模组提供，我们的产物里不许再有这一族：" + name);
        }
        // 反方向：这一条不许因为「整个 classpath 都是空的」而绿。
        assertNotNull(loader.getResource("net/fabricmc/api/ModInitializer.class"),
                "撤的是 Fabric API 那一栏；fabric-loader 面仍由我们作答，ModInitializer 必须还在");
        assertNotNull(loader.getResource("dev/unimute/host/FabricApiShimsRetiredGateTest.class"),
                "用例自己的 class 必须在 classpath 上，否则上面两条「取不到」只是没取到东西（判据失效）");
    }

    /**
     * 源码树里也不许再有这一族，而且迁移清单必须与存档目录逐条对得上（搬漏一个文件就不算完成）。
     *
     * <p>工作目录是工程根（`./gradlew test` 的 cwd）：取不到工程根时这条用例**不许安静通过**，
     * 用 {@link java.nio.file.NoSuchFileException} 直接失败——「查不到」与「不存在」必须分得开。
     */
    @Test
    void theSourcesAreRetiredWithAManifestThatMatchesTheArchive() throws IOException {
        Path projectRoot = Path.of("").toAbsolutePath();
        assertTrue(Files.exists(projectRoot.resolve("build.gradle")),
                "这条用例按工程根定位源码与存档目录，当前 cwd 不是工程根：" + projectRoot);
        assertTrue(Files.notExists(projectRoot.resolve("src/main/java/net/fabricmc/fabric")),
                "这一族的源码必须已经移出产品编译面（迁移到 retired/fabric-api-shims/，不是删除）");

        Path archive = projectRoot.resolve("retired/fabric-api-shims");
        Path manifest = archive.resolve("MANIFEST.csv");
        List<String> lines = Files.readAllLines(manifest, StandardCharsets.UTF_8);
        assertEquals(111, lines.size(), "清单一行表头 + 110 个文件；少一行说明搬迁漏了，多一行说明存档里有未登记的文件");
        long sources = 0;
        try (var walk = Files.walk(archive)) {
            sources = walk.filter(path -> path.toString().endsWith(".java")).count();
        }
        assertEquals(112, sources, "存档里 110 个 Fabric API 垫片 + 2 个实现体（RendererAccessSupport / IndigoCapabilities）");
        for (String line : lines.subList(1, lines.size())) {
            String path = line.split(",")[0];
            assertTrue(Files.exists(archive.resolve(path)), "清单登记的文件不在存档里：" + path);
        }
    }
}
