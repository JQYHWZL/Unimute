// 装载面读数：走产品的装配入口（HostLauncher.assemble），读它返回的那一份 LoadReport。
//
// 为什么不是一个「只走到 plan 为止」的脚本：计划的 PASS 说「算得出来」，装载的 PASS 说「交进宿主且缺口为 0」，
// 两件事。这里**不重写装配**——assemble 就是 launch 起游戏之前走的那同一段（launch = assemble + 入口点 + Main）。
//
// 用法（单文件源码模式，JDK 11+）：
//   java --class-path "<loader dist classpath>" scripts/load-side/HostAssembleProbe.java \
//        --host <client.jar> --mappings <tiny> --libraries <dir-or-jar> --artifact <mod.jar> \
//        [--inventory <jar>]… [--game-dir <dir>] [--strict] [--out <file>] [--detail-out <file>]
//
// 逐条明细落 artifact（2026-12-13）：`LOAD artifact=` 那一行只有汇总数（`gap-detail-lines` / `gap-codes=`），
// 逐条的 `subject/code/status` 从来没出过进程——于是任何「按明细行聚合」的读侧（`scripts/load-side/code-by-rule.sh`）
// 都看不见 `CLIENT_UNMAPPED` / `EVENT_UNMAPPED` 这类只出现在明细里的码。`--detail-out <file>` 把每条明细
// 写成一行（`detail artifact=… kind=… status=… code=… subject=… note=…`），由调用方落进 artifact 目录。
// `LOAD artifact=` 的字段与列序**不随这个开关变**——读侧有按位置与按名两种消费者。
//
// 判定集合与提供方集合是两个入参（2026-12-13）：
//   --artifact  判定集合：这一轮要判的件（逐件面就一件）——决定报告里有哪些行、通过率的分母是谁。
//   --inventory 提供方集合：**只当依赖求值的素材**（谁能提供某个 id），不进判决集合。可重复。
//   不传 --inventory 时 inventory = judged（旧语义、旧读数逐字不变）。
//   逐件面为什么需要它：单件那一轮里别的制品不在集合里，`fabric-api` 这类"由另一个制品提供"的依赖
//   就必然落空——那不是件的问题，是我们的入参只给了判定集合。整批面天然没这个缺陷（提供方都在场）。
//
// 输出（一行一条，稳定可解析）：
//   LOAD artifact=<file> gaps=<n> total=<n> loaded=<n> assembled=<true|false>
//   LOAD_REFUSED artifact=<file> code=<code> detail=<一行>
//   LOAD_NOT_RUN artifact=<file> reason=<一行>
//
// 退出码：0 = 判出来了（gaps 可能是 0 也可能 >0，由调用方按 gaps 分类）
//         1 = 加载器带码拒绝     3 = 没跑起来（输入不可读 / 装配抛了非拒绝异常）
//         2 = 用法错

