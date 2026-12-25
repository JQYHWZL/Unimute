package dev.unimute.failure;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 码表对账：把三处对到一起，输出三类差异。
 *
 * <ol>
 *   <li><b>登记</b>：{@code docs/refusal-codes.json}（由 {@link CodeLabels} 生成，玩家与报表读的那张表）；</li>
 *   <li><b>常量</b>：{@link Refusals} 的拒绝码常量与 {@link CapabilityGapCodes.Code} 的缺口码枚举；</li>
 *   <li><b>产出点</b>：{@code src/main/java} 里对这些码的引用（常量引用或裸字符串）。</li>
 * </ol>
 *
 * <p>三类差异按处置分两种：
 *
 * <ul>
 *   <li><b>二类（产出点写了裸字符串）</b>：机械修——把字面量换成常量引用；</li>
 *   <li><b>一类（有码无产出点 / 只在测试里出现）与三类（产出点有、登记缺失）</b>：只报不改，逐条给处置建议，
 *       等裁定。一张表两边只有一边，不是「小事」，它要么说明这个码从未被真实抛出，要么说明一条真实拒绝
 *       在报表里被算成「未登记码」。删登记也要人拍，不许为了数字好看批量删。</li>
 * </ul>
 *
 * <p><b>判据写死在这里，不许加排除名单：</b>
 *
 * <ol>
 *   <li>「产出点」= {@code src/main/java} 里出现的该码常量标识符，或该码字面量。声明面/标签面/归因面
 *       （{@code Refusals}、{@code CapabilityGapCodes}、{@code EventCodes}、{@code LedgerCodes}、
 *       {@code CodeLabels}、{@code AttributionTable}）不算产出点：它们把码记在表里，但从不抛。</li>
 *   <li>「裸字符串」= 出现在 {@code src/main/java} 非声明面文件里的、值等于某个已登记/已声明码的字符串字面量。</li>
 *   <li>「三类」= 出现在拒绝汇调用（{@code refuse*} / {@code capabilityGap} / {@code decline*} 等）里的、
 *       形如码名的字符串字面量，而它既没登记也没有常量声明。只按码形态扫全仓会把 ASM 指令名（{@code ICONST_0}）、
 *       阶段名（{@code STAGE_MODS_SCAN}）一起算进来，所以判据限定在拒绝汇实参位置。</li>
 *   <li>事件码不进拒绝码表：{@link EventCodes} 的任意取值出现在登记表里即违规（进统计会把通过率的分母判死）。</li>
 *   <li><b>记录码同理</b>：{@link LedgerCodes} 是第三族（一条注入计划没按原样执行的原因），它既不进
 *       {@link RefusalTally} 也不进通过率分母，**不是拒绝码**。它的取值出现在登记表里即违规；反过来，
 *       它自己的常量也不算「拒绝码产出点」——此前这张表没被认出来，104 条记录码被报成「拒绝码产出点没登记」，
 *       等于把观测码往拒绝码表里推。两张表各有各的登记面，混进来才是缺陷。</li>
 * </ol>
 *
 * <p>这里读的是<b>源码文本</b>，不是编译产物：对账的对象就是这几份文本里的名字，编译产物里裸串照样是裸串。
 * 由 {@code scripts/reconcile-code-tables.sh} 在仓库根直接跑（单文件源码启动，不需要先构建）。
 */
public final class CodeTableReconciliation {

    private static final String registrationFile = "docs/refusal-codes.json";
    private static final String refusalsFile = "src/main/java/dev/unimute/failure/Refusals.java";
    private static final String gapCodesFile = "src/main/java/dev/unimute/failure/CapabilityGapCodes.java";
    private static final String eventCodesFile = "src/main/java/dev/unimute/failure/EventCodes.java";
    private static final String hostCodesFile = "src/main/java/dev/unimute/failure/HostCodes.java";
    private static final String ledgerCodesFile = "src/main/java/dev/unimute/failure/LedgerCodes.java";

    /** 把码记在表里、但从不抛的文件：出现在这些文件里不算「有产出点」。 */
    private static final Set<String> bookkeeping = Set.of(
            refusalsFile,
            gapCodesFile,
            eventCodesFile,
            ledgerCodesFile,
            hostCodesFile,
            "src/main/java/dev/unimute/failure/CodeLabels.java",
            "src/main/java/dev/unimute/failure/AttributionTable.java");

    private static final Pattern constantDeclaration = Pattern.compile(
            "public\\s+static\\s+final\\s+String\\s+([A-Z][A-Z0-9_]*)\\s*=\\s*(?:\"([A-Z][A-Z0-9_]*)\"|([A-Z][A-Z0-9_]*))\\s*;");
    private static final Pattern registrationEntry = Pattern.compile("\"code\"\\s*:\\s*\"([A-Z][A-Z0-9_]*)\"");
    private static final Pattern codeShape = Pattern.compile("[A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+");
    private static final Pattern identifier = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern call = Pattern.compile("([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\(");
    private static final Pattern refusalReference = Pattern.compile("Refusals\\.([A-Z][A-Z0-9_]*)");
    private static final Pattern gapReference = Pattern.compile("(?:CapabilityGapCodes\\.)?Code\\.([A-Z][A-Z0-9_]*)");
    /** 宿主诊断码的引用形态 {@code HostCodes.X}：导出面收进崩溃族之后，它们是那一族的产出点。 */
    private static final Pattern hostReference = Pattern.compile("HostCodes\\.([A-Z][A-Z0-9_]*)");
    private static final Pattern refusalFunnel = Pattern.compile("(?i)^(refuse|capabilitygap|gap|decline|deny|conflict|rejected).*");
    private static final Pattern enumConstant = Pattern.compile("^\\s*([A-Z][A-Z0-9_]*)\\s*(?:,|;|\\()", Pattern.MULTILINE);
    private static final Pattern declarationPrefix = Pattern.compile(
            "(?:^|[;{}])\\s*(?:public\\s+|private\\s+|protected\\s+)?static\\s+final\\s+String\\s+"
                    + "[A-Za-z_$][A-Za-z0-9_$]*\\s*=\\s*$", Pattern.DOTALL);
    private static final Pattern declarationSuffix = Pattern.compile("^\\s*;");
    /** 任意类里的码常量声明：值本身就是码名的那一种（{@code LedgerCodes}、{@code SourceJar} 的 CODE_* 都算）。 */
    private static final Pattern codeConstant = Pattern.compile(
            "(?:public\\s+|private\\s+|protected\\s+)?static\\s+final\\s+String\\s+"
                    + "([A-Za-z_$][A-Za-z0-9_$]*)\\s*=\\s*\"([A-Z][A-Z0-9_]*)\"\\s*;");

