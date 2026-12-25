package dev.unimute.preflight.version;

import dev.unimute.preflight.host.MappingTables;
import dev.unimute.preflight.host.PurposeMaps;
import dev.unimute.preflight.host.VersionBucket;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 判定入口：一件制品 + 一个目标版本 → 三条结论（CALLS / MODIFIES / TARGETS），带码、带证据、进台账。
 *
 * <pre>
 *   xver --artifact &lt;jar&gt; --target &lt;versionKey&gt; --namespace &lt;ns&gt; --tables &lt;dir&gt; [--out &lt;json&gt;]
 * </pre>
 *
 * <p>三条口径写死在参数上：
 *
 * <ol>
 *   <li>{@code --target} 是**不透明的版本键**，本入口不解析它。`26.1`、`1.21.1`、`1.20.1` 走的是同一段代码，
 *       唯一的差别是取到哪张表——这就是「版本是数据，不是分支」；</li>
 *   <li>{@code --namespace} 是制品字节码的那套写法（{@code intermediary} / {@code mojmap}）。
 *       它由调用方给，不由本入口猜：格式判定归转换层（{@code LoaderClaims}），这里再判一次就是两个入口；</li>
 *   <li>退出码与仓库既有约定一致：{@code 0} 判定完成（结论本身可以是任何一条）、{@code 1} 带码中止、
 *       {@code 2} 参数错。**中止不等于判定失败**：表缺了就中止，不产出任何「不存在」的结论。</li>
 * </ol>
 */
public final class XVersionMain {

    private static final int EXIT_JUDGED = 0;
    private static final int EXIT_ABORTED = 1;
    private static final int EXIT_USAGE = 2;

    private XVersionMain() {}

