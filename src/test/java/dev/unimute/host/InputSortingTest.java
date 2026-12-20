package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code mods/} 的防呆分拣：认得出不是模组的，搬到它该去的目录；认不出的，原样留着并记一行事实；
 * 恶意/畸形输入带码拒绝。
 *
 * <h2>这一族钉住的三件事</h2>
 *
 * <ol>
 *   <li><b>不许把「不是模组」判成「模组坏了」</b>：纯资源包放错目录时，判决面里不许出现
 *       {@code MOD_METADATA_MISSING}，唯一变量是它的类型（这条是用户点名的用例）；</li>
 *   <li><b>不声称加载了</b>：搬到 {@code shaderpacks/} 的光影包，那一行必须明说要 Iris/OptiFine 才读得到；</li>
 *   <li><b>不替玩家做决定</b>：数据包只搬到目录并登记，不改优先级、不替玩家打开。</li>
 * </ol>
 */
class InputSortingTest {

    @Test
    void pureResourcePackInModsIsMovedAndNeverJudgedAsAModDefect(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        Path pack = mods.resolve("faithful.jar");
        writeJar(pack, List.of(
                new Entry("pack.mcmeta", "{}".getBytes(StandardCharsets.UTF_8)),
                new Entry("assets/minecraft/textures/block/stone.png", new byte[] {1, 2, 3})));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertTrue(sorted.modJars().isEmpty(), "它不是模组，不许留在模组列表里：" + sorted.modJars());
        assertTrue(Files.exists(instance.resolve("resourcepacks/faithful.jar")), "必须真的搬到 resourcepacks/");
        assertFalse(Files.exists(pack), "搬完原位不该还在");
        String everything = String.join("\n", InputSorting.summaryLines(sorted));
        assertTrue(everything.contains("kind=RESOURCE_PACK"), everything);
        assertTrue(everything.contains(dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code()),
                everything);
        assertFalse(everything.contains("MOD_METADATA_MISSING"),
                "判型之后不许再出现「模组缺陷」这个主语：" + everything);
        assertTrue(everything.contains("本加载器不加载它"), everything);
    }

    @Test
    void playerManagedDataPackIsOnlyRegisteredNotApplied(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        Path pack = mods.resolve("recipes.jar");
        writeJar(pack, List.of(
                new Entry("pack.mcmeta", "{}".getBytes(StandardCharsets.UTF_8)),
                new Entry("data/demo/recipes/x.json", new byte[] {1})));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertTrue(Files.exists(instance.resolve("datapacks/recipes.jar")));
        String everything = String.join("\n", InputSorting.summaryLines(sorted));
        assertTrue(everything.contains("kind=DATA_PACK"), everything);
        assertTrue(everything.contains("不自动应用"), "只登记、不应用，必须写清楚：" + everything);
        assertFalse(Files.exists(instance.resolve("resourcepacks")), "数据包不该顺手建出资源包目录");
    }

    @Test
    void shaderPackIsMovedAndSaysWhoReadsIt(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        writeJar(mods.resolve("bsl.jar"), List.of(
                new Entry("shaders/shaders.properties", new byte[] {1}),
                new Entry("shaders/final.fsh", new byte[] {1})));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertTrue(Files.exists(instance.resolve("shaderpacks/bsl.jar")));
        String everything = String.join("\n", InputSorting.summaryLines(sorted));
        assertTrue(everything.contains("Iris"), "必须说清谁读得到它：" + everything);
        assertTrue(everything.contains("本加载器不加载光影"), everything);
    }

    @Test
    void compositeExportsEveryNestedPackWithItsOwnOutcome(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        writeJar(mods.resolve("bundle.jar"), List.of(
                new Entry("packs/res.zip", zipOf(List.of("pack.mcmeta"),
                        List.of("assets/demo/x.png"))),
                new Entry("packs/data.zip", zipOf(List.of("pack.mcmeta"),
                        List.of("data/demo/x.json"))),
                new Entry("packs/shaders.zip", zipOf(List.of("shaders/shaders.properties"),
                        List.of("shaders/final.fsh")))));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertTrue(Files.exists(instance.resolve("resourcepacks/res.zip")), "资源包要落地");
        assertTrue(Files.exists(instance.resolve("datapacks/data.zip")), "数据包要落地");
        assertTrue(Files.exists(instance.resolve("shaderpacks/shaders.zip")), "光影包要落地");
        String everything = String.join("\n", InputSorting.summaryLines(sorted));
        long exported = everything.lines().filter(line -> line.contains("exported=")).count();
        assertEquals(3, exported, "三份嵌套包各一行结局：" + everything);
        assertTrue(everything.contains("inner=RESOURCE_PACK"), everything);
        assertTrue(everything.contains("inner=DATA_PACK"), everything);
        assertTrue(everything.contains("inner=SHADER_PACK"), everything);
        assertTrue(sorted.modJars().isEmpty(), "复合包不是模组");
    }