    private CodeTableReconciliation() {
    }

    /** 一条差异。三列的语义固定：哪个码 / 出处 / 问题，第四列是处置建议。 */
    public record Finding(String code, String source, String problem, String disposition) {

        public static final Comparator<Finding> ORDER =
                Comparator.comparing(Finding::code).thenComparing(Finding::source).thenComparing(Finding::problem);
    }

    /** 一次对账的全部结果。 */
    public static final class Report {
        public final List<String> violations = new ArrayList<>();
        /** 不算违规、但必须让人看见的情况（例如某张码表在仓库里根本不存在）。 */
        public final List<String> notes = new ArrayList<>();
        /** 登记成「内部崩溃标记」的码：不产出拒绝判决，因此不参与三类拒绝码的核对。 */
        public final Set<String> crashMarked = new TreeSet<>();
        public final List<Finding> noProductionPoint = new ArrayList<>();
        public final List<Finding> testOnly = new ArrayList<>();
        public final List<Finding> bareLiterals = new ArrayList<>();
        public final List<Finding> unregisteredProduction = new ArrayList<>();
        /** 登记成 provisional 的码（按设计今天不可达，但必须写明为什么与何时可变可达）：单独一节，不混进上面几类。 */
        public final List<Provisional> provisional = new ArrayList<>();
        public int registeredCodes;
        public int refusalConstants;
        public int gapConstants;
        public int ledgerConstants;
        public int mainFiles;
        public int testFiles;

        /** 三类差异与违规全为零才算对上。 */
        public boolean clean() {
            return violations.isEmpty()
                    && noProductionPoint.isEmpty()
                    && testOnly.isEmpty()
                    && bareLiterals.isEmpty()
                    && unregisteredProduction.isEmpty();
        }

        public int findingCount() {
            return noProductionPoint.size() + testOnly.size() + bareLiterals.size() + unregisteredProduction.size();
        }
    }

    /** 一份被读过、且注释与字符串内容已被抹成空格的源码文本。 */
    private record SourceFile(String path, String raw, String masked, List<Literal> literals, List<Integer> starts) {

        int lineOf(int offset) {
            int line = 1;
            for (int index = 0; index < offset && index < raw.length(); index++) {
                if (raw.charAt(index) == '\n') {
                    line++;
                }
            }
            return line;
        }
    }

    /** 一处字符串字面量：起止偏移与解码后的值。 */
    private record Literal(int start, int end, String value) {
    }

