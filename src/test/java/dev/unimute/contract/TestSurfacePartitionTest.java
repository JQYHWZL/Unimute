package dev.unimute.contract;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 测试面划分的守门用例：{@code src/test} 下每个文件要么逐字节冻在清单里，要么落进包级棘轮，
 * <b>没有第三种状态</b>——两侧都不落的文件在门禁眼里等于不存在，而它偏偏能改判据。
 *
 * <p>本类验三件事：划分本身没有第三种状态、棘轮只涨不降、以及清单里逐字节冻的 {@code src/test} 条目
 * 恰好等于前缀规则算出的集合（相等而不是包含——规则改了而清单没重生成时，包含关系照样绿）。
 */
class TestSurfacePartitionTest {

    private static final Path REPOSITORY = ClauseRegistry.resolveRepositoryRoot();

    private static List<String> testSurfacePaths() throws IOException {
        List<String> paths = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(REPOSITORY.resolve("src/test"))) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                paths.add(REPOSITORY.relativize(file).toString().replace('\\', '/'));
            }
        }
        return paths;
    }

    @Test
    void everyTestFileFallsOnExactlyOneSide() throws IOException {
        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(REPOSITORY);
        List<String> problems = new ArrayList<>();
        int frozen = 0;
        int guarded = 0;
        for (String path : testSurfacePaths()) {
            try {
                if (TestFreezeSurface.classify(path, ratchet) == TestFreezeSurface.Coverage.BYTE_FROZEN) {
                    frozen++;
                } else {
                    guarded++;
                }
            } catch (IllegalArgumentException orphan) {
                problems.add(orphan.getMessage());
            }
        }
        assertEquals(List.of(), problems, "划分之外的文件在门禁眼里不存在");
        System.out.println("测试面划分：逐字节冻结 " + frozen + " 个，棘轮守卫 " + guarded + " 个");
    }

    /**
     * 两侧都必须真的有人。这一条挡的是划分本身退化成一边——前缀写成 {@code src/test/} 时全部落冻结侧，
     * 棘轮成了装饰；反过来前缀写错时全部落棘轮侧，判据本体就不再逐字节可比。
     */
    @Test
    void bothSidesArePopulated() throws IOException {
        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(REPOSITORY);
        int frozen = 0;
        int guarded = 0;
        for (String path : testSurfacePaths()) {
            if (TestFreezeSurface.classify(path, ratchet) == TestFreezeSurface.Coverage.BYTE_FROZEN) {
                frozen++;
            } else {
                guarded++;
            }
        }
        assertTrue(frozen >= 100, "逐字节冻结侧只剩 " + frozen + " 个文件：判据本体与证据夹具必须留在这一侧");
        assertTrue(guarded >= 300, "棘轮侧只剩 " + guarded + " 个文件：划分把整个测试面都吞了，棘轮守的是空气");
    }

    /**
     * 证伪：从棘轮里拿掉一个包，它下面的文件必须变成孤儿。
     *
     * <p>没有这一条，{@link #everyTestFileFallsOnExactlyOneSide} 与 {@link #bothSidesArePopulated}
     * 都无法证明自己真的在看棘轮——它们可能在棘轮读成空的时候照样绿。
     */
    @Test
    void aPackageMissingFromTheRatchetLeavesOrphans() throws IOException {
        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(REPOSITORY);
        Map<String, Integer> guardedPerPackage = new TreeMap<>();
        for (String path : testSurfacePaths()) {
            if (TestFreezeSurface.classify(path, ratchet) == TestFreezeSurface.Coverage.RATCHET_GUARDED) {
                guardedPerPackage.merge(TestFreezeSurface.packageOf(path), 1, Integer::sum);
            }
        }
        assertTrue(!guardedPerPackage.isEmpty(), "棘轮侧一个文件都没有，证伪无从做起");
        String victim = guardedPerPackage.keySet().iterator().next();
        TestFreezeSurface.Ratchet reduced = ratchet.withoutPackage(victim);
        List<String> orphans = new ArrayList<>();
        for (String path : testSurfacePaths()) {
            try {
                TestFreezeSurface.classify(path, reduced);
            } catch (IllegalArgumentException orphan) {
                orphans.add(path);
            }
        }
        assertNotEquals(List.of(), orphans, "从棘轮里拿掉包 " + victim + " 之后没有产生任何孤儿：划分判据没在读棘轮");
        for (String orphan : orphans) {
            assertTrue(TestFreezeSurface.packageOf(orphan).equals(victim),
                    "孤儿必须只出现在被拿掉的那个包里，实际: " + orphan);
        }
    }

    /**
     * 棘轮是单调的：每个包的文件数只许涨，登记过的 {@code @Test} 名字必须还在。
     *
     * <p>这一条是收窄冻结面的对价——不再逐字节冻结的八百个文件，就是靠「少了就红」被看着的。
     * 名字消失（改名或删除）同样红一次，改的人要在冻结笔里写清旧名 → 新名，否则下一个人只能猜。
     */
    @Test
    void ratchetNeverShrinks() throws IOException {
        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(REPOSITORY);
        Map<String, Integer> actualFiles = new LinkedHashMap<>();
        Map<String, String> sources = new LinkedHashMap<>();
        for (String path : testSurfacePaths()) {
            if (!path.startsWith(TestFreezeSurface.JAVA_SOURCE_ROOT)) {
                continue;
            }
            String packageName = TestFreezeSurface.packageOf(path);
            actualFiles.merge(packageName, 1, Integer::sum);
            sources.merge(packageName, Files.readString(REPOSITORY.resolve(path)), (left, right) -> left + "\n" + right);
        }
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, TestFreezeSurface.PackageEntry> entry : ratchet.packages().entrySet()) {
            int actual = actualFiles.getOrDefault(entry.getKey(), 0);
            if (entriesAreGuarded(entry.getKey(), ratchet) && actual < entry.getValue().files()) {
                problems.add(entry.getKey() + "：登记 " + entry.getValue().files() + " 个文件，实测 " + actual);
            }
            if (!entriesAreGuarded(entry.getKey(), ratchet)) {
                continue;
            }
            String packageSource = sources.getOrDefault(entry.getKey(), "");
            // 数「带测试注解的声明」，不数子串：参数化用例、包可见用例、跨行签名都在树里，而
            // `contains("void " + name + "(")` 会把它们漏掉，也会把文档里提到的名字当成还在。
            for (String test : entry.getValue().tests()) {
                if (!TestFreezeSurface.declaresTestMethod(packageSource, test)) {
                    problems.add(entry.getKey() + "：登记的用例 " + test + " 在树里找不到（改名或删除？冻结笔里写清旧名 → 新名）");
                }
            }
        }
        assertEquals(List.of(), problems, "棘轮只能涨不能降");
    }

    /** 逐字节冻结的包不受棘轮计数约束：那些文件按哈希比对，符号还在不在由编译与清单说话。 */
    private static boolean entriesAreGuarded(String packageName, TestFreezeSurface.Ratchet ratchet) {
        for (String prefix : TestFreezeSurface.BYTE_FROZEN_PREFIXES) {
            if (prefix.startsWith(TestFreezeSurface.JAVA_SOURCE_ROOT)
                    && prefix.equals(TestFreezeSurface.JAVA_SOURCE_ROOT + packageName + "/")) {
                return false;
            }
        }
        return ratchet.packages().containsKey(packageName);
    }

    /**
     * 清单里逐字节冻的 {@code src/test} 条目 <b>恰好等于</b> 前缀规则算出的集合（相等而不是包含）。
     *
     * <p>这一条是「规则改了但清单没重生成」的唯一拦法：包含只说明「清单里至少有规则说的那些」，
     * 规则扩了、清单没跟上时它照样绿；相等才会在两者错开的第一时间红。
     */
    @Test
    void theByteFrozenRuleAndTheManifestAgreeExactly() throws IOException {
        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(REPOSITORY);
        TreeSet<String> expected = new TreeSet<>();
        for (String path : testSurfacePaths()) {
            if (TestFreezeSurface.classify(path, ratchet) == TestFreezeSurface.Coverage.BYTE_FROZEN) {
                expected.add(path);
            }
        }
        TreeSet<String> registered = new TreeSet<>();
        for (String path : ContractFreezer.readManifest(REPOSITORY).keySet()) {
            if (TestFreezeSurface.isOnTestSurface(path)) {
                registered.add(path);
            }
        }
        assertEquals(expected, registered, "前缀规则与清单里的 src/test 条目必须完全相等");
        assertTrue(!expected.isEmpty(), "逐字节冻结侧一个文件都没有：规则写坏了");
    }

    @Test
    void byteFrozenPrefixesStayNarrow() {
        TreeSet<String> prefixes = new TreeSet<>(TestFreezeSurface.BYTE_FROZEN_PREFIXES);
        assertEquals(TestFreezeSurface.BYTE_FROZEN_PREFIXES.size(), prefixes.size(), "前缀清单里有重复项");
        assertTrue(!prefixes.contains(TestFreezeSurface.TEST_ROOT),
                "整个 src/test 不许作为冻结前缀：那样棘轮两侧的区分等于不存在");
        assertTrue(!prefixes.contains(TestFreezeSurface.JAVA_SOURCE_ROOT),
                "整个 src/test/java 不许作为冻结前缀：判据本体之外的八百个回归用例要留在棘轮侧");
    }
}
