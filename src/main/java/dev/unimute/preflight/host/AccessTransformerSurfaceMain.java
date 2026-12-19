package dev.unimute.preflight.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.Refusals;
import dev.unimute.inject.at.AccessTransformerParser;
import dev.unimute.inject.at.AccessTransformerRule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 一个版本的 **AT / inline patch 承载面**：把「哪些放宽要求能承载、哪些不能、不能的带什么码」数成一张表。
 *
 * <h2>为什么这张表必须按版本单独产出，而不是拿 1.20.1 的数往下推</h2>
 *
 * <p>「AT 能不能承载」不是模组文件的属性，是<b>三份输入当下的拼法</b>：cfg 里写的名字、这个版本的投影表、
 * 以及这个版本的客户端字节里到底有没有那个目标。1.21.1 换了表（mojmap 名大面积变动）、也换了字节
 * （1.21.1 客户端 8269 类，Forge 52.1.20 补丁后 8278 类），拿 1.20.1 的结论往下推，得到的错误会全部
 * 指向模组——而那正是本仓记过最多次的那个坑（「模组声明的类在我们眼里不存在」，真相是我们的数据不全）。
 *
 * <h2>三条通道，不许折成一条</h2>
 *
 * <ol>
 *   <li><b>AT 承载</b>：目标在<b>原版字节</b>里存在，且 cfg 写的名字能翻到 intermediary。宿主类加载器
 *       在 define 前按规则改 access 位（{@code AccessTransformerEngine}），所以这一格是「能承载」。</li>
 *   <li><b>装配承载</b>：目标只存在于<b>补丁后的客户端</b>（Forge 的二进制补丁给原版类加的成员 / 加的类）。
 *       AT 打的是原版字节，补丁里才有的东西 AT 永远打不到——它只能由我们自己的装配通道补，
 *       所以这一格对 AT 是「不能承载」，并且要写明它属于哪一类缺口，不许和「我们表里没这一行」混成一个数。</li>
 *   <li><b>不承载</b>：名字翻不过去（我们的表缺行）或 cfg 语法不成形（模组缺陷）。两类的修法完全不同，
 *       码也不一样，所以分两栏。</li>
 * </ol>
 *
 * <h2>码从现有码表挑，不新造</h2>
 *
 * <ul>
 *   <li>{@code ACCESS_TRANSFORMER_TARGET_ABSENT}：目标不存在于给定字节里（我方债，与
 *       {@code AccessTransformerCodes#TARGET_ABSENT} 同一个登记点）；</li>
 *   <li>{@code ACCESS_TRANSFORMER_UNRESOLVED}：名字在表里翻不过去——我们没取到，不是模组写错；</li>
 *   <li>{@code MOD_DEFECT}：cfg 语法不成形（唯一登记点是 {@link AccessTransformerParser.Defect#CODE}）；</li>
 *   <li>{@code MAPPING_TABLE_ABSENT} / {@code MAPPING_TABLE_SHA_MISMATCH}：这次压根没有可用的表，
 *       或表的字节不是清单登记的那一份。**表对不上时整次产出带码拒绝**，不许拿一张过期表当基准去判模组。</li>
 * </ul>
 *
 * <h2>产物规矩</h2>
 *
 * <p>与宿主索引、映射表同一套：文件名带内容 sha8；旁边的 {@code .properties} 写清每个输入的名字与 sha256、
 * 各类计数、生成者类指纹、「这次跳过了什么」。没有一个计数是「大概」——每一条跳过的行都在表里，
 * 或者在这个文件里带原因。
 */
public final class AccessTransformerSurfaceMain {

    /** 制品里 AT 文件的位置（与 {@code AccessTransformerEngine} 读的是同一处，不另立一套）。 */
    private static final String CONFIG = "META-INF/accesstransformer.cfg";

    /** Fabric 的 JiJ 与 Forge 的 jarjar 两个前缀：嵌套里那份 cfg 这次读不到，必须计数。 */
    private static final List<String> NESTED_PREFIXES = List.of("META-INF/jars/", "META-INF/jarjar/");

    /** 表头。列数写死在 {@link #COLUMNS}，写行时逐行自检（表头对、行错位是这一类产物最常见的坏法）。 */
    private static final List<String> COLUMNS = List.of(
            "kind", "verdict", "code", "nature", "subject", "intermediary", "written", "origin", "reason");

    private AccessTransformerSurfaceMain() {}

    public static void main(String[] args) {
        try {
            surface(options(args));
        } catch (Refused refused) {
            // 判决行先落地再退出：只看退出码分不清「拒绝 / 崩溃 / 参数错」（1 与未捕获异常同数）。
            failWith(refused, System.out, System::exit);
        } catch (IOException error) {
            failWith(error, System.out, System::exit);
        }
    }

    /**
     * 拒绝的结局：**先印判决行，再**退出。{@code failWith} 这个名字是仓库认可的失败汇名之一
     * （{@code RuleScanner.SINK_NAMES}），catch 里调它才不算「静默处理」——SC002 只认「抛出」或「走拒绝汇」。
     * 流与退出动作拆成参数，是为了让用例走同一条路：捕获那一刻的 stdout 与退出码，断言判决行已经在了。
     */
    static void failWith(Refused refused, java.io.PrintStream out, java.util.function.IntConsumer exit) {
        out.println("REFUSED " + refused.code() + ": " + refused.getMessage());
        out.flush();
        exit.accept(EXIT_REFUSED);
    }

    /** 输入读不出来：路径给错了，不是判决，所以退出码与码位都分开。 */
    static void failWith(IOException error, java.io.PrintStream out, java.util.function.IntConsumer exit) {
        out.println("ERROR 读不到输入: " + error.getMessage());
        out.flush();
        exit.accept(EXIT_ERROR);
    }

    /** 拒绝：带码，不吞。 */
    static final class Refused extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final String code;

        Refused(String code, String detail) {
            super(detail);
            this.code = code;
        }

        String code() {
            return code;
        }
    }

    /** 拒绝的退出码（与 {@code MojmapIntermediaryTableMain} 同一个数）。 */
    static final int EXIT_REFUSED = 1;

    /** 输入读不出来：那是我们自己给错了路径，不是判决。 */
    static final int EXIT_ERROR = 2;

    /** 表里的一行。列序与 {@link #COLUMNS} 一一对应，写出时逐行核对列数。 */
    record Row(
            String kind,
            String verdict,
            String code,
            String nature,
            String subject,
            String intermediary,
            String written,
            String origin,
            String reason) {

        List<String> cells() {
            return List.of(kind, verdict, code, nature, subject, intermediary, written, origin, reason);
        }
    }

    /** 一次产出的全貌：行 + 计数，写表与写自述都从这里取，两处不各算一份。 */
    record Surface(List<Row> rows, Map<String, Integer> counts) {}

    // ------------------------------------------------------------------------------------------
    // 主流程
    // ------------------------------------------------------------------------------------------

    static Surface surface(Map<String, List<String>> options) throws IOException {
        String version = single(options, "version");
        Path client = Path.of(single(options, "client"));
        Optional<Path> patched = optional(options, "patched").map(Path::of);
        Path out = Path.of(single(options, "out"));
        List<Path> ats = List.copyOf(options.getOrDefault("at", List.of()).stream().map(Path::of).toList());
        if (ats.isEmpty()) {
            throw new IllegalArgumentException("--at 至少要给一个（cfg 文件或含 cfg 的制品 jar）");
        }

        TableChoice table = chooseTable(options, version);
        HostNameMappings toIntermediary = table.mojmapToIntermediary();

        Map<String, ClassFacts> vanilla = readJar(client);
        Map<String, ClassFacts> patchedFacts = patched.isPresent() ? readJar(patched.get()) : Map.of();
        requireSameNamespace(client, vanilla, toIntermediary, table);

        List<Row> rows = new ArrayList<>();
        int atLines = 0;
        int nestedSkipped = 0;
        List<String> sources = new ArrayList<>();
        AccessTransformerResolver resolver = table.resolver();
        for (Path at : ats) {
            AtSource source = readAt(at);
            nestedSkipped += source.nestedSkipped();
            AccessTransformerParser.Parsed parsed = AccessTransformerParser.parse(source.text(), source.label());
            sources.add(source.label() + " sha256=" + sha256(source.text().getBytes(StandardCharsets.UTF_8))
                    + " rules=" + parsed.rules().size() + " defects=" + parsed.defects().size()
                    + " nested.skipped=" + source.nestedSkipped());
            for (AccessTransformerParser.Defect defect : parsed.defects()) {
                rows.add(new Row("AT_DEFECT", "NOT_CARRIED", AccessTransformerParser.Defect.CODE, "MALFORMED",
                        defect.source() + ":" + defect.line(), "", defect.raw(), defect.source(),
                        defect.reason()));
            }
            for (AccessTransformerRule rule : parsed.rules()) {
                atLines++;
                rows.add(judge(rule, resolver, vanilla, patchedFacts, table));
            }
        }

        // 补丁面：AT 承载不了的那一半。它是「模组可能假设存在、而原版字节里没有」的完整清单，
        // 逐条列出来，报表才能回答「这条 AT 为什么打不到」而不是只能回答「有一条拒了」。
        PatchedSurface patchedSurface = patchedFacts.isEmpty()
                ? PatchedSurface.notMeasured()
                : comparePatched(vanilla, patchedFacts, toIntermediary);
        rows.addAll(patchedSurface.rows());

        List<Row> ordered = ordered(rows);
        Surface surface = new Surface(ordered, counts(ordered));
        write(version, client, patched, table, sources, nestedSkipped, atLines, surface, out);
        return surface;
    }

    /**
     * 客户端 jar 与表必须**同处一个命名空间**，否则每条 AT 都会变成「字节里没有」——那是假缺口。
     *
     * <p>真实形态：Mojang 发的客户端 jar 是混淆名（{@code a.class}），而 AT、表、模组字节都是 mojmap 写法。
     * 喂错那一份时，产出表会是一整片 `NOT_CARRIED`，读的人只会得出「1.21.1 的 AT 全都打不到」，
     * 而真相是两份输入不是一个命名空间。所以这里量一个覆盖率：表里 N 行 mojmap 类名，jar 里命中 M 行。
     * 同命名空间下实测 >0.99（8254 / 8269），混淆名那一侧是 0.0000——两者不会混淆。
     */
    private static void requireSameNamespace(
            Path client, Map<String, ClassFacts> facts, HostNameMappings table, TableChoice choice) {
        long total = 0;
        long present = 0;
        for (String name : table.sourceClassNames()) {
            total++;
            if (facts.containsKey(name)) {
                present++;
            }
        }
        double coverage = total == 0 ? 0 : (double) present / total;
        System.out.println("namespace.coverage client=" + client.getFileName() + " classes=" + facts.size()
                + " table.classes=" + total + " matched=" + present + " ratio="
                + String.format(Locale.ROOT, "%.4f", coverage) + " table=" + choice.describe());
        if (coverage < MIN_NAMESPACE_COVERAGE) {
            throw new Refused(CapabilityGapCodes.Code.HOST_INDEX_PROVENANCE_MISMATCH.code(),
                    "客户端 jar " + client.getFileName() + " 的类名与表的第一列不是一个命名空间（表里 " + total
                            + " 行 mojmap 类名，jar 里只命中 " + present + " 行，ratio="
                            + String.format(Locale.ROOT, "%.4f", coverage) + "）：这一发算出来的每一条 AT 都会是"
                            + "「字节里没有」，而那是假缺口。Mojang 原始 client.jar 是混淆名，AT 与表是 mojmap 写法");
        }
    }

    /** 同命名空间下的实测覆盖率 >0.99；混淆名那一侧是 0。取 0.5 是因为两类之间没有第三种形态。 */
    private static final double MIN_NAMESPACE_COVERAGE = 0.5;

    /** 行的次序必须与输入次序无关：同一个输入两次产出要逐字节相同。 */
    private static List<Row> ordered(List<Row> rows) {
        List<Row> copy = new ArrayList<>(rows);
        copy.sort((left, right) -> {
            for (int index = 0; index < COLUMNS.size(); index++) {
                int compared = left.cells().get(index).compareTo(right.cells().get(index));
                if (compared != 0) {
                    return compared;
                }
            }
            return 0;
        });
        return List.copyOf(copy);
    }

    /** 计数按 (verdict, code, nature) 聚合：条数与性质分两栏，单看条数会把「换桶」读成「好转」。 */
    private static Map<String, Integer> counts(List<Row> rows) {
        Map<String, Integer> counts = new TreeMap<>();
        for (Row row : rows) {
            counts.merge(row.verdict() + "/" + (row.code().isEmpty() ? "-" : row.code()) + "/" + row.nature(),
                    1, Integer::sum);
        }
        return counts;
    }

    // ------------------------------------------------------------------------------------------
    // 判据：一条 cfg 行落在三通道的哪一格
    // ------------------------------------------------------------------------------------------

    /**
     * 一条 AT 行的判决。
     *
     * <p>名字这一跳<b>走运行期同一个判据</b>（{@link AccessTransformerResolver}），不另写一份：
     * 承载面说「能承载」而运行期翻不过去，是最坏的一种不一致——表上写着能用，玩家装上去全撞
     * {@code IllegalAccessError}。构造器（{@code <init>}）与「未混淆类」这两条 identity 特例也在这个解析器里，
     * 自己判会把 JEI 那条 `PotionBrewing$Mix <init>` 误记成表缺行。
     *
     * <p>次序写死：**先判名字翻不翻得过去，再判字节里有没有**。反过来的话，「我们表里缺这一行」会表现成
     * 「模组要的成员不存在」，而后者是把账记到模组头上。
     */
    static Row judge(
            AccessTransformerRule rule,
            AccessTransformerResolver resolver,
            Map<String, ClassFacts> vanilla,
            Map<String, ClassFacts> patched,
            TableChoice table) {
        String written = rule.raw();
        String kind = "AT_" + rule.kind().name();
        String mojmapName = rule.targetClass();

        AccessTransformerResolver.ClassTarget classTarget = resolver.resolveClass(mojmapName);
        if (!classTarget.present()) {
            return new Row(kind, "NOT_CARRIED", CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(),
                    "TABLE_GAP", mojmapName, "", written, rule.source(),
                    "cfg 写的类名在 " + table.describe() + " 里翻不到 intermediary：" + classTarget.reason());
        }
        String target = classTarget.intermediary();

        if (rule.kind() == AccessTransformerRule.Target.CLASS) {
            if (vanilla.containsKey(mojmapName)) {
                return new Row(kind, "CARRIED", "", "VANILLA_PRESENT", mojmapName, target, written, rule.source(),
                        "类在原版字节里，define 前改 access 位即可承载（原 access="
                                + accessNames(vanilla.get(mojmapName).access()) + "，" + classTarget.reason() + "）");
            }
            if (patched.containsKey(mojmapName)) {
                return new Row(kind, "NOT_CARRIED", CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(),
                        "PATCHED_ONLY_CLASS", mojmapName, target, written, rule.source(),
                        "类只存在于补丁后的客户端：AT 打的是原版字节，这一格只能是装配通道的活");
            }
            return new Row(kind, "NOT_CARRIED", CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(),
                    "ABSENT_EVERYWHERE", mojmapName, target, written, rule.source(),
                    "类在原版与补丁后两份字节里都没有（1.21.1 与 52.1.20 都查过）");
        }

        AccessTransformerResolver.MemberKind memberKind = rule.kind() == AccessTransformerRule.Target.METHOD
                ? AccessTransformerResolver.MemberKind.METHOD
                : AccessTransformerResolver.MemberKind.FIELD;
        AccessTransformerResolver.MemberTarget member = resolver.resolveMember(mojmapName, rule.member(), memberKind);
        if (!member.present()) {
            String subject = mojmapName + "#" + rule.member() + rule.descriptor();
            return new Row(kind, "NOT_CARRIED", CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(),
                    "TABLE_GAP", subject, target, written, rule.source(),
                    "成员名翻不到 intermediary：" + member.reason());
        }
        List<String> resolvedNames = new ArrayList<>(new TreeSet<>(member.names()));
        String intermediaryMember = resolvedNames.isEmpty() ? "" : resolvedNames.get(0);
        String intermediaryDescriptor = rule.descriptor().isEmpty()
                ? ""
                : resolver.projectDescriptor(rule.descriptor());

        // 字节事实按 mojmap 名建索引：SRG 写的规则必须先反查拼写，否则每条都会被判成「两边都没有」。
        Optional<String> vanillaSpelling =
                table.vanillaSpelling(mojmapName, rule.member(), rule.descriptor(), memberKind);
        if (isSrgName(rule.member()) && vanillaSpelling.isEmpty()) {
            // 翻不过去就不能说「字节里没有」——我们根本没把名字摆到能查的那个拼写上。
            // 「查不到」与「不存在」在这里是两件事，混成 ABSENT_EVERYWHERE 会把我们的缺口记成字节的事实。
            return new Row(kind, "NOT_CARRIED", CapabilityGapCodes.Code.ACCESS_TRANSFORMER_UNRESOLVED.code(),
                    "SPELLING_UNRESOLVED", mojmapName + "#" + rule.member() + rule.descriptor(), target,
                    written, rule.source(),
                    "SRG 名 " + rule.member() + " 在拼写表（mojmap→srg）里找不到唯一对应的 mojmap 名："
                            + "这一步翻不过去就没法查原版字节，记我们的缺口，不记成「字节里没有」");
        }
        String presenceName = vanillaSpelling.orElse(rule.member());
        String spellingNote = presenceName.equals(rule.member())
                ? ""
                : "（SRG 名 " + rule.member() + " 在原版字节里写作 " + presenceName + "）";
        Presence presence =
                presence(vanilla, patched, mojmapName, presenceName, rule.descriptor(), memberKind);
        String subject = mojmapName + "#" + rule.member() + rule.descriptor();
        return switch (presence) {
            case IN_VANILLA -> new Row(kind, "CARRIED", "", "VANILLA_PRESENT", subject,
                    target + "#" + intermediaryMember + intermediaryDescriptor, written, rule.source(),
                    "成员在原版字节里（" + presenceNames(vanilla.get(mojmapName), presenceName, rule.descriptor())
                            + "）" + spellingNote + "：define 前改 access 位即可承载");
            case IN_PATCHED_ONLY -> new Row(kind, "NOT_CARRIED",
                    CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(), "PATCHED_ONLY_MEMBER",
                    subject, target + "#" + intermediaryMember + intermediaryDescriptor, written, rule.source(),
                    "成员只在补丁后的客户端里（原版字节里没有）：AT 打不到它，只能走装配通道");
            case NOWHERE -> new Row(kind, "NOT_CARRIED",
                    CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(), "ABSENT_EVERYWHERE",
                    subject, target + "#" + intermediaryMember + intermediaryDescriptor, written, rule.source(),
                    "成员在原版与补丁后两份字节里都没有（表里有这一行、字节里没有：版本差或目标写错）");
            case NEEDS_DESCRIPTOR -> new Row(kind, "NOT_CARRIED",
                    CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(), "NEEDS_DESCRIPTOR",
                    subject, target + "#" + intermediaryMember, written, rule.source(),
                    "没写描述符而原版里同名成员不止一个：按名字选一个等于我们替模组猜，"
                            + "候选=" + sameName(vanilla.get(mojmapName), presenceName, memberKind) + spellingNote);
        };
    }

    /** 类名投影：表里没有这一行就返回空，不许「查不到就当同名」——那会把缺口伪装成 identity。 */
    private static Optional<String> projectClass(HostNameMappings table, String name) {
        return switch (table.resolveClass(name)) {
            case HostNameMappings.ClassResolution.Mapped mapped -> Optional.of(mapped.target());
            case HostNameMappings.ClassResolution.Identity identity -> Optional.of(name);
            case HostNameMappings.ClassResolution.Absent absent -> Optional.empty();
        };
    }

    private enum Presence {
        IN_VANILLA,
        IN_PATCHED_ONLY,
        NOWHERE,
        NEEDS_DESCRIPTOR
    }

    /**
     * 目标在不在给定字节里。
     *
     * <p>「查不到」必须能区分「真的没有」与「我们没查对」：这里两侧都查（原版、补丁后），
     * 并且把「同名但没写描述符」单列一档——`JEI` 那类 cfg 大量写裸字段名，方法则不写描述符的很少，
     * 按名字猜参数形态是这个仓明令禁止的做法（{@code MEMBER_NAME_AMBIGUOUS} 同一条纪律）。
     */
    private static Presence presence(
            Map<String, ClassFacts> vanilla,
            Map<String, ClassFacts> patched,
            String owner,
            String name,
            String descriptor,
            AccessTransformerResolver.MemberKind kind) {
        Presence inVanilla = lookup(vanilla.get(owner), name, descriptor, kind);
        if (inVanilla != Presence.NOWHERE) {
            return inVanilla;
        }
        Presence inPatched = lookup(patched.get(owner), name, descriptor, kind);
        return inPatched == Presence.IN_VANILLA ? Presence.IN_PATCHED_ONLY : inPatched;
    }

    /**
     * 同名成员的计数必须**分种类**：字段 {@code count} 与方法 {@code count()} 是两个成员，
     * 混在一起数会让一个本来唯一的字段被判成「同名多个、缺描述符」——那是把好输入判坏。
     */
    private static Presence lookup(ClassFacts facts, String name, String descriptor, AccessTransformerResolver.MemberKind kind) {
        if (facts == null) {
            return Presence.NOWHERE;
        }
        if (descriptor.isEmpty()) {
            int sameName = facts.memberNames().getOrDefault(kind.name() + "|" + name, 0);
            return switch (sameName) {
                case 0 -> Presence.NOWHERE;
                case 1 -> Presence.IN_VANILLA;
                default -> Presence.NEEDS_DESCRIPTOR;
            };
        }
        return facts.members().containsKey(name + descriptor) ? Presence.IN_VANILLA : Presence.NOWHERE;
    }

    private static String presenceNames(ClassFacts facts, String name, String descriptor) {
        if (facts == null) {
            return "无字节事实";
        }
        TreeSet<String> found = new TreeSet<>();
        for (Map.Entry<String, Integer> entry : facts.members().entrySet()) {
            if (entry.getKey().startsWith(name + (descriptor.isEmpty() ? "" : descriptor))) {
                found.add(entry.getKey() + " access=" + accessNames(entry.getValue()));
            }
        }
        return String.join(",", found);
    }

    private static String sameName(ClassFacts facts, String name, AccessTransformerResolver.MemberKind kind) {
        if (facts == null) {
            return "无字节事实";
        }
        String marker = kind == AccessTransformerResolver.MemberKind.METHOD ? "(" : ":";
        TreeSet<String> found = new TreeSet<>();
        for (String key : facts.members().keySet()) {
            if (key.startsWith(name)
                    && (key.length() == name.length() || key.charAt(name.length()) == marker.charAt(0))) {
                found.add(key);
            }
        }
        return String.join(",", found);
    }

    /**
     * access 位的可读写法：只要四档可见性 + static/final 这几项，够人读，不去重造一份位表。
     */
    static String accessNames(int access) {
        List<String> names = new ArrayList<>();
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            names.add("public");
        }
        if ((access & Opcodes.ACC_PROTECTED) != 0) {
            names.add("protected");
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            names.add("private");
        }
        if ((access & Opcodes.ACC_STATIC) != 0) {
            names.add("static");
        }
        if ((access & Opcodes.ACC_FINAL) != 0) {
            names.add("final");
        }
        return names.isEmpty() ? "default" : String.join("|", names);
    }

    // ------------------------------------------------------------------------------------------
    // 补丁面：AT 承载不了的那一半
    // ------------------------------------------------------------------------------------------

    /**
     * 原版 vs 补丁后：新增的类、新增的成员、被放宽的 access。
     *
     * <p>三类的结局不同，所以分行写而不是并成一个数：新增类/成员**AT 打不到**（装配通道的活），
     * 被放宽的 access 恰恰是 AT <b>能</b>承载的——照原版字节 define 前自己改位就行。
     * 把这三类并成一个「补丁面 N 条」会让读者以为它们都没救。
     */
    record PatchedSurface(List<Row> rows, boolean measured) {

        static PatchedSurface notMeasured() {
            return new PatchedSurface(List.of(), false);
        }
    }

    static PatchedSurface comparePatched(
            Map<String, ClassFacts> vanilla, Map<String, ClassFacts> patched, HostNameMappings toIntermediary) {
        List<Row> rows = new ArrayList<>();
        for (ClassFacts after : patched.values()) {
            ClassFacts before = vanilla.get(after.name());
            String intermediary = projectClass(toIntermediary, after.name()).orElse("");
            if (before == null) {
                rows.add(new Row("PATCHED_CLASS", "NOT_CARRIED",
                        CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(), "PATCHED_ONLY_CLASS",
                        after.name(), intermediary, "", "patched-jar",
                        "补丁新增的类：原版字节里没有，AT 承不了"));
                continue;
            }
            if (before.access() != after.access()) {
                rows.add(new Row("PATCHED_CLASS_ACCESS", "CARRIED",
                        "", "ACCESS_WIDENED_PATCHED", after.name(), intermediary, "", "patched-jar",
                        "补丁放宽了类可见性 " + accessNames(before.access()) + " → " + accessNames(after.access())
                                + "：AT 在 define 前改位即可承载"));
            }
            for (Map.Entry<String, Integer> member : after.members().entrySet()) {
                Integer old = before.members().get(member.getKey());
                if (old == null) {
                    rows.add(new Row("PATCHED_MEMBER", "NOT_CARRIED",
                            CapabilityGapCodes.Code.ACCESS_TRANSFORMER_TARGET_ABSENT.code(),
                            "PATCHED_ONLY_MEMBER", after.name() + "#" + member.getKey(), intermediary, "",
                            "patched-jar", "补丁新增的成员：AT 打不到，只能由装配通道提供"));
                    continue;
                }
                if (!old.equals(member.getValue())) {
                    rows.add(new Row("PATCHED_MEMBER_ACCESS", "CARRIED", "", "ACCESS_WIDENED_PATCHED",
                            after.name() + "#" + member.getKey(), intermediary, "", "patched-jar",
                            "补丁放宽了成员访问位 " + accessNames(old) + " → " + accessNames(member.getValue())
                                    + "：AT 能承载"));
                }
            }
        }
        return new PatchedSurface(List.copyOf(rows), true);
    }

    // ------------------------------------------------------------------------------------------
    // 读输入
    // ------------------------------------------------------------------------------------------

    /** 一个类的字节事实：只留判据要用的三样（类 access、成员 access、同名字段计数）。 */
    record ClassFacts(String name, int access, Map<String, Integer> members, Map<String, Integer> memberNames) {}

    static Map<String, ClassFacts> readJar(Path jar) throws IOException {
        Map<String, ClassFacts> classes = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                Collector collector = new Collector();
                new ClassReader(zip.getInputStream(entry).readAllBytes())
                        .accept(collector, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                ClassFacts facts = collector.facts();
                if (facts != null) {
                    classes.put(facts.name(), facts);
                }
            }
        }
        return classes;
    }

    private static final class Collector extends ClassVisitor {
        private String name;
        private int access;
        private final Map<String, Integer> members = new TreeMap<>();
        private final Map<String, Integer> memberNames = new TreeMap<>();

        Collector() {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.name = name;
            this.access = access;
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            add(name, descriptor, access, AccessTransformerResolver.MemberKind.FIELD);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            add(name, descriptor, access, AccessTransformerResolver.MemberKind.METHOD);
            return null;
        }

        private void add(String name, String descriptor, int access, AccessTransformerResolver.MemberKind kind) {
            members.put(name + descriptor, access);
            memberNames.merge(kind.name() + "|" + name, 1, Integer::sum);
        }

        ClassFacts facts() {
            return name == null ? null : new ClassFacts(name, access, Map.copyOf(members), Map.copyOf(memberNames));
        }
    }

    /** 一份 AT 来源：正文 + 自证标签 + 这次没读的嵌套 jar 数。 */
    record AtSource(String text, String label, int nestedSkipped) {}

    static AtSource readAt(Path path) throws IOException {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".cfg") || name.endsWith(".txt")) {
            return new AtSource(Files.readString(path, StandardCharsets.UTF_8), path.getFileName().toString(), 0);
        }
        try (ZipFile zip = new ZipFile(path.toFile())) {
            int nested = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String entry = entries.nextElement().getName();
                if (entry.endsWith(".jar") && NESTED_PREFIXES.stream().anyMatch(entry::startsWith)) {
                    nested++;
                }
            }
            ZipEntry config = zip.getEntry(CONFIG);
            String text = config == null
                    ? ""
                    : new String(zip.getInputStream(config).readAllBytes(), StandardCharsets.UTF_8);
            return new AtSource(text, path.getFileName() + "!" + CONFIG, nested);
        }
    }

    // ------------------------------------------------------------------------------------------
    // 表
    // ------------------------------------------------------------------------------------------

    /**
     * 这次用哪张表：显式给路径就核内容，否则问 {@link MappingLibrary}。
     *
     * <p>**表对不上就带码拒绝整次产出**，理由与宿主索引那一格相同：拿一张过期表当基准，
     * 得出的每一条「模组要的成员不存在」都会指向模组，而模组是对的。
     */
    /**
     * 名字判据与它手里的表。{@code resolver} 必须与运行期同一套：{@code AccessTransformerResolver.of(...)} 会把
     * 同目录下的配套表一起装上（{@code mojmap→intermediary} + {@code srg→intermediary} + 拼写表 {@code mojmap→srg}），
     * 这正是 AT 那条链的两跳。自己只装一张表，SRG 写的规则会整批落「表翻不过去」——那是判据缺表，不是模组的问题。
     */
    record TableChoice(
            HostNameMappings mojmapToIntermediary,
            AccessTransformerResolver resolver,
            Optional<HostNameMappings> spelling,
            String describe) {

        /**
         * 一条规则的成员名在**原版字节那个命名空间**（mojmap）里怎么写。
         *
         * <p>AT 里的成员名可能是 SRG（`f_90817_`），而字节事实是按 mojmap 名建的索引：拿 SRG 名去查 mojmap 索引
         * 永远查不到，于是每条 SRG 规则都会被判成「两边都没有」——那不是字节的事实，是我们的判据拿错了拼写。
         * 拼写表（{@code mojmap→srg}）反查一次就能给出对应的 mojmap 名；查不到就保留原文，并在理由里写明。
         */
        Optional<String> vanillaSpelling(
                String owner, String written, String descriptor, AccessTransformerResolver.MemberKind kind) {
            if (!isSrgName(written)) {
                return Optional.of(written);
            }
            HostNameMappings.MemberKind tableKind = kind == AccessTransformerResolver.MemberKind.METHOD
                    ? HostNameMappings.MemberKind.METHOD
                    : HostNameMappings.MemberKind.FIELD;
            return spelling.flatMap(table -> {
                if (descriptor.isEmpty()) {
                    // 裸字段名（AT 的常见写法）：拼写表的字段行带描述符，按「无描述符」去匹配会一条都命中不了。
                    // 这一档按 owner + 名字取，唯一解才算数——多个就不猜，退回原文并在理由里说明。
                    java.util.Set<String> names = table.sourceMemberNames(owner, written, tableKind);
                    return names.size() == 1 ? Optional.of(names.iterator().next()) : Optional.<String>empty();
                }
                return table.sourceMemberName(owner, written, descriptor, tableKind);
            });
        }
    }

    static TableChoice chooseTable(Map<String, List<String>> options, String version) throws IOException {
        // `--table` 显式给的优先；没给就先看**版本目录**（`libs/version-tables/<版本>/maps/manifest.json`）。
        // 为什么不是直接问 MappingLibrary：它只认全局清单 `libs/maps/manifest.json`（1.20.1 那一层），
        // 而 1.21.1 这类成套表随版本分目录，全局清单里根本没有它们——只问 MappingLibrary 会得到「这一版没有表」。
        Optional<String> explicit = optional(options, "table")
                .or(() -> versionDirectoryTable(version).map(Path::toString));
        String describe;
        HostNameMappings.NamespaceViews views;
        AccessTransformerResolver resolver = null;
        Optional<HostNameMappings> spelling = Optional.empty();
        if (explicit.isPresent()) {
            Path table = Path.of(explicit.get());
            describe = switch (MappingLibrary.classify(table)) {
                case MappingLibrary.Supplied.Declared declared ->
                        declared.file() + "（清单登记 sha256=" + head(declared.sha256()) + "，"
                                + declared.namespaces() + "）";
                case MappingLibrary.Supplied.External external ->
                        table.getFileName() + "（外部表 sha256=" + head(external.sha256())
                                + "，清单里没有它的字节：不核过不等于已核）";
                case MappingLibrary.Supplied.Replaced replaced -> throw new Refused(
                        Refusals.MAPPING_TABLE_SHA_MISMATCH,
                        table + " 的名字是清单里那份 " + replaced.file() + "，字节不是（清单 "
                                + head(replaced.declaredSha256()) + " vs 实际 " + head(replaced.actualSha256())
                                + "）：有人换过或改坏了它，拿它当基准会把缺口记到模组头上");
                case MappingLibrary.Supplied.Missing missing -> throw new Refused(
                        Refusals.MAPPING_TABLE_ABSENT, table + " 不存在");
            };
            views = HostNameMappings.fromTinyV2AllPairs(table);
            ModProjectionTables.Assembled assembled = ModProjectionTables.assemble(table);
            for (String note : assembled.notes()) {
                System.out.println("assemble.note " + note);
            }
            resolver = new AccessTransformerResolver(assembled.projectionTables(), java.util.Set.of());
            spelling = assembled.spelling();
        } else {
            MappingLibrary.Resolution resolution = MappingLibrary.find(version, "mojmap", "intermediary");
            if (!(resolution instanceof MappingLibrary.Resolution.Hit hit)) {
                MappingLibrary.Resolution.Absent absent = (MappingLibrary.Resolution.Absent) resolution;
                throw new Refused(absent.code(), absent.detail());
            }
            describe = hit.library().table().file() + "（版本 " + version + "，清单 sha256="
                    + head(hit.library().table().sha256()) + "）";
            views = hit.library().views();
        }
        Optional<HostNameMappings> pair = views.pair("mojmap", "intermediary");
        if (pair.isEmpty()) {
            throw new Refused(Refusals.MAPPING_TABLE_ABSENT,
                    describe + " 的表头里没有 mojmap → intermediary 这一对（表头=" + views.namespaces()
                            + "）：AT 的类名与描述符是 mojmap 写法，缺这一对就一条都翻不过去");
        }
        if (resolver == null) {
            // 走 `MappingLibrary`（按版本键选表）时也要装**成套**投影表：只装 `mojmap → intermediary`
            // 这一对时，cfg 里写着 SRG 成员名的那一批会整批落 `TABLE_GAP`——那不是缺行，是我们少装了一张表。
            Path anchor = anchorForVersion(version);
            if (anchor == null) {
                resolver = new AccessTransformerResolver(List.of(pair.get()), java.util.Set.of());
            } else {
                ModProjectionTables.Assembled assembled = ModProjectionTables.assemble(anchor);
                resolver = new AccessTransformerResolver(assembled.projectionTables(), java.util.Set.of());
                spelling = assembled.spelling();
            }
        }
        if (!resolver.hasTables()) {
            throw new Refused(Refusals.MAPPING_TABLE_ABSENT, describe + " 装不进任何一张投影表");
        }
        return new TableChoice(pair.get(), resolver, spelling, describe);
    }

    /** SRG 成员名形态（{@code m_12345_} / {@code f_118468_}）：与 {@code HostNameMappings} 同一判据。 */
    static boolean isSrgName(String name) {
        if (name.length() < 4 || (name.charAt(0) != 'm' && name.charAt(0) != 'f') || name.charAt(1) != '_') {
            return false;
        }
        if (name.charAt(name.length() - 1) != '_') {
            return false;
        }
        for (int index = 2; index < name.length() - 1; index++) {
            if (!Character.isDigit(name.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    /** 指纹只印前 12 位：整串留在产物自述里，人读的那一行够判别即可。 */
    private static String head(String sha) {
        return sha.length() <= 12 ? sha : sha.substring(0, 12) + "…";
    }

    /**
     * 取表用的叠层顺序：`shared/maps` → `<版本>/maps`，后者覆盖前者。
     *
     * <p>锚表（{@link #anchorForVersion}）与清单（{@link #versionDirectoryTable}）共用这一份：
     * 两处若各按各的顺序取，「用的是哪张表」就会有两种答案，而读数看起来都正常。
     */
    private static java.util.List<Path> mapLayers(String version) {
        return java.util.List.of(
                Path.of("libs/version-tables", "shared", "maps"),
                Path.of("libs/version-tables", version, "maps"));
    }

    /**
     * 版本目录的清单里登记的那张 `official → intermediary` 表（`libs/version-tables/<版本>/maps/manifest.json`）。
     *
     * <p>只挑**一张**：优先 `official → intermediary`，其次 `mojmap → intermediary`；同一档里出现两张就不猜
     * （返回空，交给后面的 `MappingLibrary` 或 `--table` 决定）——「随便挑一张」在本仓是禁手。
     *
     * <p>这里只读清单的**选表**字段（`from` / `to` / `file` / `sha256`），不重实现清单语义：命名空间视图、
     * 成套配套表的装配仍然走 {@code MappingLibrary.classify} 与 {@code ModProjectionTables.assemble}。
     */
    static Optional<Path> versionDirectoryTable(String version) {
        Optional<Path> chosen = Optional.empty();
        for (Path directory : mapLayers(version)) {
            Optional<Path> here = tableFromManifest(directory);
            if (here.isPresent()) {
                chosen = here;
            }
        }
        return chosen;
    }

    /** 一层里按清单选表；这一层没有清单就返回空，让更靠后的层说话（不猜、不跨层拼）。 */
    private static Optional<Path> tableFromManifest(Path directory) {
        Path manifest = directory.resolve(MappingLibrary.MANIFEST_FILE);
        if (!Files.isRegularFile(manifest)) {
            return Optional.empty();
        }
        com.fasterxml.jackson.databind.JsonNode root;
        try {
            root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(Files.readString(manifest, StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException("版本目录的映射清单读不出来：" + manifest, unreadable);
        }
        java.util.List<com.fasterxml.jackson.databind.JsonNode> candidates = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode entry : root.path("tables")) {
            String from = entry.path("from").asText("");
            String to = entry.path("to").asText("");
            if ("intermediary".equals(to) && ("official".equals(from) || "mojmap".equals(from))) {
                candidates.add(entry);
            }
        }
        for (String preferred : java.util.List.of("official", "mojmap")) {
            java.util.List<com.fasterxml.jackson.databind.JsonNode> picked = candidates.stream()
                    .filter(entry -> entry.path("from").asText("").equals(preferred))
                    .filter(entry -> !entry.path("file").asText("").isBlank())
                    .distinct()
                    .toList();
            if (picked.size() != 1) {
                continue;
            }
            com.fasterxml.jackson.databind.JsonNode chosen = picked.get(0);
            Path table = directory.resolve(chosen.path("file").asText());
            if (!Files.isRegularFile(table)) {
                throw new Refused(Refusals.MAPPING_TABLE_ABSENT,
                        "版本目录的清单点了 " + chosen.path("file").asText() + "，文件却不在：" + table);
            }
            // 按内容寻址：清单说的 sha256 与文件字节必须一致。版本目录的清单是这一版的唯一自述，
            // 它和字节对不上时，拿它算出来的每一条「模组要的成员不存在」都会指向模组。
            String declared = chosen.path("sha256").asText("");
            if (!declared.isBlank() && !declared.equalsIgnoreCase(sha256Of(table))) {
                throw new Refused(Refusals.MAPPING_TABLE_SHA_MISMATCH,
                        table + " 与版本清单 " + manifest + " 登记的不符（清单 " + head(declared) + " vs 实际 "
                                + head(sha256Of(table)) + "）");
            }
            return Optional.of(table);
        }
        return Optional.empty();
    }

    /**
     * 版本键对应锚表的**文件位置**，走与清单同一套叠层：`shared/maps` → `<版本>/maps`。
     *
     * <p>为什么必须同层：锚表与清单若来自不同层，「用的是哪张表」就会有两种答案，而读数看起来都正常；
     * 每次解析都打一行 `TABLE_LAYERS` 自证（`used=` 与 `missing=` 同时出现），让这句话可核对。
     *
     * <p>两层都没有 → `null`，由调用方按「只有一张表」的老形态如实传下去，不猜。
     */
    private static Path anchorForVersion(String version) {
        java.util.List<Path> layers = mapLayers(version);
        java.util.List<String> used = new java.util.ArrayList<>();
        java.util.List<String> missing = new java.util.ArrayList<>();
        java.util.Optional<Path> chosen = java.util.Optional.empty();
        for (Path directory : layers) {
            java.util.List<Path> tables = anchorTables(directory);
            if (tables.isEmpty()) {
                missing.add(directory.toString().replace(java.io.File.separatorChar, '/'));
                continue;
            }
            used.add(directory.toString().replace(java.io.File.separatorChar, '/'));
            chosen = java.util.Optional.of(tables.get(0));
        }
        System.out.println("TABLE_LAYERS version=" + version + " category=maps"
                + " used=" + String.join(",", used) + " missing=" + String.join(",", missing));
        return chosen.orElse(null);
    }

    /** 一个层里的锚表候选；同层多份不猜（列出来拒绝，取舍会把错误埋进读数）。 */
    private static java.util.List<Path> anchorTables(Path directory) {
        if (!Files.isDirectory(directory)) {
            return java.util.List.of();
        }
        try (java.util.stream.Stream<Path> listing = Files.list(directory)) {
            java.util.List<Path> tables = listing
                    .filter(path -> path.getFileName().toString().startsWith("official-mojmap-intermediary-"))
                    .filter(path -> path.getFileName().toString().endsWith(".tiny"))
                    .sorted()
                    .toList();
            if (tables.size() > 1) {
                throw new IllegalStateException("叠层 " + directory + " 里锚表命中 " + tables.size() + " 份（"
                        + tables.stream().map(path -> path.getFileName().toString()).toList()
                        + "）：同层多份不猜，取舍会把错误埋进读数");
            }
            return tables;
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("层目录读不出来：" + directory, unreadable);
        }
    }

    // ------------------------------------------------------------------------------------------
    // 写产物
    // ------------------------------------------------------------------------------------------

    private static void write(
            String version,
            Path client,
            Optional<Path> patched,
            TableChoice table,
            List<String> sources,
            int nestedSkipped,
            int atLines,
            Surface surface,
            Path out)
            throws IOException {
        StringBuilder text = new StringBuilder(String.join("\t", COLUMNS)).append('\n');
        for (Row row : surface.rows()) {
            List<String> cells = row.cells();
            if (cells.size() != COLUMNS.size()) {
                throw new IllegalStateException("行的字段数与表头不一致（" + cells.size() + " != " + COLUMNS.size()
                        + "），写出去会是一张「表头对、行错位」的表：" + cells);
            }
            text.append(String.join("\t", cells)).append('\n');
        }
        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        String sha = sha256(bytes);
        Files.createDirectories(out);
        Path file = out.resolve("at-surface-" + version + "-" + sha.substring(0, 8) + ".tsv");
        Files.write(file, bytes);
        Files.writeString(out.resolve(file.getFileName().toString().replace(".tsv", ".properties")),
                provenance(version, file.getFileName().toString(), sha, client, patched, table, sources,
                        nestedSkipped, atLines, surface),
                StandardCharsets.UTF_8);
        System.out.println("at-surface version=" + version + " file=" + file.getFileName() + " rows="
                + surface.rows().size() + " at.lines=" + atLines + " nested.skipped=" + nestedSkipped);
        for (Map.Entry<String, Integer> entry : surface.counts().entrySet()) {
            System.out.println("at-surface count " + entry.getKey() + "=" + entry.getValue());
        }
    }

    private static String provenance(
            String version,
            String tableFile,
            String sha,
            Path client,
            Optional<Path> patched,
            TableChoice table,
            List<String> sources,
            int nestedSkipped,
            int atLines,
            Surface surface) {
        int patchedRows = (int) surface.rows().stream().filter(row -> row.kind().startsWith("PATCHED")).count();
        StringBuilder text = new StringBuilder()
                .append("table.file=").append(tableFile).append('\n')
                .append("table.sha256=").append(sha).append('\n')
                .append("version=").append(version).append('\n')
                .append("mapping.describe=").append(table.describe()).append('\n')
                .append("source.client.name=").append(client.getFileName()).append('\n')
                .append("source.client.sha256=").append(sha256Of(client)).append('\n')
                .append("source.patched.name=")
                .append(patched.map(path -> path.getFileName().toString()).orElse("（未给：补丁面记未测量）"))
                .append('\n')
                .append("source.patched.sha256=")
                .append(patched.map(AccessTransformerSurfaceMain::sha256Of).orElse(""))
                .append('\n');
        for (String source : sources) {
            text.append("source.at=").append(source).append('\n');
        }
        text.append("source.at.nested.skipped=").append(nestedSkipped).append('\n')
                .append("at.lines=").append(atLines).append('\n')
                .append("rows=").append(surface.rows().size()).append('\n')
                .append("rows.patched=").append(patchedRows).append('\n');
        for (Map.Entry<String, Integer> entry : surface.counts().entrySet()) {
            text.append("count.").append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        text.append("generator=").append(AccessTransformerSurfaceMain.class.getName()).append('\n')
                .append("generator.class.sha256=").append(generatorSha()).append('\n');
        return text.toString();
    }

    private static String sha256Of(Path file) {
        try {
            return sha256(Files.readAllBytes(file));
        } catch (IOException error) {
            throw new java.io.UncheckedIOException("读不到 " + file, error);
        }
    }

    /**
     * 生成者类自己的指纹：产物自证「是这一版生成器产出的」。
     *
     * <p>读不到资源时不编一个值出来——那会让「指纹」变成一个永远相等的常量。
     */
    static String generatorSha() {
        try (java.io.InputStream stream = AccessTransformerSurfaceMain.class
                .getResourceAsStream("AccessTransformerSurfaceMain.class")) {
            if (stream == null) {
                return "unavailable";
            }
            return sha256(stream.readAllBytes());
        } catch (IOException error) {
            throw new java.io.UncheckedIOException("读不到生成器自己的字节", error);
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256，产物无法按内容寻址", missing);
        }
    }

    // ------------------------------------------------------------------------------------------
    // 参数
    // ------------------------------------------------------------------------------------------

    /** `--键 值`；{@code --at} 可以给多次（一件模组一份 cfg），其余键给两次就是参数错。 */
    static Map<String, List<String>> options(String[] args) {
        Map<String, List<String>> parsed = new TreeMap<>();
        String key = null;
        for (String argument : args) {
            if (argument.startsWith("--")) {
                key = argument.substring(2).toLowerCase(Locale.ROOT);
                continue;
            }
            if (key == null) {
                throw new IllegalArgumentException("参数 " + argument + " 前面没有 --键");
            }
            parsed.computeIfAbsent(key, ignored -> new ArrayList<>()).add(argument);
            key = null;
        }
        for (Map.Entry<String, List<String>> entry : parsed.entrySet()) {
            if (entry.getValue().size() > 1 && !entry.getKey().equals("at")) {
                throw new IllegalArgumentException("--" + entry.getKey() + " 给了不止一次");
            }
        }
        return parsed;
    }

    private static String single(Map<String, List<String>> options, String key) {
        List<String> values = options.get(key);
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("--" + key + " 必须给");
        }
        return values.get(0);
    }

    private static Optional<String> optional(Map<String, List<String>> options, String key) {
        List<String> values = options.get(key);
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }
}