    /** 对账入口。{@code repoRoot} 是仓库根（含 {@code docs/} 与 {@code src/} 的那一层）。 */
    public static Report run(Path repoRoot) throws IOException {
        Path root = repoRoot.toAbsolutePath().normalize();
        Report report = new Report();
        Set<String> registered = readRegistration(root, report);
        Map<String, String> refusalValues = constantValues(root.resolve(refusalsFile), "Refusals", report);
        Set<String> gapValues = enumConstants(root.resolve(gapCodesFile), "CapabilityGapCodes.Code", report);
        Map<String, String> eventValues = constantValues(root.resolve(eventCodesFile), "EventCodes", report);
        // 宿主诊断码表是第四张表：有它就把里面的值算「已登记」，没有就把这件事写出来，不许假装这张表不存在。
        Map<String, String> hostValues = Files.isRegularFile(root.resolve(hostCodesFile))
                ? constantValues(root.resolve(hostCodesFile), "HostCodes", report)
                : absentHostCodes(report);
        // 注入记录表码是第三族（不进 tally、不进通过率分母），与拒绝码表并列而不是被登记进去的那一半。
        Map<String, String> ledgerValues = Files.isRegularFile(root.resolve(ledgerCodesFile))
                ? constantValues(root.resolve(ledgerCodesFile), "LedgerCodes", report)
                : absentLedgerCodes(report);
        report.registeredCodes = registered.size();
        Set<String> refusalCodes = new TreeSet<>(registered);
        refusalCodes.removeAll(report.crashMarked);
        report.refusalConstants = new TreeSet<>(refusalValues.values()).size();
        report.gapConstants = gapValues.size();
        report.ledgerConstants = ledgerValues.size();

        Set<String> declaredValues = new TreeSet<>();
        declaredValues.addAll(refusalValues.values());
        declaredValues.addAll(gapValues);
        Map<String, String> constantNameOfValue = new HashMap<>();
        refusalValues.forEach((name, value) -> constantNameOfValue.putIfAbsent(value, "Refusals." + name));

        Set<String> eventSet = new TreeSet<>(eventValues.values());
        Set<String> ledgerSet = new TreeSet<>(ledgerValues.values());
        // 跨版本四档码表（TierCodes / XVersionCodes）是独立家族，不进拒绝码表；
        // 但它们的常量也会被当作「码」传给 Rejected 一类结果类型，算已声明才不会被报成未登记。
        Set<String> tierValues = new TreeSet<>();
        for (String tierFile : List.of(
                "src/main/java/dev/unimute/preflight/version/TierCodes.java",
                "src/main/java/dev/unimute/preflight/version/XVersionCodes.java",
                "src/main/java/dev/unimute/inject/surface/InjectionPointSurface.java",
                "src/main/java/dev/unimute/inject/surface/InjectionPointLanding.java",
                "src/main/java/dev/unimute/inject/surface/InjectionPointCrossVersion.java")) {
            if (Files.isRegularFile(root.resolve(tierFile))) {
                tierValues.addAll(constantValues(root.resolve(tierFile), "TierCodes", report).values());
            }
        }
        checkTablesLineUp(registered, declaredValues, new TreeSet<>(hostValues.values()), eventSet, ledgerSet, report);

        List<SourceFile> mainFiles = readTree(root.resolve("src/main/java"), report);
        List<SourceFile> testFiles = readTree(root.resolve("src/test/java"), report);
        report.mainFiles = mainFiles.size();
        report.testFiles = testFiles.size();

        Map<String, Set<String>> codeConstantCandidates = new TreeMap<>();
        for (SourceFile file : mainFiles) {
            collectCodeConstants(file, codeConstantCandidates);
        }
        // 同名常量在不同类里可以有不同的值：只有「所有声明都指向同一个值」才拿来解析，
        // 否则按「判不出来」跳过——用一个猜出来的值报差异，比漏报更糟。
        Map<String, String> codeConstants = new TreeMap<>();
        codeConstantCandidates.forEach((name, values) -> {
            if (values.size() == 1) {
                codeConstants.put(name, values.iterator().next());
            }
        });
        Map<String, Integer> mainReferences = new HashMap<>();
        Map<String, Integer> testReferences = new HashMap<>();
        Map<String, String> firstTestSite = new HashMap<>();
        for (SourceFile file : mainFiles) {
            if (bookkeeping.contains(file.path())) {
                continue;
            }
            countReferences(file, mainReferences, null, refusalValues, gapValues);
            collectBareLiterals(file, refusalCodes, declaredValues, constantNameOfValue, gapValues, report);
            collectDuplicateDefinitions(file, refusalCodes, declaredValues, report);
            collectUnregisteredEmissions(
                    file, refusalCodes, declaredValues, eventSet, ledgerSet, hostValues, tierValues,
                    codeConstants, report);
        }
        for (SourceFile file : testFiles) {
            countReferences(file, testReferences, firstTestSite, refusalValues, gapValues);
        }

        Set<String> notRefusalJudgements = new TreeSet<>(hostValues.keySet());
        notRefusalJudgements.addAll(bootCodes());
        for (String code : refusalCodes) {
            if (notRefusalJudgements.contains(code)) {
                // 崩溃族/引导链族不进「拒绝判决」的产出点判据：它们的产出点是各自的表与运行期自报，
                // 不是拒绝行。把它们算进来会把「登记了但没抛拒绝」记成缺陷。
                continue;
            }
            int productReferences = mainReferences.getOrDefault(code, 0);
            int testHits = testReferences.getOrDefault(code, 0);
            if (productReferences == 0) {
                if (testHits > 0) {
                    report.testOnly.add(new Finding(
                            code,
                            firstTestSite.getOrDefault(code, "src/test/java"),
                            "登记了，但产品代码从不产出它；只在测试里出现（" + testHits + " 处）",
                            "给产品接一个产出点；若它只是测试夹具，按裁定改测试或删登记（待裁定）"));
                } else {
                    report.noProductionPoint.add(new Finding(
                            code,
                            registrationFile,
                            "登记了，但产品代码从不产出它（只出现在码表/标签表/归因表里）",
                            "补产出点，或删登记并说明为什么这条码不该存在（待裁定）"));
                }
            }
        }

        report.violations.sort(Comparator.naturalOrder());
        report.noProductionPoint.sort(Finding.ORDER);
        report.testOnly.sort(Finding.ORDER);
        report.bareLiterals.sort(Finding.ORDER);
        report.unregisteredProduction.sort(Finding.ORDER);
        report.provisional.addAll(applicableProvisional(refusalCodes));
        report.violations.addAll(provisionalProblems(report.provisional, refusalCodes));
        report.violations.sort(Comparator.naturalOrder());
        return report;
    }

    /**
     * 只取**这棵树里确实登记过**的 provisional 条目。
     *
     * <p>为什么按表过滤而不是一律报违规：夹具树只复制了它要验的那几个码，`DECLARE_SCHEMA_UNSUPPORTED` 在那种树上
     * 本来就不存在——把「它不在这棵树上」判成违规，等于让每一棵夹具树都替真实仓库的登记情况背锅。
     * 「标了码表里没有的码必须违规」这条判据仍然在：它由 {@link #provisionalProblems} 承担（那条函数不看树），
     * 真实仓库上「它必须已登记」由 {@code CodeTableProvisionalSectionTest} 钉住。
     */
    static List<Provisional> applicableProvisional(Set<String> registeredCodes) {
        List<Provisional> applicable = new ArrayList<>();
        for (Provisional entry : PROVISIONAL) {
            if (registeredCodes.contains(entry.code())) {
                applicable.add(entry);
            }
        }
        return applicable;
    }

    /**
     * 一条「按设计今天不可达」的码：**必须**写明为什么不可达、什么条件下会变得可达。
     *
     * <p>这不是白名单的换名：白名单让条目从闸门里消失，这里条目<b>照旧出现在输出里</b>，只是被单列成一节，
     * 并且两个字段任一为空都会变成违规——「暂时看不见」和「不用再管」是两件事，这套字段就是为了让它们不可互换。
     */
    public record Provisional(String code, String reason, String reachableWhen) {}