    @Test
    void zipBombIsRefusedWithItsCodeAndWritesNothing(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        writeJar(mods.resolve("bomb.jar"), List.of(
                new Entry("packs/big.zip", zipOf(List.of("pack.mcmeta"), List.of("assets/x.bin")))));
        // 把「内层声明的解压总量」压到 16 字节：内层一有真实条目就越限，不必造几百 MB 的样本。
        InputSorting.Limits tiny = new InputSorting.Limits(1024 * 1024, 16, 200, 2);

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods), tiny);

        String refusals = String.join("\n", sorted.refusals());
        assertTrue(refusals.contains("ARTIFACT_ARCHIVE_LIMIT_EXCEEDED"), refusals);
        assertFalse(Files.exists(instance.resolve("resourcepacks")), "被拒的样本一个字节都不许落地");
    }

    @Test
    void pathTraversalIsRefusedWithItsCodeAndEscapesNothing(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        writeJar(mods.resolve("evil.jar"), List.of(
                new Entry("../escape.zip", zipOf(List.of("pack.mcmeta"), List.of("assets/x.png")))));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        String refusals = String.join("\n", sorted.refusals());
        assertTrue(refusals.contains("MOD_ARCHIVE_PATH_TRAVERSAL"), refusals);
        assertFalse(Files.exists(instance.resolve("escape.zip")), "不许写到目标目录之外");
        assertFalse(Files.exists(instance.getParent().resolve("escape.zip")), "也不许写到实例根之外");
    }

    @Test
    void unrecognisedInputStaysPutWithItsCode(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        Path curious = mods.resolve("notes.jar");
        writeJar(curious, List.of(new Entry("readme.txt", "hello".getBytes(StandardCharsets.UTF_8))));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertTrue(Files.exists(curious), "认不出的不许搬、不许删");
        String everything = String.join("\n", InputSorting.summaryLines(sorted));
        assertTrue(everything.contains("kind=UNKNOWN"), everything);
        assertTrue(everything.contains("原样留在 mods/"), everything);
    }

    @Test
    void modsThatAreModsAreKeptUntouched(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        Path mod = mods.resolve("real.jar");
        writeJar(mod, List.of(new Entry("fabric.mod.json", "{}".getBytes(StandardCharsets.UTF_8))));

        InputSorting.Sorted sorted = InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertEquals(List.of(mod), sorted.modJars());
        assertTrue(Files.exists(mod), "模组原地不动");
        assertTrue(InputSorting.summaryLines(sorted).isEmpty(), "模组不产生分拣行：" + sorted.lines());
    }

    @Test
    void aThousandPacksInOneFolderWouldNotClobberThePlayersOwnFile(@TempDir Path instance) throws IOException {
        Path mods = Files.createDirectories(instance.resolve("mods"));
        Path playerOwn = Files.createDirectories(instance.resolve("resourcepacks")).resolve("faithful.jar");
        Files.writeString(playerOwn, "player's own");
        writeJar(mods.resolve("faithful.jar"), List.of(
                new Entry("pack.mcmeta", "{}".getBytes(StandardCharsets.UTF_8)),
                new Entry("assets/demo/x.png", new byte[] {1})));

        InputSorting.sort(instance, InputSorting.candidatesIn(mods));

        assertEquals("player's own", Files.readString(playerOwn), "玩家自己的文件不许被覆盖");
        assertTrue(Files.exists(instance.resolve("resourcepacks/faithful-2.jar")), "重名时新来的加后缀");
    }

    private record Entry(String name, byte[] bytes) {}

    private static byte[] zipOf(List<String> headers, List<String> payloads) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : headers) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("{}".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            for (String name : payloads) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("0123456789abcdef".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static void writeJar(Path jar, List<Entry> entries) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Entry entry : entries) {
                zip.putNextEntry(new ZipEntry(entry.name()));
                zip.write(entry.bytes());
                zip.closeEntry();
            }
        }
    }
}
