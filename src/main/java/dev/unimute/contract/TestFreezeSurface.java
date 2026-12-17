package dev.unimute.contract;

import com.fasterxml.jackson.databind.JsonNode;
import dev.unimute.schema.JsonSchemaLite;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 测试面的划分：{@code src/test} 下的每一个文件恰好落在一侧，没有第三种状态。
 *
 * <p>为什么要有这一层：{@code src/test} 有八百多个文件，其中绝大部分是产品能力的回归用例，改它们
 * 不影响任何判据——把它们逐字节冻在清单里，结果是每次改一条用例都要重算一次契约，而重算次数越多、
 * 人越快学会「红了就重算」，冻结这件事就失去意义。所以测试面分两侧：
 *
 * <ul>
 *   <li><b>逐字节冻结</b>：判据本体（契约、决策记录、静态检查、三分法）与喂给它们的证据夹具。
 *       这一侧改了就是改了，哈希说得出来；</li>
 *   <li><b>棘轮守卫</b>：其余用例按「包 → 文件数 + {@code @Test} 方法名集合」登记在
 *       {@code contracts/test-ratchet.json}，只许涨不许降，删除与改名都会被看见。</li>
 * </ul>
 *
 * <p>前缀清单是<b>显式</b>的，不是目录遍历出来的结论：想扩这个集合必须改这里并说明理由，否则它会
 * 一个前缀接一个前缀地长成整个 {@code src/test}——那时两侧的区分等于不存在。
 */
public final class TestFreezeSurface {

    /** 逐字节冻结的测试面前缀。加一项必须说明「为什么这些文件的改动会影响判据」。 */
    public static final List<String> BYTE_FROZEN_PREFIXES = List.of(
            "src/test/java/dev/unimute/contract/",
            "src/test/java/dev/unimute/decision/",
            "src/test/java/dev/unimute/schema/",
            "src/test/java/dev/unimute/check/",
            "src/test/java/dev/unimute/failure/",
            "src/test/java/dev/unimute/testsupport/",
            "src/test/resources/");

    /** 测试面的根：划分只对这一处路径负责，别的路径既不冻也不记棘轮。 */
    public static final String TEST_ROOT = "src/test/";

    public static final String JAVA_SOURCE_ROOT = "src/test/java/";

    public static final String RATCHET_PATH = "contracts/test-ratchet.json";

    /** 划分的两侧。没有第三个值：落在两侧之外的文件由 {@link #classify} 直接拒绝。 */
    public enum Coverage {
        BYTE_FROZEN,
        RATCHET_GUARDED
    }

    /**
     * 棘轮里一个包的登记值：文件数与 {@code @Test} 方法名集合。
     *
     * <p>只记「至少有多少」——棘轮是单调的，新增用例不必更新本文件。
     */
    public record PackageEntry(int files, List<String> tests) {
        public PackageEntry {
            tests = List.copyOf(tests);
        }
    }

    /** 棘轮的读端：包 → 登记值，外加生成时那棵树的规模（用于报告，不用于判红）。 */
    public record Ratchet(Map<String, PackageEntry> packages, int files, int testMethods) {
        public Ratchet {
            packages = Map.copyOf(packages);
        }

        /** 去掉一个包，用于证明「划分判据真的能报出孤儿」。 */
        public Ratchet withoutPackage(String name) {
            Map<String, PackageEntry> reduced = new LinkedHashMap<>(packages);
            reduced.remove(name);
            return new Ratchet(reduced, files, testMethods);
        }
    }

    private TestFreezeSurface() {}

    public static Ratchet readRatchet(java.nio.file.Path repositoryRoot) throws IOException {
        JsonNode root = JsonSchemaLite.readJson(repositoryRoot.resolve(RATCHET_PATH));
        Map<String, PackageEntry> packages = new LinkedHashMap<>();
        JsonNode registered = root.path("packages");
        java.util.Iterator<String> names = registered.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            List<String> tests = new ArrayList<>();
            registered.path(name).path("tests").forEach(node -> tests.add(node.asText()));
            packages.put(name, new PackageEntry(registered.path(name).path("files").asInt(), tests));
        }
        if (packages.isEmpty()) {
            throw new IllegalArgumentException(
                    "棘轮必须登记至少一个包，否则守的是空气: " + RATCHET_PATH);
        }
        return new Ratchet(packages, root.path("generation").path("files").asInt(),
                root.path("generation").path("testMethods").asInt());
    }

    public static boolean isOnTestSurface(String relativePath) {
        return relativePath.startsWith(TEST_ROOT);
    }

    public static boolean byteFrozen(String relativePath) {
        for (String prefix : BYTE_FROZEN_PREFIXES) {
            if (relativePath.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** {@code src/test/java/a/b/C.java} → {@code a/b}；不在 java 源根下的路径返回空串。 */
    public static String packageOf(String relativePath) {
        if (!relativePath.startsWith(JAVA_SOURCE_ROOT)) {
            return "";
        }
        String rest = relativePath.substring(JAVA_SOURCE_ROOT.length());
        int slash = rest.lastIndexOf('/');
        return slash < 0 ? "" : rest.substring(0, slash);
    }

    /**
     * 判定一个测试面文件落在哪一侧。
     *
     * <p>两侧都不落即抛：这是「查不到当作正常」的反面——一个既没被逐字节冻、其包又不在棘轮里的文件，
     * 等于在门禁眼里不存在，而它偏偏能改判据。抛出去才能保证划分是划分。
     */
    public static Coverage classify(String relativePath, Ratchet ratchet) {
        if (!isOnTestSurface(relativePath)) {
            throw new IllegalArgumentException("不是测试面路径，划分对它不适用: " + relativePath);
        }
        if (byteFrozen(relativePath)) {
            return Coverage.BYTE_FROZEN;
        }
        String packageName = packageOf(relativePath);
        if (packageName.isEmpty()) {
            throw new IllegalArgumentException(
                    "测试面下的第四种状态（既不在逐字节冻结前缀里，也不在 java 源根下因而没有包可登记）: "
                    + relativePath);
        }
        if (ratchet.packages().containsKey(packageName)) {
            return Coverage.RATCHET_GUARDED;
        }
        throw new IllegalArgumentException(
                "测试面下的第四种状态（既不在逐字节冻结前缀里，包也不在棘轮里）: " + relativePath
                + "，包=" + packageName + "。要么改 " + RATCHET_PATH + " 重新生成，要么说明为什么它该逐字节冻结");
    }
}