    /**
     * 读符号表目录，并把「有几张表只是声明过、并不随仓」印出来。
     *
     * <p>为什么要在每次判定开头说这一句：缺席的表会让某几个版本的回答变成中止，而中止的**原因**只有这一处
     * 说得出来。不印的话，读日志的人只会看到「1.14 没有表」，然后以为是上游那一版不存在符号表。
     */
    private static VersionTables loadTables(Path tables) throws IOException {
        VersionTables loaded = VersionTables.load(tables);
        if (!loaded.absentTables().isEmpty()) {
            List<String> absent = List.copyOf(loaded.absentTables().keySet());
            List<String> shown = absent.subList(0, Math.min(6, absent.size()));
            System.out.println("xver-tables shipped=" + loaded.versions().size()
                    + " absent=" + absent.size() + " absent-tables=" + shown
                    + (shown.size() < absent.size() ? "…" : "")
                    + " —— 这些表在清单里声明过、但没随仓（逐条见 manifest.json 的 absent 键）："
                    + "问到它们会中止，不会产出任何「不存在」的结论");
        }
        return loaded;
    }

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /** 供用例与脚本直接调用：不退出 JVM，返回本应使用的退出码。 */
    public static int run(String[] args) {
        Map<String, String> options;
        try {
            options = parse(args);
        } catch (IllegalArgumentException error) {
            return failWith(error.getMessage());
        }
        if (options.containsKey("help")) {
            System.out.println(usage());
            return EXIT_JUDGED;
        }
        if (options.containsKey("renames")) {
            return printRenames(options);
        }
        if (options.containsKey("detect")) {
            return printDetection(options);
        }
        if (options.containsKey("conflict")) {
            return printConflict(options);
        }
        if (options.containsKey("tiers")) {
            return printTiers(options);
        }
        if (options.containsKey("collisions")) {
            return printCollisions(options);
        }
        Path artifact;
        String target;
        String namespace;
        Path tables;
        try {
            artifact = Path.of(required(options, "artifact"));
            target = required(options, "target");
            namespace = required(options, "namespace");
            tables = Path.of(required(options, "tables"));
        } catch (IllegalArgumentException error) {
            return failWith(error.getMessage());
        }
        // 目标版本必须是一个能服务的桶（有档案或有映射表目录）：缺桶就在这里带码停下，
        // 后面一律按该版本读表——拿别的版本的桶放行过，运行期崩，账会记到模组头上。
        try {
            VersionBucket.require(target);
        } catch (VersionBucket.MissingBucket missing) {
            return failWith(XVersionCodes.VERSION_UNSUPPORTED, missing.getMessage());
        }
        VersionTables.Loaded loaded;
        VersionTables tableSet;
        try {
            tableSet = loadTables(tables);
            if (!tableSet.hasTable(target, namespace) && tableSet.hasVersion(target)) {
                return failWith(XVersionCodes.NOT_COMPARABLE_NAMESPACE,
                        "目标 " + target + " 只有 " + tableSet.versions() + " 这些版本的 intermediary 表，"
                                + "而这件制品的字节码是 " + namespace
                                + "：两套名字之间没有投影，照答会把每一条引用都算成不存在");
            }
            loaded = tableSet.table(target, namespace);
        } catch (TableRejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (IOException error) {
            return failWith(XVersionCodes.TABLE_REJECTED, "读符号表目录失败：" + tables + "（" + error + "）");
        }
        // 源侧符号表：只在 --from 给了、且与目标不是同一个版本时才装。
        //
        // 没有它的时候，「目标版本里查不到」只有一种解释——模组写错了；而它其实可能是「我们映射不出」。
        // 两者在报表上是同一个码、同一个归属，责任全落在模组身上，而模组是对的。
        // 缺表时中止而不是猜：两侧都有表才谈得上跨版本比对。
        SymbolTable sourceTable = null;
        String from = options.get("from");
        if (from != null && !from.isBlank() && !from.trim().equals(target.trim())) {
            if (!tableSet.hasTable(from, namespace)) {
                return failWith(XVersionCodes.VERSION_UNSUPPORTED,
                        "源版本 " + from + " 没有可用的 " + namespace + " 符号表：跨版本比对要两侧都有表，"
                                + "缺一侧就中止，不猜");
            }
            try {
                sourceTable = tableSet.table(from, namespace).table();
            } catch (TableRejected rejected) {
                return failWith(rejected.code(), rejected.detail());
            }
        }
        ArtifactScan.Result scan;
        try {
            scan = ArtifactScan.scan(artifact);
        } catch (IOException error) {
            return failWith(XVersionCodes.ARTIFACT_UNREADABLE, artifact + " 读不动（" + error + "）");
        }
        // 台账里记下本次的表materialization（哪张在、哪张只在清单里）：判不出来时读的人要知道
        // 我们的视野是不是少了一张表——这与「这一版没有表」不是一回事。
        Map<String, Object> tableSource = new LinkedHashMap<>(loaded.source());
        tableSource.put("materialization", tableSet.materialization());
        if (sourceTable != null) {
            SymbolTable.Identity identity = sourceTable.identity();
            Map<String, Object> fromBlock = new LinkedHashMap<>();
            fromBlock.put("version", identity.version());
            fromBlock.put("namespace", identity.namespace());
            fromBlock.put("sha256", identity.sha256());
            fromBlock.put("classes", identity.classes());
            fromBlock.put("members", identity.members());
            fromBlock.put("hierarchy", identity.hierarchy() ? "present" : "absent");
            tableSource.put("from", fromBlock);
            tableSource.put("from.line",
                    identity.version() + "/" + identity.namespace() + "@" + identity.sha256().substring(0, 8));
        }
        XVersionReport report = new XVersionReport(
                scan.artifact(),
                scan.sha256(),
                target,
                namespace,
                loaded.table().identity(),
                loaded.table().coverage(),
                tableSource,
                new CompatibilityJudge(loaded.table(), sourceTable).judge(scan),
                scan.nestedJars());
        report.lines().forEach(System.out::println);
        System.out.println(report.summaryLine());
        String out = options.get("out");
        if (out != null) {
            try {
                report.write(Path.of(out));
            } catch (IOException error) {
                return failWith(XVersionCodes.TABLE_REJECTED, "台账写不出去：" + out + "（" + error + "）");
            }
        }
        return EXIT_JUDGED;
    }

    /**
     * 唯一的中止出路：印一行带码的判决并返回中止码。
     *
     * <p>命名带 {@code failWith} 是刻意的：本仓库的静态检查把「catch 里既不抛也不进拒绝汇」判成吞异常，
     * 而这条路径的产物就是那行判决。名字与形态一致，才不用到处加弃权。
     */
    private static int failWith(String code, String detail) {
        System.out.println("xver-abort " + code + " " + abortLabel(code) + " detail=" + detail);
        return EXIT_ABORTED;
    }

    /**
     * 参数错：不是判决，是用法。与 {@link #failWith(String, String)} 同一个失败汇（SC008 只许一个名字），
     * 区别只在「有没有码」——参数错没有制品可言，给码反而会让它混进按码聚合的报表。
     */
    private static int failWith(String detail) {
        System.out.println("xver-usage " + detail);
        System.out.println(usage());
        return EXIT_USAGE;
    }

    /** 中止行用的码标签：判定码、档位码、补丁档码各有自己的表，三张都要认。 */
    private static String abortLabel(String code) {
        if (PatchTierCodes.all().contains(code)) {
            return PatchTierCodes.label(code);
        }
        if (TierCodes.all().contains(code)) {
            return TierCodes.label(code);
        }
        return XVersionCodes.label(code);
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int index = 0; index < args.length; index++) {
            String argument = args[index];
            if ("--help".equals(argument) || "-h".equals(argument)) {
                options.put("help", "true");
                continue;
            }
            if (!argument.startsWith("--")) {
                throw new IllegalArgumentException("不认识的参数「" + argument + "」");
            }
            String name = argument.substring(2);
            if (index + 1 >= args.length) {
                throw new IllegalArgumentException("参数「" + argument + "」缺少取值");
            }
            options.put(name, args[++index]);
        }
        boolean listing = options.containsKey("help") || options.containsKey("renames") || options.containsKey("detect")
                || options.containsKey("conflict");
        String[] requiredNames;
        if (options.containsKey("detect")) {
            requiredNames = new String[] {"tables"};
        } else if (options.containsKey("conflict")) {
            requiredNames = new String[] {"tables"};
        } else if (options.containsKey("renames")) {
            requiredNames = new String[] {"namespace", "tables"};
        } else if (options.containsKey("tiers")) {
            requiredNames = new String[] {"target", "namespace", "tables", "from"};
        } else if (options.containsKey("collisions")) {
            requiredNames = new String[0];
        } else {
            requiredNames = new String[] {"artifact", "target", "namespace", "tables"};
        }
        for (String name : requiredNames) {
            boolean absent = !options.containsKey(name) && !listing;
            if (absent) {
                throw new IllegalArgumentException("缺少必填参数 --" + name);
            }
        }
        return options;
    }