    /**
     * 登记在册的 provisional 码。**加一条就要写满两个字段**，否则审计/守卫会红。
     *
     * <p>{@code DECLARE_SCHEMA_UNSUPPORTED} 的对象是我们自己出的包格式（{@code META-INF/unimute/*.json} 的
     * {@code declare.umirVersion}），第三方制品不会带这个前缀 ⇒ 在任何真实制品上不可达。它属于「我们内部契约
     * 的代际差」，按缺口记会污染缺口栏（那一栏的目标是归零），所以在这里单独表态，而不是塞进缺口码表。
     */
    public static final List<Provisional> PROVISIONAL = List.of(
            new Provisional(
                    dev.unimute.failure.Refusals.DECLARE_SCHEMA_UNSUPPORTED,
                    "对象是加载器自己出的包格式（META-INF/unimute/*.json 的 declare.umirVersion）：第三方制品不会带这个前缀，"
                            + "所以它在任何真实制品上不可达；它是内部契约的代际差，不是缺口。",
                    "加载器第一次对外发布原生包格式、允许第三方按它打包（届时 declare.umirVersion 会成为第三方可写的字段）"));

    /**
     * provisional 条目的自检：码必须已登记、两个字段必须非空。**返回的就是违规**，由 {@link #run} 并进报告。
     *
     * <p>为什么要判「码已登记」：一条 provisional 但码表里没有的条目，会让「已知不可达」看起来被记过账，
     * 实际上那个码根本不存在——比不标更糟。
     */
    static List<String> provisionalProblems(List<Provisional> entries, Set<String> registeredCodes) {
        List<String> problems = new ArrayList<>();
        for (Provisional entry : entries) {
            if (!registeredCodes.contains(entry.code())) {
                problems.add("[provisional] " + entry.code() + " 不在拒绝码表里：临时代态也必须先是登记过的码");
            }
            if (entry.reason() == null || entry.reason().isBlank()) {
                problems.add("[provisional] " + entry.code() + " 没写 reason：说不清「为什么今天不可达」就等于白名单");
            }
            if (entry.reachableWhen() == null || entry.reachableWhen().isBlank()) {
                problems.add("[provisional] " + entry.code() + " 没写 reachableWhen："
                        + "说不清「什么条件下会变可达」这条就永远不会被重新审视");
            }
        }
        return problems;
    }

    private static Set<String> readRegistration(Path root, Report report) throws IOException {
        String payload = Files.readString(root.resolve(registrationFile), StandardCharsets.UTF_8);
        Set<String> codes = new TreeSet<>();
        for (String line : payload.split("\\n", -1)) {
            Matcher matcher = registrationEntry.matcher(line);
            if (!matcher.find()) {
                continue;
            }
            // 台账族（kind=ledger）来自 LedgerCodes，不在这张表的拒绝/缺口常量里对账——
            // 它由 ledgerSet 那一侧核。把它算进 registered 会让「三张表对不上」天天报，
            // 而真正的问题（拒绝码表少了一条）就藏在那片噪声里。
            if (line.contains("\"kind\": \"ledger\"")) {
                continue;
            }
            codes.add(matcher.group(1));
            if (line.contains("\"crashMarker\": true")) {
                report.crashMarked.add(matcher.group(1));
            }
        }
        if (codes.isEmpty()) {
            report.violations.add(registrationFile + " 里一条 {\"code\": …} 登记都没解析到："
                    + "整份对账无从谈起（不是「零差异」，是「没读进来」）");
        }
        if (!payload.contains("\"entries\"")) {
            report.violations.add(registrationFile + " 缺 entries 字段：码表形态变了，先修读取再谈对账");
        }
        return codes;
    }

    /**
     * 仓库里没有 {@code HostCodes}（第四张表）时：**说一句「这张表不在」，然后按空表继续**。
     *
     * <p>为什么不直接跳过：跳过的话，少了整张表这件事在输出里看不出来，读的人会以为「三类为零 = 一切都对」。
     * 也不记成违规：一个确实没有这张表的仓库（例如夹具树）不该被判成坏的；违规只留给「有表但对不上」。
     */
    private static Map<String, String> absentHostCodes(Report report) {
        report.notes.add(hostCodesFile + " 不在仓库里：本次按「没有宿主诊断表」对账，"
                + "那张表里的码若在产出点出现，会被算成三类（不是漏报，是这张表读不到）");
        return Map.of();
    }

    /**
     * 仓库里没有 {@code LedgerCodes} 时照旧说一句，然后按空表继续。
     *
     * <p>为什么值得单写一条：这张表存在时，它让一百多条记录码不再是「拒绝码产出点没登记」；
     * 它读不到时，那一百多条会全部变成假的「三类」，读的人会以为记录码忘了登记进拒绝表——
     * 那是把两族码合成一族的错，比漏报一条更贵。所以「读不到」必须自己说出来。
     */
    private static Map<String, String> absentLedgerCodes(Report report) {
        report.notes.add(ledgerCodesFile + " 不在仓库里：本次按「没有台账码表」对账，"
                + "台账码在产出点出现时会被算成三类（不是漏报，是这张表读不到）");
        return Map.of();
    }

