package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * {@code inject/LedgerCodes} 是 {@code failure/LedgerCodes} 的**门面**，而它有遮蔽效应：
 * {@code inject} 包内写裸名 {@code LedgerCodes.X} 时，javac 解析到**同包**的门面而不是 import 的那一份。
 *
 * <p>门面少一列，症状是「变量不存在」，而报错落在**使用处**（`location: class LedgerCodes`）——
 * 2026-12-18 的 {@code compileAtgenJava} 就是被这一条堵住的：{@code injection engine} 引了
 * {@code INJECT_OUTPUT_BYTECODE_INVALID}，门面里没有，而 {@code failure} 那一份有。两个同名类、
 * 同名不同量，读报错的人第一眼只会去查「这个变量的定义」——它明明在。
 *
 * <p>所以这条用例扫源码而不扫字节：凡是 {@code inject/**} 里出现的裸 {@code LedgerCodes.<名字>}，
 * 门面里必须有一列；门面里每一列的值必须与 {@code failure} 那一份**是同一个串**（门面只许转发，不许自写值）。
 */
class LedgerCodesFacadeCompletenessTest {

    private static final Path INJECT_ROOT = Path.of("src/main/java/dev/unimute/inject");
    private static final Pattern USE = Pattern.compile("(?<![\\w.])LedgerCodes\\.([A-Z][A-Z0-9_]+)");
    private static final Pattern DECLARED =
            Pattern.compile("public static final String ([A-Z][A-Z0-9_]+)\\s*=\\s*([^;]+);");

    @Test
    void everyBareReferenceInTheInjectPackageIsReExported() throws IOException {
        TreeSet<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(INJECT_ROOT)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                Matcher matcher = USE.matcher(source);
                while (matcher.find()) {
                    used.add(matcher.group(1));
                }
            }
        }

        List<String> missing = new ArrayList<>();
        for (String name : used) {
            if (!declared(INJECT_ROOT.resolve("LedgerCodes.java")).containsKey(name)) {
                missing.add(name);
            }
        }
        assertTrue(used.size() > 20,
                "扫到的引用太少（" + used.size() + "）：枚举走空了这条用例就是假绿");
        assertEquals(List.of(), missing,
                "这些码在 inject/ 里被写成了裸名，但 inject/LedgerCodes 门面里没有它们——"
                        + "同包类遮蔽 import，编译器会说「变量不存在」：" + missing);
    }

    @Test
    void theFacadeOnlyForwardsValuesItDoesNotOwn() throws IOException {
        java.util.Map<String, String> facade = declared(INJECT_ROOT.resolve("LedgerCodes.java"));
        java.util.Map<String, String> canonical =
                declared(Path.of("src/main/java/dev/unimute/failure/LedgerCodes.java"));

        List<String> drifted = new ArrayList<>();
        for (java.util.Map.Entry<String, String> entry : facade.entrySet()) {
            String value = entry.getValue().strip();
            String expected = canonical.get(entry.getKey());
            if (expected == null) {
                drifted.add(entry.getKey() + "（failure 那份没有这个码）");
                continue;
            }
            if (!value.equals("dev.unimute.failure.LedgerCodes." + entry.getKey())) {
                drifted.add(entry.getKey() + " = " + value);
            }
        }
        assertEquals(List.of(), drifted,
                "门面只许转发，不许自写值——两份各写一字面量，改名一次就会静默分叉：" + drifted);
    }

    @Test
    void theTwoConstantSetsAreEqualNotJustOverlapping() throws IOException {
        java.util.Set<String> facade = declared(INJECT_ROOT.resolve("LedgerCodes.java")).keySet();
        java.util.Set<String> canonical =
                declared(Path.of("src/main/java/dev/unimute/failure/LedgerCodes.java")).keySet();

        java.util.Set<String> missing = new java.util.TreeSet<>(canonical);
        missing.removeAll(facade);
        java.util.Set<String> extra = new java.util.TreeSet<>(facade);
        extra.removeAll(canonical);

        assertEquals(new java.util.TreeSet<String>(), missing,
                "门面少了这些转发：`inject` 包内一旦按裸名引用它们就是「变量不存在」——" + missing);
        assertEquals(new java.util.TreeSet<String>(), extra,
                "门面多出了码表里没有的码：那是自造的一份真相——" + extra);
    }

    /** 一个文件里 {@code public static final String X = <表达式>;} 的清单。 */
    private static java.util.Map<String, String> declared(Path file) throws IOException {
        java.util.Map<String, String> declared = new java.util.LinkedHashMap<>();
        Matcher matcher = DECLARED.matcher(Files.readString(file, StandardCharsets.UTF_8));
        while (matcher.find()) {
            declared.put(matcher.group(1), matcher.group(2).strip());
        }
        return declared;
    }
}
