package dev.unimute.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 冻结面的划分只有三种状态，**不许有第四种**。
 *
 * <p>收窄之后，`src/test` 下的每个文件必须落在下列之一：
 *
 * <ol>
 *   <li>{@link ContractFreezer#HASH_FROZEN_TEST_FILES} 里 —— 按文件哈希冻（闸门断言、夹具、夹具二进制）；</li>
 *   <li>它的**包**在 `contracts/test-ratchet.json` 的 `packages` 里 —— 不冻哈希，但受包级棘轮约束（包 → 文件数 + `@Test` 名集合，差集即红）；</li>
 *   <li>两者的并集之外 —— **第四种状态，本用例判失败**。</li>
 * </ol>
 *
 * <p><b>为什么这条必须有</b>：收窄把「整目录冻」换成了「86 项 + 棘轮」，两种机制之间因此出现一道缝——
 * 新加一个文件、它的包又没进棘轮时，**谁都不覆盖它**，而门禁会一路绿。这条用例就是那道缝的闸门：
 * 「新加一个目录，谁都没覆盖」在它上面立刻红。
 *
 * <p>它只判「有没有被覆盖」，不判「覆盖得够不够严」——那是交叉审的事。
 */
class TestSurfacePartitionTest {

    private static final Path ROOT = Path.of(System.getProperty("unimute.repoRoot", "."));

    @Test
    void everyTestFileIsEitherHashFrozenOrCoveredByItsPackageRachet() throws IOException {
        Set<String> ratchetPackages = ratchetPackages();
        assertTrue(
                ratchetPackages.size() > 1,
                "棘轮里只读到 " + ratchetPackages.size() + " 个包：读法坏了，本用例会变成「一切都被覆盖」的假绿");

        List<String> uncovered = new ArrayList<>();
        List<String> testFiles = testFiles(ROOT.resolve("src/test"));
        assertTrue(testFiles.size() > 100, "src/test 下只扫到 " + testFiles.size() + " 个文件：扫法坏了，零差异是假绿");

        for (String relative : testFiles) {
            if (ContractFreezer.HASH_FROZEN_TEST_FILES.contains(relative)) {
                continue;
            }
            String pkg = packageOf(relative);
            if (!ratchetPackages.contains(pkg)) {
                uncovered.add(relative + "（包 " + pkg + " 不在棘轮里）");
            }
        }

        assertEquals(
                List.of(),
                uncovered,
                "这些文件既没按哈希冻结、所在的包也不在 contracts/test-ratchet.json 里 —— "
                        + "它们是「谁都没覆盖」的第四种状态，加目录时最容易出现");
    }

    /** 反向：把一个已知被棘轮覆盖的包从清单里拿掉，本用例的判据必须能报出那个包下的文件。 */
    @Test
    void droppingAPackageFromTheRatchetMakesItsFilesUncovered() throws IOException {
        Set<String> ratchetPackages = new TreeSet<>(ratchetPackages());
        String victim = ratchetPackages.stream()
                .filter(pkg -> !pkg.isBlank())
                .findFirst()
                .orElseThrow(() -> new AssertionError("棘轮里没有非空包名，判据无从验"));
        ratchetPackages.remove(victim);

        long orphaned = testFiles(ROOT.resolve("src/test")).stream()
                .filter(relative -> !ContractFreezer.HASH_FROZEN_TEST_FILES.contains(relative))
                .filter(relative -> packageOf(relative).equals(victim))
                .count();

        assertTrue(orphaned > 0,
                "拿掉包 " + victim + " 之后一个孤儿文件都没有：这条反向判据没验到东西（该包可能整包都在冻结集里）");
    }

    private static Set<String> ratchetPackages() throws IOException {
        Set<String> packages = new TreeSet<>();
        String text = Files.readString(ROOT.resolve("contracts/test-ratchet.json"));
        int from = text.indexOf("\"packages\"");
        assertTrue(from >= 0, "contracts/test-ratchet.json 里没有 packages 段");
        for (String line : text.substring(from).split("\n")) {
            String trimmed = line.strip();
            if (!trimmed.startsWith("\"") || !trimmed.contains("\": {")) {
                continue;
            }
            String name = trimmed.substring(1, trimmed.indexOf('"', 1));
            packages.add(name);
        }
        return packages;
    }

    private static String packageOf(String relative) {
        String withoutPrefix = relative.substring("src/test/java/".length());
        int slash = withoutPrefix.lastIndexOf('/');
        return slash < 0 ? "" : withoutPrefix.substring(0, slash);
    }

    private static List<String> testFiles(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .map(path -> ROOT.relativize(path).toString().replace('\\', '/'))
                    .filter(relative -> relative.startsWith("src/test/java/") && relative.endsWith(".java"))
                    .sorted()
                    .toList();
        }
    }
}