    private static String required(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("参数 --" + name + " 为空");
        }
        return value;
    }

    private static String usage() {
        return String.join("\n",
                "用法: xver --artifact <jar> --target <versionKey> --namespace <ns> --tables <dir> [--out <json>]",
                "  --target   不透明的版本键（1.20.1 / 1.21.1 / 26.1 …）；由 manifest 的 lineage 定顺序，本入口不解析它",
                "  --namespace 制品字节码的命名空间（intermediary / mojmap）；格式判定归转换层，这里不猜",
                "  --tables   版本符号表目录（含 manifest.json）",
                "  --from     源版本键：制品自己声明的那个版本。给了就用它把「模组写错」与「加载器映射不出」分开"
                        + "（前者归模组，后者是跨版本无解）；不给或与 --target 相同则不装源表，行为与既有版本逐字节相同",
                "  --out      台账 JSON 的落点（可选）",
                "  --renames  <fromVersion>=<toVersion>：只列两张表之间的类名候选关系（改名 / 挪包 / 不判）",
                "             这一档不判制品，--artifact 与 --target 可以不填",
                "  --detect   <jar>：从制品自己的声明判断该打哪几张表，附证据行（--tables 必需）",
                "  --tiers    <jar>：四档读数（增量 / 半增量 / 原版变更可映射 / 不可映射），"
                        + "要 --from（源版本）、--target、--namespace、--tables，可选 --vanilla-changes <tsv>",
                "  --source-patch-ledger <tsv> / --target-patch-ledger <tsv>：补丁成员台账（第二类垫片）；"
                        + "给了以后源侧原版表查不到的成员先查补丁台账，不直接判 MOD_DEFECT",
                "  --canonical-patches <tsv>：UNIM-418 的规范补丁表（rules/canonical-patches.tsv）；"
                        + "按 (mc_version, 类, 成员, 描述符) 给台账行补 function_id，证据里带 canonical_patch_id",
                "  --collisions <jar>[,<jar>...]：转换输出里「会被别人撞的声明」（mixin 配置键 / AT 规则 /",
                "              命名空间:路径 字符串字面量），两件以上时再印交集——冲突检测层与合并层的输入面",
                "  --conflict <jar>：这件制品的类级引用有没有任何一个候选版本能同时满足；",
                "              判不出就答 UNPROVEN，并把见证（类 × 版本）逐条列出");
    }

    /**
     * 撞车声明面：{@code xver --collisions <jar>[,<jar>...]}。
     *
     * <p>它把转换输出里「会被别人撞的声明」原样印出来，两件以上时再印交集。这是冲突检测层与合并层的输入面：
     * 这一面在转换阶段被压掉一次，后两层就只能凭类名猜一次（用户 2026-12-23 点名三层都要记到上游去）。
     *
     * <p>交集**不是**判定：两件共用同一个注册键或同一个 mixin 配置键，只说明它们碰同一个单元，
     * 谁是赢家、要不要拒，是冲突层的判决，不在这里。
     */
    private static int printCollisions(Map<String, String> options) {
        String value = options.get("collisions");
        if (value == null || value.isBlank()) {
            return failWith("--collisions 至少要给一件制品");
        }
        List<Path> artifacts = new ArrayList<>();
        for (String piece : value.split(",")) {
            if (!piece.isBlank()) {
                artifacts.add(Path.of(piece.trim()));
            }
        }
        if (artifacts.isEmpty()) {
            return failWith("--collisions 至少要给一件制品");
        }
        List<List<CollisionSurface.Declaration>> surfaces = new ArrayList<>();
        try {
            for (Path artifact : artifacts) {
                List<CollisionSurface.Declaration> declarations = CollisionSurface.of(artifact);
                surfaces.add(declarations);
                CollisionSurface.describe(artifact.getFileName().toString(), declarations).forEach(System.out::println);
            }
        } catch (IOException error) {
            return failWith(XVersionCodes.ARTIFACT_UNREADABLE, "读不动制品：" + error);
        }
        for (int left = 0; left < surfaces.size(); left++) {
            for (int right = left + 1; right < surfaces.size(); right++) {
                List<CollisionSurface.Declaration> shared =
                        CollisionSurface.shared(surfaces.get(left), surfaces.get(right));
                for (CollisionSurface.Declaration declaration : shared) {
                    System.out.println("collision-shared left=" + artifacts.get(left).getFileName()
                            + " right=" + artifacts.get(right).getFileName()
                            + " kind=" + declaration.kind() + " key=" + declaration.key());
                }
                System.out.println("collision-pair left=" + artifacts.get(left).getFileName()
                        + " right=" + artifacts.get(right).getFileName() + " shared=" + shared.size());
            }
        }
        return EXIT_JUDGED;
    }

    /**
     * 四档读数：{@code xver --tiers <jar> --from <源版本> --target <目标版本> --namespace <ns> --tables <dir>}
     * （可选 {@code --vanilla-changes <tsv>}）。
     *
     * <p>它回答的是「这件制品的每一条对外引用，在源版本到目标版本之间该走哪一档」，输出 {@code xver-tier} 逐条与
     * {@code tier-summary} 一行（按档计数）。判据不在本方法里，在 {@link ConversionTierJudge}——这里只负责
     * 把输入交过白名单（{@link TierInputs}）并印出结论，所以「判据只有一处」这件事在代码里也是真的。
     *
     * <p>{@code evidence=} 是自由文本且**排在行尾**：脚本取字段只认它前面的 {@code key=value}。
     */
    private static int printTiers(Map<String, String> options) {
        Path artifact;
        String from;
        String target;
        String namespace;
        Path tables;
        try {
            artifact = Path.of(required(options, "tiers"));
            from = required(options, "from");
            target = required(options, "target");
            namespace = required(options, "namespace");
            tables = Path.of(required(options, "tables"));
        } catch (IllegalArgumentException error) {
            return failWith(error.getMessage());
        }
        if (from.trim().equals(target.trim())) {
            return failWith(TierCodes.INPUT_INCOMPLETE,
                    "四档判定要求 --from 与 --target 不同：同版本之间没有跨版本可言");
        }
        TierInputs inputs;
        VanillaChangeLedger ledger = VanillaChangeLedger.empty();
        try {
            VersionTables tableSet = loadTables(tables);
            SymbolTable sourceTable = tableSet.table(from, namespace).table();
            SymbolTable targetTable = tableSet.table(target, namespace).table();
            String ledgerPath = options.get("vanilla-changes");
            if (ledgerPath != null && !ledgerPath.isBlank()) {
                ledger = VanillaChangeLedger.read(Path.of(ledgerPath));
            }
            java.util.Optional<Path> canonical = java.util.Optional.ofNullable(options.get("canonical-patches"))
                    .filter(text -> !text.isBlank()).map(Path::of);
            java.util.Optional<PatchLedger> sourcePatches =
                    patchLedger(options, "source-patch-ledger", canonical);
            java.util.Optional<PatchLedger> targetPatches =
                    patchLedger(options, "target-patch-ledger", canonical);
            sourcePatches.ifPresent(patch -> System.out.println("tier-input-patch side=source " + patch.describe()
                    + " rows=" + patch.size() + " kinds=" + patch.countsByKind()));
            targetPatches.ifPresent(patch -> System.out.println("tier-input-patch side=target " + patch.describe()
                    + " rows=" + patch.size() + " kinds=" + patch.countsByKind()));
            inputs = TierInputs.of(sourceTable, targetTable, ledger,
                    sourcePatches.orElse(null), targetPatches.orElse(null));
        } catch (TableRejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (TierInputs.Rejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (IOException error) {
            return failWith(PatchTierCodes.LEDGER_REJECTED, "读输入失败：" + error);
        }
        ArtifactScan.Result scan;
        try {
            scan = ArtifactScan.scan(artifact);
        } catch (IOException error) {
            return failWith(XVersionCodes.ARTIFACT_UNREADABLE, artifact + " 读不动（" + error + "）");
        }
        ConversionTierJudge judge = new ConversionTierJudge(inputs);
        inputs.describe().forEach(System.out::println);
        ledger.describe().forEach(System.out::println);
        Map<String, Integer> counts = new TreeMap<>();
        int skipped = 0;
        for (ArtifactScan.Ref ref : scan.refs()) {
            if (scan.ownClasses().contains(ref.owner()) || SymbolTable.outOfScope(ref.owner())) {
                skipped++;
                continue;
            }
            TierVerdict verdict = judge.classify(ConversionTierJudge.Demand.of(ref));
            counts.merge(verdict.tier(), 1, Integer::sum);
            System.out.println(verdict.line() + " symbol=" + ref.symbol() + " where=" + ref.where());
        }
        System.out.println("tier-summary artifact=" + Path.of(scan.artifact()).getFileName()
                + " from=" + from + " to=" + target + " namespace=" + namespace
                + " carry=" + tierCount(counts, TierCodes.CARRY)
                + " increment=" + tierCount(counts, TierCodes.INCREMENT)
                + " semi_increment=" + tierCount(counts, TierCodes.SEMI_INCREMENT_MECHANICAL)
                + " vanilla_change=" + tierCount(counts, TierCodes.VANILLA_CHANGE)
                + " unmappable=" + tierCount(counts, TierCodes.UNMAPPABLE)
                + " mod_defect=" + tierCount(counts, TierCodes.MOD_DEFECT)
                + " unproven=" + tierCount(counts, TierCodes.UNPROVEN)
                + " patch_carry=" + tierCount(counts, PatchTierCodes.PATCH_CARRY)
                + " patch_now_vanilla=" + tierCount(counts, PatchTierCodes.PATCH_NOW_VANILLA)
                + " patch_increment=" + tierCount(counts, PatchTierCodes.PATCH_INCREMENT)
                + " patch_vanilla_change=" + tierCount(counts, PatchTierCodes.PATCH_VANILLA_CHANGE)
                + " patch_unmappable=" + tierCount(counts, PatchTierCodes.PATCH_UNMAPPABLE)
                + " patch_uncovered=" + tierCount(counts, PatchTierCodes.PATCH_SOURCE_UNCOVERED)
                        + "+" + tierCount(counts, PatchTierCodes.PATCH_TARGET_UNCOVERED)
                + " skipped=" + skipped);
        for (String tier : TierCodes.tiers()) {
            System.out.println("tier-count tier=" + tier
                    + " label=" + TierCodes.label(tier)
                    + " owner=" + TierCodes.ownerOf(tier)
                    + " count=" + tierCount(counts, tier));
        }
        for (String tier : PatchTierCodes.tiers()) {
            System.out.println("patch-tier-count tier=" + tier
                    + " label=" + PatchTierCodes.label(tier)
                    + " owner=" + PatchTierCodes.ownerOf(tier)
                    + " count=" + tierCount(counts, tier));
        }
        return EXIT_JUDGED;
    }

    /** 可选补丁台账：没给就是空（与 {@link TierInputs} 的「没给就是空」对齐）。 */
    private static java.util.Optional<PatchLedger> patchLedger(Map<String, String> options, String key,
            java.util.Optional<Path> canonicalPatches) throws IOException {
        java.util.Optional<String> value =
                java.util.Optional.ofNullable(options.get(key)).filter(text -> !text.isBlank());
        if (value.isPresent()) {
            Path file = Path.of(value.get());
            return java.util.Optional.of(canonicalPatches.isPresent()
                    ? PatchLedger.read(file, canonicalPatches.get())
                    : PatchLedger.read(file));
        }
        return java.util.Optional.empty();
    }

    private static int tierCount(Map<String, Integer> counts, String tier) {
        Integer value = counts.get(tier);
        return value == null ? 0 : value;
    }

    /**
     * 版本自动检测：{@code --detect <jar> --tables <dir>}。
     *
     * <p>它只回答「该打哪几张表」，不改任何判定结论；判不了就说判不了，不默认成任何一个版本。
     */
    private static int printDetection(Map<String, String> options) {
        Path artifact;
        Path tables;
        try {
            artifact = Path.of(required(options, "detect"));
            tables = Path.of(required(options, "tables"));
        } catch (IllegalArgumentException error) {
            return failWith(error.getMessage());
        }
        VersionDetect.Detection detection;
        try {
            detection = VersionDetect.detect(artifact, loadTables(tables));
        } catch (TableRejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (IOException error) {
            return failWith(XVersionCodes.ARTIFACT_UNREADABLE, artifact + " 读不动（" + error + "）");
        }
        for (String line : detection.evidence()) {
            System.out.println("detect-evidence " + line);
        }
        System.out.println("detect-summary " + VersionDetect.summary(detection));
        return EXIT_JUDGED;
    }

    /**
     * 冲突扫描：{@code --conflict <jar> --namespace <ns> --tables <dir>}。
     *
     * <p>它回答的不是「这件制品能不能加载」，而是「它的引用要的是不是一个不存在的版本」：
     * 若每个候选版本都装不下它的全部类级引用，而缺席的类**按版本分裂**，那就是冲突，
     * 见证是「类 A 只在 V1、类 B 只在 V2」这种可重算的最小对。
     *
     * <p>声明候选来自 {@link VersionDetect}：声明说能用、符号说只能用别的版本时，两个证据互相矛盾，
     * 这一档也记成冲突（{@link ConflictScan#KIND_DECLARED_MISMATCH}）——它比「判不了」有用得多。
     */
    private static int printConflict(Map<String, String> options) {
        Path artifact;
        Path tables;
        String namespace;
        try {
            artifact = Path.of(required(options, "conflict"));
            tables = Path.of(required(options, "tables"));
            namespace = required(options, "namespace");
        } catch (IllegalArgumentException error) {
            return failWith(error.getMessage());
        }
        VersionTables tableSet;
        VersionDetect.Detection detection;
        ConflictScan.Result result;
        try {
            tableSet = loadTables(tables);
            detection = VersionDetect.detect(artifact, tableSet);
            result = ConflictScan.scan(artifact, tableSet, detection.candidates(), namespace);
        } catch (TableRejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (IOException error) {
            return failWith(XVersionCodes.ARTIFACT_UNREADABLE, artifact + " 读不动（" + error + "）");
        }
        System.out.println("conflict-summary " + ConflictScan.summary(result));
        System.out.println("conflict-reason " + ConflictScan.reason(result));
        ConflictScan.witnessLines(result).forEach(System.out::println);
        return EXIT_JUDGED;
    }

    /**
     * 两张表之间的类名候选关系：{@code --renames 1.21.1=26.3-snapshot-2}。
     *
     * <p>为什么单独一档：改名是**版本之间的事实**，与「哪件制品」无关。把它挂在制品判定里，
     * 每件制品都要重算一遍同一份关系；而且一旦有了制品上下文，读者会以为这个结论依赖那件制品。
     */
    private static int printRenames(Map<String, String> options) {
        String pair = options.get("renames");
        int split = pair.indexOf('=');
        if (split <= 0 || split == pair.length() - 1) {
            return failWith("--renames 要写成 <fromVersion>=<toVersion>，现在是「" + pair + "」");
        }
        String from = pair.substring(0, split);
        String to = pair.substring(split + 1);
        String namespace = options.get("namespace");
        Path tables = Path.of(options.get("tables"));
        SymbolTable fromTable;
        SymbolTable toTable;
        try {
            VersionTables tableSet = loadTables(tables);
            fromTable = tableSet.table(from, namespace).table();
            toTable = tableSet.table(to, namespace).table();
        } catch (TableRejected rejected) {
            return failWith(rejected.code(), rejected.detail());
        } catch (IOException error) {
            return failWith(XVersionCodes.TABLE_REJECTED, "读符号表目录失败：" + tables + "（" + error + "）");
        }
        PurposeMaps maps;
        try {
            maps = PurposeMaps.open();
        } catch (IOException error) {
            return failWith(XVersionCodes.TABLE_REJECTED, "跨版本映射库读不动：" + error);
        } catch (MappingTables.RefusedException refused) {
            return failWith(XVersionCodes.TABLE_REJECTED, refused.getMessage());
        } catch (PurposeMaps.MalformedDataException broken) {
            return failWith(XVersionCodes.TABLE_REJECTED, "跨版本映射数据不合格：" + broken.getMessage());
        }
        List<Renames.Candidate> candidates = Renames.between(fromTable, toTable);
        for (Map.Entry<Renames.Evidence, Integer> entry : Renames.tally(candidates).entrySet()) {
            System.out.println("renames-group evidence=" + entry.getKey() + " count=" + entry.getValue());
        }
        for (Renames.Candidate candidate : candidates) {
            System.out.println("renames-candidate " + Renames.line(candidate));
        }
        System.out.println("renames-total from=" + from + " to=" + to + " namespace=" + namespace
                + " candidates=" + candidates.size());
        printDecisions(maps, from, candidates);
        return EXIT_JUDGED;
    }

    /**
     * 把每一档候选交回决策表，按 (用途, 模式, 结局) 汇总成几行。
     *
     * <p>为什么按档汇总而不是逐条印：候选动辄上千条，逐条印等于把一屏证据淹掉；而读者要问的从来是
     * 「这一版之间有哪几类变化、我们各自怎么处理」。汇总行带上决策表里的理由原文，读的人不必再翻数据。
     */
    private static void printDecisions(PurposeMaps maps, String from, List<Renames.Candidate> candidates) {
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, String> reasons = new LinkedHashMap<>();
        for (Renames.Candidate candidate : candidates) {
            String purpose = maps.purposeOf(from, candidate.from());
            String mode = modeOf(candidate.evidence());
            PurposeMaps.Decision decision = maps.decide(purpose, mode);
            String key = "purpose=" + purpose + " mode=" + mode + " decision=" + decision.id();
            counts.merge(key, 1, Integer::sum);
            reasons.putIfAbsent(key, decision.reason());
        }
        counts.forEach((key, count) -> System.out.println(
                "renames-decision " + key + " count=" + count + " reason=" + reasons.get(key)));
        System.out.println("renames-decision-summary from=" + from + " purposes=" + maps.purposes()
                + " modes=" + maps.modes() + " groups=" + counts.size());
    }

    /**
     * 候选的证据档 → 决策表里的变化模式 id。
     *
     * <p>三档一一对应：挪包、换名、一类拆多。id 写字面量是有意的——万一决策表改了名，
     * {@link PurposeMaps#decide} 会以「决策表里没有这个变化模式」拒绝并列出登记过的那些，**不会**静默按别的模式走。
     */
    private static String modeOf(Renames.Evidence evidence) {
        return switch (evidence) {
            case MOVED_SIMPLE_NAME -> "moved";
            case SAME_MEMBER_SURFACE -> "renamed";
            case AMBIGUOUS -> "split";
        };
    }
}
