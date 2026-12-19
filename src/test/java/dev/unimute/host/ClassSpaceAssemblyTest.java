package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 装载侧装配：七来源各带坐标与指纹，垫片按前缀切开，嵌套层单列。
 *
 * <h2>每条判据在防什么</h2>
 *
 * <p>①**坐标与指纹**：只有坐标时「同一个制品两次跑出两份清单」无法排除；指纹缺失的快照不能自证，
 * 读报告的人没法复算。②**垫片按前缀切**：`net/minecraftforge/**` 之类由我们提供，缺了是我们的债，
 * 混进「模组欠的东西」会把债推给模组。③**嵌套层单列**：`fabric-api` 一个制品 53 个嵌套模块，
 * 没展开是覆盖面问题，不是缺件——混进缺类会让人去补件。
 */
class ClassSpaceAssemblyTest {

    @Test
    void everySourceCarriesACoordAndADigest(@TempDir Path directory) throws IOException {
        Path gameJar = jarWith(directory.resolve("client.jar"), "net/minecraft/class_310.class");
        Path library = jarWith(directory.resolve("guava.jar"), "com/google/common/collect/ImmutableList.class");

        ClassReferenceSweep.Snapshot snapshot = ClassSpaceAssembly.snapshot(
                gameJar, List.of(library),
                Map.of("dev/unimute/host/HostLauncher", new byte[] {1},
                        "net/minecraftforge/common/ForgeHooks", new byte[] {2}),
                List.of(), Map.of());

        // 四条来源：platform（client.jar）、library（guava.jar）、shim（垫片前缀那一族）、host-injected。
        // 垫片单列是产品注释 ClassSpaceAssembly 写定的，同一条用例后面几条断言也要求 shim 来源存在——
        // 数字必须与它们一致，否则这条断言与本用例自身矛盾。
        assertEquals(4, snapshot.size(), "四个来源各一条（platform/library/shim/host-injected）: "
                + snapshot.fingerprint());
        assertTrue(snapshot.fingerprint().contains("host-jar:"), "platform 来源要带坐标: " + snapshot.fingerprint());
        assertTrue(snapshot.fingerprint().contains("library:guava.jar"), "库来源要逐件带坐标: " + snapshot.fingerprint());
        assertTrue(snapshot.fingerprint().contains("shim:upstream-prefixes"),
                "垫片来源要单列（它们的缺失是我们自己的债）: " + snapshot.fingerprint());
        assertTrue(snapshot.presencesOf("net/minecraftforge/common/ForgeHooks").stream()
                        .anyMatch(presence -> presence.source() == ClassReferenceSweep.Source.SHIM),
                "上游包名前缀的类必须归到 shim 这一档");
        assertTrue(snapshot.presencesOf("dev/unimute/host/HostLauncher").stream()
                        .anyMatch(presence -> presence.source() == ClassReferenceSweep.Source.HOST_OR_INJECTED),
                "其余被服务的类归到 host-injected 这一档");
    }

    @Test
    void differentContentGivesADifferentFingerprint(@TempDir Path directory) throws IOException {
        Path first = jarWith(directory.resolve("a.jar"), "com/example/A.class");
        Path second = jarWith(directory.resolve("b.jar"), "com/example/A.class", "com/example/B.class");

        String firstPrint = ClassSpaceAssembly.snapshot(first, List.of(), Map.of(), List.of(), Map.of()).fingerprint();
        String secondPrint = ClassSpaceAssembly.snapshot(second, List.of(), Map.of(), List.of(), Map.of()).fingerprint();

        assertNotEquals(firstPrint, secondPrint,
                "内容不同必须指纹不同——否则「同一份输入两份清单」这类问题永远查不出来");
    }

    @Test
    void nestedLayersAreRegisteredAsTheirOwnSource(@TempDir Path directory) throws IOException {
        Path gameJar = jarWith(directory.resolve("client.jar"), "net/minecraft/class_310.class");

        ClassReferenceSweep.Snapshot snapshot = ClassSpaceAssembly.snapshot(gameJar, List.of(), Map.of(), List.of(),
                Map.of("com/example/Inner", "inner.jar"));

        assertTrue(snapshot.presencesOf("com/example/Inner").stream()
                        .anyMatch(presence -> presence.source() == ClassReferenceSweep.Source.NESTED),
                "嵌套层里的类归 NESTED 一档（不是缺件，是覆盖面）: " + snapshot.fingerprint());
        assertTrue(snapshot.fingerprint().contains("nested:inner.jar"), "嵌套层要带坐标: " + snapshot.fingerprint());
    }

    private static Path jarWith(Path jar, String... classEntries) throws IOException {
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String entry : classEntries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[] {7, 7, 7});
                zip.closeEntry();
            }
        }
        return jar;
    }
}