    /** 常量声明：{@code public static final String NAME = "NAME";}，别名 {@code = OTHER;} 递归解析。 */
    private static Map<String, String> constantValues(Path file, String owner, Report report) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        Map<String, String> direct = new LinkedHashMap<>();
        Map<String, String> aliases = new LinkedHashMap<>();
        Matcher matcher = constantDeclaration.matcher(text);
        while (matcher.find()) {
            if (matcher.group(2) != null) {
                direct.put(matcher.group(1), matcher.group(2));
            } else {
                aliases.put(matcher.group(1), matcher.group(3));
            }
        }
        Map<String, String> values = new LinkedHashMap<>(direct);
        for (String name : aliases.keySet()) {
            values.put(name, resolveAlias(name, direct, aliases, report, owner));
        }
        return values;
    }

    private static String resolveAlias(
            String name, Map<String, String> direct, Map<String, String> aliases, Report report, String owner) {
        Set<String> seen = new TreeSet<>();
        String current = name;
        seen.add(current);
        while (aliases.containsKey(current)) {
            current = aliases.get(current);
            if (!seen.add(current)) {
                throw new IllegalStateException(owner + " 的常量别名成环：" + String.join(" -> ", seen)
                        + "（继续解析只会给出一个编出来的值，所以停在这里）");
            }
        }
        if (!direct.containsKey(current)) {
            throw new IllegalStateException(owner + " 的常量别名指向未声明的名字：" + name + " -> " + current);
        }
        return direct.get(current);
    }

    /** 缺口码在 {@code public enum Code { … }} 里，常量名就是码名。 */
    private static Set<String> enumConstants(Path file, String owner, Report report) throws IOException {
        SourceFile source = read(file);
        int start = source.masked().indexOf("public enum Code {");
        if (start < 0) {
            report.violations.add(owner + " 里找不到 public enum Code：缺口码的常量来源读不到了");
            return new TreeSet<>();
        }
        int open = source.masked().indexOf('{', start);
        int depth = 0;
        int close = -1;
        for (int index = open; index < source.masked().length(); index++) {
            char current = source.masked().charAt(index);
            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    close = index;
                    break;
                }
            }
        }
        if (close < 0) {
            report.violations.add(owner + " 的 public enum Code 括号不成对：读不完这块声明，不许当成零条");
            return new TreeSet<>();
        }
        String body = source.masked().substring(open + 1, close);
        int constantsEnd = body.indexOf(';');
        String constants = constantsEnd < 0 ? body : body.substring(0, constantsEnd + 1);
        Set<String> names = new TreeSet<>();
        Matcher matcher = enumConstant.matcher(constants);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        if (names.isEmpty()) {
            report.violations.add(owner + " 里一条枚举常量都没解析到：缺口码一张表就此消失，比报错更糟");
        }
        return names;
    }

    /** 三张表之间的形态违规（不进三类，直接阻塞）。 */
    /** 引导链那一族的码名（枚举常量名即码名）：与拒绝码同族，声明处是 {@code boot/BootCode}。 */
    private static Set<String> bootCodes() {
        Set<String> codes = new TreeSet<>();
        for (dev.unimute.boot.BootCode code : dev.unimute.boot.BootCode.values()) {
            codes.add(code.name());
        }
        return codes;
    }

    private static void checkTablesLineUp(
            Set<String> registered,
            Set<String> declaredValues,
            Set<String> hostValues,
            Set<String> eventValues,
            Set<String> ledgerValues,
            Report report) {
        for (String event : eventValues) {
            if (registered.contains(event)) {
                report.violations.add("事件码 " + event + " 出现在拒绝码表 " + registrationFile
                        + " 里：记账事件码不许进拒绝码表（它会把通过率的分母判死）");
            }
        }
        for (String ledger : ledgerValues) {
            if (registered.contains(ledger) && !declaredValues.contains(ledger)) {
                report.violations.add("台账码 " + ledger + " 出现在拒绝码表 " + registrationFile
                        + " 里：注入台账码是第三族（不进 tally、不进通过率分母），登记进拒绝表会多算一次拒绝");
            }
        }
        for (String code : registered) {
            // 声明处有四张表：拒绝码、缺口码、宿主诊断码（崩溃族）、引导链码，以及记录码（它按定义不进
            // 拒绝表，由上面那条单独判）。导出面收进崩溃族与引导链之后，它们各自的表就是声明处。
            if (!declaredValues.contains(code) && !hostValues.contains(code)
                    && !ledgerValues.contains(code) && !bootCodes().contains(code)) {
                report.violations.add(
                        "登记项 " + code + " 在本仓库没有对应的常量声明（Refusals / CapabilityGapCodes / HostCodes / LedgerCodes）");
            }
        }
        for (String code : declaredValues) {
            if (!registered.contains(code)) {
                report.violations.add("常量 " + code + " 有声明但没登记进 " + registrationFile);
            }
        }
    }

    private static List<SourceFile> readTree(Path root, Report report) throws IOException {
        List<SourceFile> files = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            report.violations.add("源码目录不存在：" + root + "（数不清就报「数不清」，不许当成零条）");
            return files;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            List<Path> java = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .sorted()
                    .toList();
            for (Path path : java) {
                SourceFile file = read(path);
                files.add(new SourceFile(
                        relativeToRepo(root, path), file.raw(), file.masked(), file.literals(), file.starts()));
            }
        }
        return files;
    }

    private static String relativeToRepo(Path treeRoot, Path file) {
        String absolute = file.toAbsolutePath().normalize().toString().replace('\\', '/');
        int marker = absolute.indexOf("/src/");
        return marker < 0 ? absolute : absolute.substring(marker + 1);
    }

    private static SourceFile read(Path file) throws IOException {
        String raw = Files.readString(file, StandardCharsets.UTF_8);
        StringBuilder masked = new StringBuilder(raw.length());
        List<Literal> literals = new ArrayList<>();
        int index = 0;
        while (index < raw.length()) {
            char current = raw.charAt(index);
            if (current == '/' && index + 1 < raw.length() && raw.charAt(index + 1) == '/') {
                int end = raw.indexOf('\n', index);
                int stop = end < 0 ? raw.length() : end;
                masked.append(blank(raw, index, stop));
                index = stop;
            } else if (current == '/' && index + 1 < raw.length() && raw.charAt(index + 1) == '*') {
                int end = raw.indexOf("*/", index + 2);
                int stop = end < 0 ? raw.length() : end + 2;
                masked.append(blank(raw, index, stop));
                index = stop;
            } else if (current == '"') {
                boolean textBlock = index + 2 < raw.length()
                        && raw.charAt(index + 1) == '"'
                        && raw.charAt(index + 2) == '"';
                String delimiter = textBlock ? "\"\"\"" : "\"";
                int valueStart = index + delimiter.length();
                int end = valueStart;
                while (end < raw.length() && !raw.startsWith(delimiter, end)) {
                    end += raw.charAt(end) == '\\' && !textBlock ? 2 : 1;
                }
                int stop = Math.min(raw.length(), end + delimiter.length());
                literals.add(new Literal(index, stop, raw.substring(valueStart, Math.min(end, raw.length()))));
                masked.append(blank(raw, index, stop));
                index = stop;
            } else if (current == '\'') {
                int end = index + 1;
                while (end < raw.length() && raw.charAt(end) != '\'') {
                    end += raw.charAt(end) == '\\' ? 2 : 1;
                }
                int stop = Math.min(raw.length(), end + 1);
                masked.append(blank(raw, index, stop));
                index = stop;
            } else {
                masked.append(current);
                index++;
            }
        }
        List<Integer> starts = new ArrayList<>(literals.size());
        for (Literal literal : literals) {
            starts.add(literal.start());
        }
        return new SourceFile(file.toString(), raw, masked.toString(), literals, starts);
    }

    /** 与原文字符数等长：注释与字符串内容抹成空格，换行保留（行号按原文算，不按这里算）。 */
    private static String blank(String raw, int from, int to) {
        StringBuilder blanked = new StringBuilder(to - from);
        for (int index = from; index < to; index++) {
            blanked.append(raw.charAt(index) == '\n' ? '\n' : ' ');
        }
        return blanked.toString();
    }

    /**
     * 数这个文件里对每个码的引用，按<b>常量所属命名空间</b>归到码值上：
     *
     * <ul>
     *   <li>{@code Refusals.X} 归到 X 的值——别名（{@code MIXIN_SLICE_UNSUPPORTED} 印 {@code MIXIN_SLICE_MALFORMED}）
     *       必须按值算，否则一个真产出点会被记成「有码无产出」；</li>
     *   <li>{@code CapabilityGapCodes.Code.X} / {@code Code.X} 归到缺口码名；</li>
     *   <li>字面量按值归；裸标识符只在名字不引起两表歧义时归（同一个名字同时是拒绝码别名与缺口码时跳过，
     *       交给带限定名的两轮去数）。</li>
     * </ul>
     */
    private static void countReferences(
            SourceFile file,
            Map<String, Integer> counts,
            Map<String, String> firstSite,
            Map<String, String> refusalValues,
            Set<String> gapValues) {
        Matcher qualifiedRefusal = refusalReference.matcher(file.masked());
        while (qualifiedRefusal.find()) {
            String name = qualifiedRefusal.group(1);
            if (refusalValues.containsKey(name)) {
                credit(counts, firstSite, file, qualifiedRefusal.start(), refusalValues.get(name));
            }
        }
        Matcher qualifiedGap = gapReference.matcher(file.masked());
        while (qualifiedGap.find()) {
            String name = qualifiedGap.group(1);
            if (gapValues.contains(name)) {
                credit(counts, firstSite, file, qualifiedGap.start(), name);
            }
        }
        Matcher qualifiedHost = hostReference.matcher(file.masked());
        while (qualifiedHost.find()) {
            String name = qualifiedHost.group(1);
            credit(counts, firstSite, file, qualifiedHost.start(), name);
        }
        Matcher bare = identifier.matcher(file.masked());
        while (bare.find()) {
            String name = bare.group();
            if (bare.start() > 0 && file.masked().charAt(bare.start() - 1) == '.') {
                continue;
            }
            boolean refusal = refusalValues.containsKey(name);
            boolean gap = gapValues.contains(name);
            if (refusal && !gap) {
                credit(counts, firstSite, file, bare.start(), refusalValues.get(name));
            } else if (gap && !refusal) {
                credit(counts, firstSite, file, bare.start(), name);
            }
        }
        for (Literal literal : file.literals()) {
            boolean known = refusalValues.containsValue(literal.value()) || gapValues.contains(literal.value());
            if (known) {
                credit(counts, firstSite, file, literal.start(), literal.value());
            }
        }
    }

    private static void credit(
            Map<String, Integer> counts, Map<String, String> firstSite, SourceFile file, int offset, String code) {
        counts.merge(code, 1, Integer::sum);
        if (firstSite != null) {
            firstSite.putIfAbsent(code, file.path() + ":" + file.lineOf(offset));
        }
    }

    /** 二类：产出点写了裸字符串，而它有常量可用。 */
    private static void collectBareLiterals(
            SourceFile file,
            Set<String> registered,
            Set<String> declared,
            Map<String, String> constantNameOfValue,
            Set<String> gapValues,
            Report report) {
        Set<Integer> reported = new TreeSet<>();
        for (Literal literal : file.literals()) {
            String value = literal.value();
            boolean known = registered.contains(value) || declared.contains(value);
            if (!known || isDeclarationInitializer(file, literal) || !reported.add(literal.start())) {
                continue;
            }
            String constant = constantNameOfValue.getOrDefault(value, "CapabilityGapCodes.Code." + value + ".code()");
            if (!constantNameOfValue.containsKey(value) && !gapValues.contains(value)) {
                constant = "（无常量可用：先登记并声明常量）";
            }
            report.bareLiterals.add(new Finding(
                    value,
                    file.path() + ":" + file.lineOf(literal.start()),
                    "产出点写的是裸字符串，没引用常量",
                    "机械改成引用 " + constant));
        }
    }

    /**
     * 同一枚码的<b>第二处定义</b>：{@code static final String X = "REGISTERED_CODE";} 写在码表之外。
     *
     * <p>为什么单列一条：这类声明在语法上是「有声明」，于是裸串检查（只看产出点实参）与三类检查
     * （只看拒绝汇实参）都看不见它；但它把码串复制到了第二个地方——改码表时只改一处，两处就开始漂移。
     * {@code preflight/host/MappingTables#ABSENT_CODE} 就是这样躺了很久：产品一直在抛
     * {@code MAPPING_TABLE_ABSENT}，而码表里根本没有这个名字。
     */
    private static void collectDuplicateDefinitions(
            SourceFile file, Set<String> registered, Set<String> declared, Report report) {
        for (Literal literal : file.literals()) {
            String value = literal.value();
            if (!registered.contains(value) && !declared.contains(value)) {
                continue;
            }
            if (!isDeclarationInitializer(file, literal)) {
                continue;
            }
            report.bareLiterals.add(new Finding(
                    value,
                    file.path() + ":" + file.lineOf(literal.start()),
                    "码串在码表之外又定义了一遍（同一个码两处定义）",
                    "改成引用码表里的常量（Refusals.X / CapabilityGapCodes.Code.X.code()），别把码串抄第二份"));
        }
    }

    /** 收集「值为码名」的常量声明（{@code static final String X = "SOME_CODE";}）。 */
    private static void collectCodeConstants(SourceFile file, Map<String, Set<String>> into) {
        Matcher matcher = codeConstant.matcher(file.raw());
        while (matcher.find()) {
            into.computeIfAbsent(matcher.group(1), name -> new TreeSet<>()).add(matcher.group(2));
        }
    }

    /**
     * 三类：拒绝汇实参位置上的码，既没登记也没常量声明。
     *
     * <p>两种实参都要看：字面量（{@code refuse(…, "SOME_CODE", …)}）与<b>本地常量</b>
     * （{@code refuse(…, CODE_ENTRY_PATH_ESCAPES, …)}）。只看字面量会漏掉一整类——{@code convert/SourceJar}
     * 把五个码写成自己类里的常量，值一个都不在码表里，而白纸黑字上它们是「有声明」的。
     */
    private static void collectUnregisteredEmissions(
            SourceFile file,
            Set<String> registered,
            Set<String> declared,
            Set<String> eventValues,
            Set<String> ledgerValues,
            Map<String, String> hostValues,
            Set<String> tierValues,
            Map<String, String> codeConstants,
            Report report) {
        Set<String> knownCodes = new TreeSet<>();
        knownCodes.addAll(registered);
        knownCodes.addAll(declared);
        knownCodes.addAll(eventValues);
        knownCodes.addAll(ledgerValues);
        knownCodes.addAll(hostValues.values());
        knownCodes.addAll(tierValues);
        Set<Integer> seen = new TreeSet<>();
        Matcher matcher = call.matcher(file.masked());
        while (matcher.find()) {
            if (!refusalFunnel.matcher(matcher.group(1)).matches()) {
                continue;
            }
            int open = matcher.end() - 1;
            int close = matchingParen(file.masked(), open);
            int from = lowerBound(file.starts(), open);
            for (int index = from; index < file.literals().size(); index++) {
                Literal literal = file.literals().get(index);
                if (literal.start() > close) {
                    break;
                }
                String value = literal.value();
                if (!codeShape.matcher(value).matches() || knownCodes.contains(value) || !seen.add(literal.start())) {
                    continue;
                }
                report.unregisteredProduction.add(new Finding(
                        value,
                        file.path() + ":" + file.lineOf(literal.start()),
                        "拒绝汇在抛它，但码表里没有这一条登记（也没有常量声明）",
                        "补登记到 docs/refusal-codes.json + 在常量类里加常量 + 产出点改引用常量（待裁定）"));
            }
            Matcher identifiers = identifier.matcher(file.masked().substring(open, close));
            while (identifiers.find()) {
                String name = identifiers.group();
                String value = codeConstants.getOrDefault(name, "");
                if (!codeShape.matcher(value).matches()) {
                    continue;
                }
                // 只认「码参数」，不认拼进人话里的常量：`… + SETTING_ENVIRONMENT + …` 里的那个变量
                // 值是环境变量名（UNIMUTE_MOD_MAPPINGS），不是码。判据按形态——紧挨 `+` 的标识符在拼串。
                if (isConcatenated(file.masked(), open + identifiers.start(), open + identifiers.end())) {
                    continue;
                }
                if (knownCodes.contains(value) || !seen.add(open + identifiers.start())) {
                    continue;
                }
                report.unregisteredProduction.add(new Finding(
                        value,
                        file.path() + ":" + file.lineOf(open + identifiers.start()),
                        "拒绝汇在抛常量 " + name + "，而它的值不在码表里（也没有常量声明）",
                        "补登记到 docs/refusal-codes.json + 在常量类里加常量 + 产出点改引用常量（待裁定）"));
            }
        }
    }

    /**
     * 这个字面量是不是它自己的常量声明（{@code public static final String X = "X";}）。
     *
     * <p>声明不是产出点，这条判据按语法形态认，不按文件名清单认：{@code LedgerCodes}、
     * {@code HostCodes}、{@code inject/at/AccessTransformerCodes} 都是「同一个码的另一个声明点」，
     * 按文件清单豁免会让新加的声明文件重新变成假差异，而按形态认得住。
     */
    private static boolean isDeclarationInitializer(SourceFile file, Literal literal) {
        int from = Math.max(0, literal.start() - 300);
        String prefix = file.masked().substring(from, literal.start());
        String suffix = file.masked().substring(literal.end(), Math.min(file.masked().length(), literal.end() + 8));
        return declarationPrefix.matcher(prefix).find() && declarationSuffix.matcher(suffix).find();
    }

    /**
     * 这个标识符是不是被拼进了字符串（{@code … + IDENT + …}）。
     *
     * <p>为什么需要这一条：拒绝汇的实参里常有一段人话，例如
     * {@code refuse(code, "模板 … " + SETTING_ENVIRONMENT + " 都没有给 …")}。那里的常量值是
     * <b>环境变量名</b>（{@code UNIMUTE_MOD_MAPPINGS}），形态恰好也是大写加下划线，于是被算成
     * 「拒绝汇在抛一个没登记的码」。假缺口比真缺口更贵：它会让人去给一个环境变量名补登记。
     * 判据按形态认——紧挨 {@code +} 的标识符在拼串，不是码参数。
     */
    private static boolean isConcatenated(String masked, int start, int end) {
        int before = start - 1;
        while (before >= 0 && Character.isWhitespace(masked.charAt(before))) {
            before--;
        }
        int after = end;
        while (after < masked.length() && Character.isWhitespace(masked.charAt(after))) {
            after++;
        }
        boolean plusBefore = before >= 0 && masked.charAt(before) == '+';
        boolean plusAfter = after < masked.length() && masked.charAt(after) == '+';
        return plusBefore || plusAfter;
    }

    private static int matchingParen(String masked, int open) {
        int depth = 0;
        for (int index = open; index < masked.length(); index++) {
            char current = masked.charAt(index);
            if (current == '(') {
                depth++;
            } else if (current == ')') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }
        return masked.length();
    }

    private static int lowerBound(List<Integer> sorted, int value) {
        int low = 0;
        int high = sorted.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (sorted.get(middle) < value) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** 人读的一行一条：码 / 来源 / 问题 / 处置。 */
    public static void write(PrintWriter out, Report report) {
        out.println("码表对账：docs/refusal-codes.json ↔ failure/Refusals.java ↔ failure/CapabilityGapCodes.java"
                + "（EventCodes 另表，只查混入）");
        out.println("登记 " + report.registeredCodes + " 条；常量声明 " + (report.refusalConstants + report.gapConstants)
                + " 条（拒绝 " + report.refusalConstants + " / 缺口 " + report.gapConstants + "）；"
                + "台账码 " + report.ledgerConstants + " 条（第三族，不进拒绝码表）；"
                + "扫描 src/main/java " + report.mainFiles + " 个文件、src/test/java " + report.testFiles + " 个文件");
        out.println();
        out.println("内部崩溃标记 " + report.crashMarked.size() + " 条（不算拒绝码，不参与下列三类）："
                + String.join(" ", report.crashMarked));
        out.println();
        for (String note : report.notes) {
            out.println("[说明] " + note);
        }
        out.println();
        out.println("[违规] " + report.violations.size() + " 条");
        report.violations.forEach(violation -> out.println("  " + violation));
        out.println();
        printFindings(out, "[一类] 有码无产出点（登记了，产品从不抛）", report.noProductionPoint);
        printFindings(out, "[一类] 只在测试里出现（登记了，产品从不抛）", report.testOnly);
        printFindings(out, "[二类] 产出点用裸字符串（没引用常量）", report.bareLiterals);
        printFindings(out, "[三类] 产出点有、登记缺失", report.unregisteredProduction);
        out.println("[provisional] 按设计今天不可达（单列，不进上面三类）：" + report.provisional.size() + " 条");
        for (Provisional entry : report.provisional) {
            out.println("  " + entry.code());
            out.println("    reason: " + entry.reason());
            out.println("    reachableWhen: " + entry.reachableWhen());
        }
        out.println();
        out.println("合计：一类 " + (report.noProductionPoint.size() + report.testOnly.size())
                + " 条 / 二类 " + report.bareLiterals.size()
                + " 条 / 三类 " + report.unregisteredProduction.size()
                + " 条；违规 " + report.violations.size() + " 条");
        out.flush();
    }

    private static void printFindings(PrintWriter out, String title, List<Finding> findings) {
        out.println(title + "：" + findings.size() + " 条");
        for (Finding finding : findings) {
            out.println("  " + finding.code() + " | " + finding.source() + " | " + finding.problem()
                    + " | " + finding.disposition());
        }
        out.println();
    }

    /**
     * 命令行入口：{@code --repo <仓库根>}（缺省当前目录）。
     *
     * <p>退出码：0 = 三处对上；1 = 有差异或违规（明细在输出里）；2 = 用法错。
     */
    public static void main(String[] args) throws IOException {
        Path root = dev.unimute.paths.RepositoryRoot
                .require("contracts/clauses.json", "CODE_TABLE_ROOT_ABSENT", "码表与文档三处对账").root();
        int index = 0;
        while (index < args.length) {
            if ("--repo".equals(args[index]) && index + 1 < args.length) {
                root = Path.of(args[index + 1]).toAbsolutePath().normalize();
                index += 2;
            } else if ("--help".equals(args[index])) {
                PrintWriter help = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
                help.println("用法：java --source 21 src/main/java/dev/unimute/failure/CodeTableReconciliation.java"
                        + " [--repo <仓库根>]");
                help.println("退出码：0 三处对上 / 1 有差异 / 2 用法错");
                help.flush();
                return;
            } else {
                System.err.println("EXIT_USAGE 看不懂的参数：" + args[index] + "（用法见 --help）");
                System.exit(2);
                return;
            }
        }
        if (!Files.isRegularFile(root.resolve(registrationFile))) {
            System.err.println("EXIT_USAGE 这不是仓库根（缺 " + registrationFile + "）：" + root);
            System.exit(2);
            return;
        }
        PrintWriter out = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        Report report = run(root);
        write(out, report);
        if (!report.clean()) {
            System.exit(1);
        }
    }
}
