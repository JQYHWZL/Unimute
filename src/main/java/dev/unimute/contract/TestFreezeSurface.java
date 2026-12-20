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
        Ratchet withoutPackage(String name) {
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
    /**
     * 判据里的 {@code @Test} 方法名扫描：**按注释剥干净后的源码**数，不按子串。
     *
     * <p>旧判据是 {@code packageSource.contains("void " + name + "(")}，它有三个方向都错：
     *
     * <ol>
     *   <li><b>漏数</b>：签名跨行（{@code void name(} 换行写参数）、注解与方法声明同行、泛型/数组返回类型
     *       这些形态都能让用例在树里而在扫描器眼里不存在。漏数的后果不是报错——是棘轮「只许增不许减」
     *       这条约束对那一整类用例静默失效，比报错严重；</li>
     *   <li><b>多数</b>：注释、Javadoc、字符串里出现 {@code void name(} 就算「还在」——一条被删掉的用例
     *       只要名字留在文档里，棘轮就永远绿；</li>
     *   <li><b>不看注解</b>：任何 {@code void name(} 都算，包括普通私有助手方法。</li>
     * </ol>
     *
     * <p>所以这里数的是「带测试注解的方法声明」：注解可以是 {@code @Test} / {@code @ParameterizedTest}
     * / {@code @RepeatedTest} / {@code @TestFactory}，**任何可见性**都算（JUnit 5 允许包可见），
     * 注解与方法声明可以同行、签名可以跨行，返回类型就是 {@code void}。
     * {@code tools/gen-test-ratchet.sh} 里那份 awk 用的是同一组规则，两处改动必须同步。
     */
    public static List<String> testMethodNames(String source) {
        String code = codeOnly(source);
        List<String> names = new ArrayList<>();
        int index = 0;
        while (index < code.length()) {
            int at = nextTestAnnotation(code, index);
            if (at < 0) {
                break;
            }
            String name = methodDeclaredAfter(code, at);
            if (name != null) {
                names.add(name);
            }
            index = at + 1;
        }
        return names;
    }

    /** 该包里是否**声明**了名为 {@code name} 的测试方法（不是「文本里提到过这个名字」）。 */
    public static boolean declaresTestMethod(String source, String name) {
        return testMethodNames(source).contains(name);
    }

    /** 与 {@code tools/gen-test-ratchet.py} 同一组注解名：改这里必须同步改那里。 */
    private static final List<String> TEST_ANNOTATIONS =
            List.of("Test", "ParameterizedTest", "RepeatedTest", "TestFactory");

    /** 从 {@code from} 起找下一个测试注解的 {@code @} 位置；没有返回 -1。 */
    private static int nextTestAnnotation(String code, int from) {
        int index = code.indexOf('@', from);
        while (index >= 0) {
            int end = index + 1;
            while (end < code.length() && isIdentifierPart(code.charAt(end))) {
                end++;
            }
            boolean standalone = index == 0 || !isIdentifierPart(code.charAt(index - 1));
            if (standalone && TEST_ANNOTATIONS.contains(code.substring(index + 1, end))) {
                return index;
            }
            index = code.indexOf('@', index + 1);
        }
        return -1;
    }

    /**
     * 注解之后紧跟的那个方法名；找不到（注解挂在字段/类上，或后面根本不是方法）返回 {@code null}。
     *
     * <p>要点全在「允许跨过什么」：别的注解（含 {@code @CsvSource({…})} 这种多行参数块）、修饰符
     * （{@code public static final}）、类型参数、数组维度。**只认 {@code void}**：JUnit 5 的测试方法
     * 必须是 {@code void}，放宽到「任意返回类型」会把 {@code new Foo(} 一类表达式也算进来。
     */
    private static String methodDeclaredAfter(String code, int annotationAt) {
        int pos = annotationAt + 1;
        while (pos < code.length() && isIdentifierPart(code.charAt(pos))) {
            pos++;
        }
        while (pos < code.length()) {
            char current = code.charAt(pos);
            if (Character.isWhitespace(current)) {
                pos++;
                continue;
            }
            if (current == '@') {
                pos = skipAnnotation(code, pos);
                continue;
            }
            if (current == '(') {
                pos = skipBalanced(code, pos, '(', ')');
                continue;
            }
            if (current == '<') {
                pos = skipBalanced(code, pos, '<', '>');
                continue;
            }
            if (current == '[' || current == ']' || current == '.') {
                pos++;
                continue;
            }
            if (!isIdentifierStart(current)) {
                return null;
            }
            int wordEnd = pos;
            while (wordEnd < code.length() && isIdentifierPart(code.charAt(wordEnd))) {
                wordEnd++;
            }
            String word = code.substring(pos, wordEnd);
            pos = wordEnd;
            if (!"void".equals(word)) {
                continue;
            }
            int nameStart = skipWhitespace(code, pos);
            int nameEnd = nameStart;
            while (nameEnd < code.length() && isIdentifierPart(code.charAt(nameEnd))) {
                nameEnd++;
            }
            if (nameEnd == nameStart) {
                return null;
            }
            int afterName = skipWhitespace(code, nameEnd);
            return afterName < code.length() && code.charAt(afterName) == '('
                    ? code.substring(nameStart, nameEnd)
                    : null;
        }
        return null;
    }

    /** {@code @Name} 或 {@code @Name(…)}：跳过注解本身，含它的参数块。 */
    private static int skipAnnotation(String code, int at) {
        int pos = at + 1;
        while (pos < code.length() && isIdentifierPart(code.charAt(pos))) {
            pos++;
        }
        int afterName = skipWhitespace(code, pos);
        return afterName < code.length() && code.charAt(afterName) == '('
                ? skipBalanced(code, afterName, '(', ')')
                : pos;
    }

    private static int skipBalanced(String code, int from, char open, char close) {
        int depth = 0;
        for (int pos = from; pos < code.length(); pos++) {
            char current = code.charAt(pos);
            if (current == open) {
                depth++;
            } else if (current == close) {
                depth--;
                if (depth == 0) {
                    return pos + 1;
                }
            }
        }
        return code.length();
    }

    private static int skipWhitespace(String code, int from) {
        int pos = from;
        while (pos < code.length() && Character.isWhitespace(code.charAt(pos))) {
            pos++;
        }
        return pos;
    }

    private static boolean isIdentifierStart(char value) {
        return Character.isJavaIdentifierStart(value);
    }

    private static boolean isIdentifierPart(char value) {
        return Character.isJavaIdentifierPart(value);
    }

    /**
     * 只留代码：块注释、行注释、字符串与字符字面量一律剥掉（保留换行与括号，好让命中位置可读）。
     *
     * <p>手写状态机而不是三条正则：{@code "http://x"} 里的 {@code //} 先被当成注释、注释里的引号又被
     * 当成字符串开头，正则叠着剥就会把一整段代码吞掉——那正是「查不到 ≠ 不存在」的经典形态。
     */
    static String codeOnly(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int index = 0;
        while (index < source.length()) {
            char current = source.charAt(index);
            char next = index + 1 < source.length() ? source.charAt(index + 1) : '\0';
            if (current == '/' && next == '*') {
                int end = source.indexOf("*/", index + 2);
                int stop = end < 0 ? source.length() : end + 2;
                for (int kept = index; kept < stop; kept++) {
                    if (source.charAt(kept) == '\n') {
                        out.append('\n');
                    }
                }
                index = stop;
                continue;
            }
            if (current == '/' && next == '/') {
                int end = source.indexOf('\n', index);
                index = end < 0 ? source.length() : end;
                continue;
            }
            if (current == '"' || current == '\'') {
                int scan = index + 1;
                while (scan < source.length()) {
                    char ch = source.charAt(scan);
                    if (ch == '\\') {
                        scan += 2;
                        continue;
                    }
                    if (ch == current) {
                        scan++;
                        break;
                    }
                    if (ch == '\n') {
                        break;
                    }
                    scan++;
                }
                for (int kept = index; kept < Math.min(scan, source.length()); kept++) {
                    if (source.charAt(kept) == '\n') {
                        out.append('\n');
                    }
                }
                index = scan;
                continue;
            }
            out.append(current);
            index++;
        }
        return out.toString();
    }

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
