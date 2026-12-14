package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 实参族拒绝码表（{@code inject/arg/ArgRefusalCode}）与它的产出点必须<b>两向对齐</b>：
 *
 * <ol>
 *   <li><b>登记的每个码都有产出点</b>：枚举里声明的每个值，都必须在唯一的翻译点
 *       {@code InjectionEngine#ledgerCodeOf(ArgRefusalCode)} 里各有一个 {@code case}——否则这个码只会
 *       落进 {@code default} 的 {@code code.name()}，而那正是「码表在 {@code failure/LedgerCodes}、产出却读
 *       枚举名」的第二份字符串定义。</li>
 *   <li><b>每个产出的码都已登记</b>：翻译点里引用的每个常量，其值都必须落在
 *       {@link Refusals} / {@link LedgerCodes} / {@link CapabilityGapCodes} 之一——否则报表按码聚合时
 *       它会变成「未登记码」，一条真实放弃消失在「其它」栏里。</li>
 * </ol>
 *
 * <p>失败信息刻意拆成四个标签 + 码名，**不合并成一句**：{@code GUARD} 判据名、{@code registered-only} /
 * {@code unregistered} 哪一向红、{@code declared=}/{@code produced=} 两边的真值，读的人一眼就知道该补哪一头。
 * 这一族曾在两轮盘点里被反复数成「31 条登记却不产出、16 处产出写裸串」，就是因为没有这条用例——
 * 每一轮都得有人重新读一遍代码。
 */
class ArgRefusalCodeAlignmentGuardTest {

    private static final Pattern ENUM_CONSTANT = Pattern.compile("(?m)^\\s{4}([A-Z][A-Z0-9_]*)\\s*(?:,|;|$)");
    private static final Pattern CASE_LABEL = Pattern.compile("case\\s+([A-Z][A-Z0-9_]*)\\s*(?:,|->)");
    private static final Pattern LEDGER_REF =
            Pattern.compile("(?:dev\\.unimute\\.failure\\.)?LedgerCodes\\.([A-Z][A-Z0-9_]*)");
    private static final Pattern GAP_REF = Pattern.compile("CapabilityGapCodes\\.Code\\.([A-Z][A-Z0-9_]*)");
    private static final Pattern BARE_CODE = Pattern.compile("\"([A-Z][A-Z0-9_]*_[A-Z0-9_]+)\"");

    @Test
    void everyDeclaredArgRefusalCodeHasAProductionPoint() throws IOException {
        Set<String> declared = declaredArgRefusalCodes();
        Set<String> handled = handledCases();

        List<String> registeredOnly = new ArrayList<>();
        for (String code : declared) {
            if (!handled.contains(code)) {
                registeredOnly.add(code);
            }
        }
        assertTrue(registeredOnly.isEmpty(),
                () -> "GUARD registered-only code=" + registeredOnly
                        + " declared=true produced=false"
                        + " —— 枚举里声明了，但 InjectionEngine#ledgerCodeOf(ArgRefusalCode) 没有它的 case，"
                        + "只能落到 code.name() 这个裸串；给每个值补一条 case，指向 LedgerCodes / CapabilityGapCodes 的常量"
                        + "（declared=" + declared.size() + " handled=" + handled.size() + "）");
    }

    @Test
    void everyProducedArgRefusalCodeIsRegistered() throws Exception {
        Set<String> handled = handledCases();
        Set<String> declared = declaredArgRefusalCodes();
        Set<String> registered = registeredStrings();

        List<String> unregistered = new ArrayList<>();

        List<String> strayCases = new ArrayList<>();
        for (String code : handled) {
            if (!declared.contains(code)) {
                strayCases.add(code);
            }
        }
        if (!strayCases.isEmpty()) {
            unregistered.add("case 里出现枚举没有声明的码: " + strayCases);
        }

        List<String> bareLiterals = new ArrayList<>();
        Matcher bare = BARE_CODE.matcher(methodBody());
        while (bare.find()) {
            bareLiterals.add(bare.group(1));
        }
        if (!bareLiterals.isEmpty()) {
            unregistered.add("翻译点里出现裸字符串（应引用常量）: " + bareLiterals);
        }

        for (String value : emittedValues()) {
            if (!registered.contains(value)) {
                unregistered.add("产出常量解析出的码不在任何码表里: " + value);
            }
        }

        assertTrue(unregistered.isEmpty(),
                () -> "GUARD unregistered produced=true declared=false —— 翻译点在抛一个码表里没有的码，"
                        + "报表会把它算成未登记码（一条真实放弃就这么消失）: " + unregistered);
    }

    /** 枚举里声明的全部值（从源码读，避免测试夹具替枚举兜底）。 */
    private static Set<String> declaredArgRefusalCodes() throws IOException {
        String source = Files.readString(enumFile(), StandardCharsets.UTF_8);
        int start = source.indexOf("public enum ArgRefusalCode {");
        assertTrue(start >= 0, "ArgRefusalCode.java 里找不到 enum 声明：判据扫不到源码就是没跑，不许当成通过");
        String body = source.substring(source.indexOf('{', start) + 1);
        Set<String> names = new TreeSet<>();
        Matcher matcher = ENUM_CONSTANT.matcher(body);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        assertTrue(names.size() > 40, "只解析到 " + names.size() + " 条枚举值，判据大概率没读到源码");
        return names;
    }

    /** 翻译点里显式列出的 case 标签。 */
    private static Set<String> handledCases() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = CASE_LABEL.matcher(methodBody());
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        assertTrue(names.size() > 40, "翻译点里只解析到 " + names.size() + " 个 case，判据大概率没读到方法体");
        return names;
    }

    /** 翻译点里引用的常量解析出的码字符串。 */
    private static Set<String> emittedValues() throws Exception {
        String body = methodBody();
        Set<String> values = new TreeSet<>();
        Matcher ledger = LEDGER_REF.matcher(body);
        while (ledger.find()) {
            values.add(ledgerConstantValue(ledger.group(1)));
        }
        Matcher gap = GAP_REF.matcher(body);
        while (gap.find()) {
            values.add(gap.group(1));
        }
        return values;
    }

    private static String ledgerConstantValue(String name) throws Exception {
        for (Field field : LedgerCodes.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class
                    && field.getName().equals(name)) {
                return (String) field.get(null);
            }
        }
        // 引用了码表里没有的常量：把名字原样带出去，让上面按「未登记码」报出来。
        return "UNRESOLVED-CONSTANT:" + name;
    }

    /** 三张码表里的全部码字符串。 */
    private static Set<String> registeredStrings() throws Exception {
        Set<String> registered = new TreeSet<>(Refusals.declaredCodes());
        for (Field field : LedgerCodes.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                Object value = field.get(null);
                if (value instanceof String string) {
                    registered.add(string);
                }
            }
        }
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            registered.add(code.code());
        }
        return registered;
    }

    private static String methodBody() throws IOException {
        String source = Files.readString(engineFile(), StandardCharsets.UTF_8);
        String signature = "private static String ledgerCodeOf(ArgRefusalCode code)";
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "InjectionEngine.java 里找不到 ledgerCodeOf(ArgRefusalCode)：翻译点被改名或挪走了");
        int open = source.indexOf('{', start);
        int depth = 0;
        for (int index = open; index < source.length(); index++) {
            char current = source.charAt(index);
            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(open + 1, index);
                }
            }
        }
        throw new IllegalStateException("ledgerCodeOf(ArgRefusalCode) 的括号不成对，读不完方法体");
    }

    private static Path enumFile() throws IOException {
        return repoRoot().resolve("src/main/java/dev/unimute/inject/arg/ArgRefusalCode.java");
    }

    private static Path engineFile() throws IOException {
        return repoRoot().resolve("src/main/java/dev/unimute/inject/InjectionEngine.java");
    }

    private static Path repoRoot() throws IOException {
        Path candidate = Path.of("").toAbsolutePath().normalize();
        while (candidate != null) {
            if (Files.isRegularFile(candidate.resolve("docs/refusal-codes.json"))) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        throw new IllegalStateException(
                "从 " + Path.of("").toAbsolutePath() + " 往上找不到仓库根（docs/refusal-codes.json）");
    }
}