import dev.unimute.host.HostLauncher;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class HostAssembleProbe {

    public static void main(String[] args) {
        String host = null;
        String mappings = null;
        String libraries = null;
        List<String> artifacts = new ArrayList<>();
        List<String> inventory = new ArrayList<>();
        String gameDir = null;
        String targetNamespace = null;
        String outFile = null;
        String detailOut = null;
        boolean strict = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--host" -> host = next(args, ++i, "--host");
                case "--mappings" -> mappings = next(args, ++i, "--mappings");
                case "--libraries" -> libraries = next(args, ++i, "--libraries");
                case "--artifact" -> artifacts.add(next(args, ++i, "--artifact"));
                case "--inventory" -> inventory.add(next(args, ++i, "--inventory"));
                case "--game-dir" -> gameDir = next(args, ++i, "--game-dir");
                case "--target-namespace" -> targetNamespace = next(args, ++i, "--target-namespace");
                case "--out" -> outFile = next(args, ++i, "--out");
                case "--detail-out" -> detailOut = next(args, ++i, "--detail-out");
                case "--strict" -> strict = true;
                default -> {
                    System.err.println("LOAD_PROBE_USAGE unknown-argument=" + args[i]);
                    System.exit(2);
                }
            }
        }
        if (host == null || mappings == null || libraries == null || artifacts.isEmpty()) {
            System.err.println("LOAD_PROBE_USAGE need --host --mappings --libraries --artifact…");
            System.exit(2);
        }
        // 整批模式：`--artifact` 可以给多次，一次 assemble 装载整批（玩家实际就是这么装的）。
        // 逐件模式（一次一个）保持不变——两种面给的是两个问题的答案，读数不许合成一个数。
        boolean batch = artifacts.size() > 1;
        List<Path> modJars = artifacts.stream().map(Path::of).toList();
        // 提供方集合：显式给了就用它，没给就是判定集合自己（旧语义）。
        List<Path> inventoryJars = inventory.isEmpty()
                ? modJars
                : inventory.stream().map(Path::of).toList();
        String name = batch
                ? "(batch-" + artifacts.size() + ")"
                : Path.of(artifacts.get(0)).getFileName().toString();
        List<String> lines = new ArrayList<>();
        List<String> gameArgs = new ArrayList<>();
        if (gameDir != null) {
            gameArgs.add("--gameDir");
            gameArgs.add(gameDir);
        }
        // 自证行的固定前缀是 LOAD_PROBE_SOURCES：读日志的人靠它区分「这次是逐件的旧模式还是显式给了提供方」。
        // 放在 assemble 之前——拒绝路径也要带这一行，否则一次拒绝说不清是哪一种入参下发生的。
        System.out.println("LOAD_PROBE_SOURCES inventory=" + inventoryJars.size()
                + " judged=" + modJars.size()
                + " sources=self+nested"
                + " mode=" + (inventory.isEmpty() ? "implicit" : "explicit"));
        try {
            HostLauncher.Assembly assembled = HostLauncher.assemble(
                    List.copyOf(gameArgs),
                    Path.of(host),
                    Path.of(mappings),
                    libraryRoots(libraries),
                    modJars,
                    inventoryJars,
                    strict,
                    targetNamespace,
                    lines::add);
            var report = assembled.report();
            var summary = report.summary();
            boolean assembledOk = report.assembled();
            // 两个数不是一回事，名字必须分开：`gap-artifacts` 是「有缺口的件数」（= PARTIALLY_EFFECTIVE 件数，
            // 产品 Summary 的 gaps 就是它），`gap-lines` 是逐条明细的条数。判 PASS(load) 用前者：
            // 它等于 0 才表示每一件都是 FULLY_EFFECTIVE。
            long gapLines = report.artifacts().stream()
                    .flatMap(each -> each.details().stream())
                    .filter(detail -> detail.kind() == dev.unimute.failure.LoadReport.Kind.GAP)
                    .count();
            // 首条缺口码：报告里按制品顺序、明细顺序取第一条 GAP 的码。它是「这一件为什么不是 PASS」的最小证据。
            java.util.List<String> rawGapCodes = report.artifacts().stream()
                    .flatMap(each -> each.details().stream())
                    .filter(detail -> detail.kind() == dev.unimute.failure.LoadReport.Kind.GAP)
                    .map(detail -> detail.code())
                    .filter(code -> code != null && !code.isBlank())
                    .distinct()
                    .sorted()
                    .toList();
            // 只有**码形状**的值进 gap-codes 那一栏；观测句子（中文、INSTANCE_NONE 这类标签）单独打一行
            // LOAD_OBSERVATION。否则任何按「行首 token / 逗号分段」聚合的消费方都会把观测当缺口，数字翻倍。
            java.util.List<String> gapCodes = rawGapCodes.stream()
                    .filter(code -> code.matches("^[A-Z][A-Z0-9_]*$"))
                    .toList();
            java.util.List<String> observationCodes = rawGapCodes.stream()
                    .filter(code -> !code.matches("^[A-Z][A-Z0-9_]*$"))
                    .toList();
            if (!observationCodes.isEmpty()) {
                System.out.println("LOAD_OBSERVATION artifact=" + name
                        + " codes=" + String.join("|", observationCodes));
            }
            // 注入面的分母：**任何「applied=0」的结论都必须带上它**。
            // classes=0 时「注入没生效」记「不可观测」，不许记「没发生」——零的语义取决于分母。
            String injectionClasses = "unknown";
            for (String line : lines) {
                java.util.regex.Matcher matcher =
                        java.util.regex.Pattern.compile("injection-class-table (\\d+)").matcher(line);
                if (matcher.find()) {
                    injectionClasses = matcher.group(1);
                    break;
                }
            }
            // 「没有生效的明细」条数：**这才是 gap-artifacts 的来源**，它不限于 Kind.GAP。
            // deriveDelivered 把 notEffective()（REFUSED/NOT_REGISTERED/NOT_DISPATCHED/GAP/SKIPPED/SUPERSEDED）
            // 与 LOCATED 都算负例；任何一条出现就让整件成为 PARTIALLY_EFFECTIVE。
            // 所以「有缺口的件数 > GAP 明细条数」可以是合法的（例如事件没派发、入口点被跳过），
            // 两个数单位不同（件 / 行），不许互相替换。
            long notEffectiveLines = report.artifacts().stream()
                    .flatMap(each -> each.details().stream())
                    .filter(detail -> detail.status().notEffective()
                            || detail.status() == dev.unimute.failure.LoadReport.StepStatus.LOCATED)
                    .count();
            String firstGap = gapCodes.isEmpty() ? "-" : gapCodes.get(0);
            // 全部码一起给出去：滚轮要按「环境/结构性行」分节，只看首条码会把环境行当成制品缺口。
            String gapCodeList = gapCodes.isEmpty() ? "-" : String.join(",", gapCodes);
            System.out.println("LOAD artifact=" + name
                    // **改名过渡**（旧名 → 新名见 docs/acceptance-runbook.md §4.8）：新名是权威列名，旧名保留为**同值的过渡别名**，
                    // 让读侧先接受两套。删别名的条件写在那份交接里（159 把四个读侧都改成「两套都认」之后）。
                    + " partial-report-artifacts=" + summary.gaps()
                    + " gap-detail-lines=" + gapLines
                    + " not-effective-lines=" + notEffectiveLines
                    + " gap-artifacts=" + summary.gaps()
                    + " gap-lines=" + gapLines
                    + " first-gap=" + firstGap
                    + " gap-codes=" + gapCodeList
                    + " classes=" + injectionClasses
                    + " total=" + summary.total()
                    + " loaded=" + summary.loaded()
                    + " assembled=" + assembledOk
                    + " batch=" + (batch ? "true" : "false")
                    + " mods=" + modJars.size());
            if (batch) {
                // 逐件行照打：整批面与逐件面**同名同列**，调用方才能用同一套解析把两面并排。
                for (var each : report.artifacts()) {
                    long gapsOfThis = each.details().stream()
                            .filter(detail -> detail.kind() == dev.unimute.failure.LoadReport.Kind.GAP)
                            .count();
                    System.out.println("LOAD_ARTIFACT artifact=" + each.name()
                            + " verdict=" + each.verdict()
                            + " gaps=" + gapsOfThis);
                }
                // 依赖闭包未满足清单：这是整批模式的核心读数——哪些 id 在「所有件都在场」时仍然没人提供。
                var unresolved = report.artifacts().stream()
                        .flatMap(each -> each.details().stream())
                        .filter(detail -> detail.code() != null && detail.code().startsWith("DEPENDENCY_"))
                        .map(detail -> detail.subject() + ":" + detail.code())
                        .distinct()
                        .sorted()
                        .toList();
                System.out.println("LOAD_UNRESOLVED count=" + unresolved.size()
                        + (unresolved.isEmpty() ? "" : " ids=" + String.join(",", unresolved)));
            }
            // 注入三元组：`InjectionWiring.Applied#summary()` 那一行只在装配的汇总输出里（`lines`），
            // 探针此前只从里面掏了 `injection-class-table`，于是 `injection applied=/located=/refused=`
            // **从来没有进过 artifact**（CI 抽取步骤的注释自己也写着「实测 0 行」），Mixin 注入面在报表上
            // 只剩接口注入那一面。这一行把它原样回吐：读侧 grep `injection applied=` 就能拿到。
            for (String line : lines) {
                if (line.startsWith("injection applied=")) {
                    System.out.println("INJECTION_SUMMARY artifact=" + name + " " + line);
                    break;
                }
            }
            report.nothingAssembled().ifPresent(nothing ->
                    System.out.println("LOAD_NOTHING_ASSEMBLED artifact=" + name
                            + " code=" + nothing.code() + " detail=" + oneLine(nothing.detail())));
            if (outFile != null) {
                Files.createDirectories(Path.of(outFile).toAbsolutePath().getParent());
                Files.write(Path.of(outFile), lines);
                System.out.println("LOAD_LOG artifact=" + name + " lines=" + lines.size() + " path=" + outFile);
            }
            if (detailOut != null) {
                // 逐条明细：一行一条，**不折成计数**。字段照 code-by-rule.sh 的读法给：`code=` 后紧跟码本身，
                // 规则编号落在 note 里（如 EV001）。`code=-` 是没码的观测行，读侧按 `code=[A-Za-z0-9_]+` 计数时会自动跳过。
                Path detailPath = Path.of(detailOut);
                Files.createDirectories(detailPath.toAbsolutePath().getParent());
                List<String> detailLines = new ArrayList<>();
                for (var each : report.artifacts()) {
                    for (var detail : each.details()) {
                        String code = detail.code() == null || detail.code().isBlank() ? "-" : detail.code();
                        detailLines.add("detail artifact=" + each.name()
                                + " kind=" + detail.kind()
                                + " status=" + detail.status()
                                + " code=" + code
                                + " subject=" + (detail.subject() == null ? "-" : detail.subject())
                                + " note=" + oneLine(detail.detail()));
                    }
                }
                Files.write(detailPath, detailLines);
                System.out.println("LOAD_DETAIL artifact=" + name + " lines=" + detailLines.size()
                        + " path=" + detailOut);
            }
        } catch (HostLauncher.LaunchRefused refused) {
            // 拒绝必须带原因：码 + 首行 + 栈前三帧。没有原因的失败比失败本身更贵——
            // 上一发整批面就只回了 detail=<none>，谁都说不出是哪一步退的。
            System.out.println("LOAD_REFUSED artifact=" + name
                    + " code=" + refused.code() + " detail=" + oneLine(refused.getMessage())
                    + " frames=" + frames(refused));
            System.exit(1);
        } catch (IOException | RuntimeException | LinkageError notRun) {
            System.out.println("LOAD_NOT_RUN artifact=" + name
                    + " reason=" + notRun.getClass().getSimpleName() + ": " + oneLine(notRun.getMessage())
                    + " frames=" + frames(notRun));
            System.err.println("LOAD_NOT_RUN artifact=" + name + " reason=" + notRun.getClass().getSimpleName()
                    + ": " + oneLine(notRun.getMessage()));
            notRun.printStackTrace();
            System.exit(3);
        } catch (Throwable other) {
            // 兜底：连 Error 也要留下可读的一行，否则调用方只能看到「exit != 0」。
            System.out.println("LOAD_PROBE_THREW artifact=" + name + " class=" + other.getClass().getName()
                    + " msg=" + oneLine(other.getMessage()) + " frames=" + frames(other));
            other.printStackTrace();
            System.exit(3);
        }
        System.exit(0);
    }

    /** `--libraries` 既接受库目录（逐层取 .jar）也接受单个 jar。 */
    private static List<Path> libraryRoots(String spec) throws IOException {
        Path root = Path.of(spec);
        if (Files.isDirectory(root)) {
            try (var walk = Files.walk(root)) {
                return walk.filter(path -> path.toString().endsWith(".jar")).sorted().toList();
            }
        }
        return List.of(root);
    }

    private static String next(String[] args, int index, String flag) {
        if (index >= args.length) {
            System.err.println("LOAD_PROBE_USAGE missing-value-for=" + flag);
            System.exit(2);
        }
        return args[index];
    }

    @SuppressWarnings("unused")
    private static String joined(String[] args) {
        return String.join(" ", Arrays.asList(args));
    }

    /** 栈前三帧：只用来回答「哪一步先退出」，不做别的判断。 */
    private static String frames(Throwable thrown) {
        StackTraceElement[] trace = thrown.getStackTrace();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(3, trace.length); i++) {
            out.append(i == 0 ? "" : " | ").append(trace[i].getClassName()).append("#").append(trace[i].getMethodName())
                    .append(":").append(trace[i].getLineNumber());
        }
        return out.isEmpty() ? "<no-frames>" : out.toString();
    }

    private static String oneLine(String text) {
        if (text == null) {
            return "<null>";
        }
        String flat = text.replace('\n', ' ').replace('\r', ' ');
        return flat.length() <= 300 ? flat : flat.substring(0, 300) + "…";
    }
}
