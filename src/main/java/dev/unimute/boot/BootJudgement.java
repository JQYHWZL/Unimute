package dev.unimute.boot;

import dev.unimute.failure.CodeLabels;
import dev.unimute.failure.FailureDisposition;
import dev.unimute.failure.RefusalLine;
import java.io.PrintStream;
import java.util.Optional;

/**
 * 引导链的**判决面**：拒绝时 stdout 出 {@code REFUSED} 与一条机器字段行，stderr 留一份人读的副本。
 *
 * <h2>为什么它必须是一个独立的面</h2>
 *
 * <p>引导链有四个可执行入口（{@code BootMain}、{@code UnimuteEntry} 之外的 {@code Pcl2VersionJson}、
 * {@code MainClassProbe}、{@code AliasAudit}），它们各自会以 {@code 1} 退出。此前这些面把拒绝只写到
 * stderr、或干脆让 {@link BootRefusal} 从 {@code main} 抛出去（JVM 打一段栈、退出码也是 {@code 1}）——
 * 于是按 {@code docs/loader-cli-contract.md} §2 写的脚本看到「exit=1 且 stdout 没有判决行」，
 * 就把一条<b>带码拒绝</b>记成「<b>没跑起来</b>」，结论整个反过来。
 *
 * <p>判决只有一处拼法：字段行交给 {@code failure/RefusalLine}，桶名只说「这一行由谁打出」——
 * 不借用宿主侧 {@code RefusalTally} 的统计桶，也不填三分法里的 {@code LOADER_DEFECT}/{@code MOD_DEFECT}：
 * 引导链在装载之前就停下，此时「谁的锅」还没有证据可算，硬填一个归属就是编。
 */
public final class BootJudgement {

    /** 判决行的桶名：引导链自己的判决。 */
    public static final String OWNER = "BOOT";

    /** 子 JVM 判了拒绝、我们接住时用的桶名。 */
    public static final String CHILD_OWNER = "CHILD";

    /** 子 JVM 打了 {@code REFUSED}，但那行里读不出码：明说读不出，不替它编一个。 */
    public static final String CHILD_CODE_UNREADABLE = "CHILD_REFUSAL_CODE_UNREADABLE";

    private BootJudgement() {}

    /**
     * 把一条判决写到 stdout：首行 {@code REFUSED}，其下一行机器字段行。
     *
     * <p>字段顺序由 {@code RefusalLine} 独占：各处自己拼 {@code clause=…} 的话，同一个字段在不同面上顺序
     * 不同，下游切串就会静默读错栏。
     */
    public static void print(PrintStream out, String owner, String code, String subject, String detail) {
        // code= 这一格必须出现在字段行里：脚本与 IDE 取码只认契约 §3.1 的这两处（行头与 code=），
        // 此前这里只印行头，于是同一条拒绝在引导链面读得到码、在别处读不到。
        RefusalLine.Fields fields = RefusalLine.fields().code(code).clause("-").subject(subject);
        String reason = reasonOf(code);
        if (reason != null) {
            fields = fields.reason(reason);
        }
        out.println("REFUSED");
        out.println("refusal " + RefusalLine.head(owner, code) + " " + fields.detail(detail).render());
        out.flush();
    }

    /**
     * {@code reason=} 那一格：给码表里那句话（{@link CodeLabels}），取不到就**整格不印**。
     *
     * <p>{@code RefusalLine.Fields} 拒绝空串，所以这里不能用 {@code ""} 占位；取不到时整格让位，
     * 比编一句「未知」好——契约 §4 说取不到文案时宁可只显示码名，也不许自己编一句冒充加载器的说法。
     */
    private static String reasonOf(String code) {
        return CodeLabels.of(code).map(CodeLabels.Label::player).filter(text -> !text.isBlank()).orElse(null);
    }

    /**
     * 这条拒绝说的是**哪个对象**：{@code subject} 一格不允许空串，也不许拿证据原句顶替（那是 {@code detail} 的活）。
     *
     * <p>每一枚码在这里写清它管的是哪一类对象，取自该码自己的 javadoc。用 switch 表达式而不是查表：
     * 新增一枚 {@link BootCode} 而忘了写 subject 会**编译不过**，于是这张表不可能悄悄缺一行。
     */
    public static String subjectOf(BootCode code) {
        return switch (code) {
            case VERSION_JSON_MISSING, VERSION_JSON_INVALID -> "version-json";
            case VERSION_JAR_MISSING -> "version-jar";
            case LIBRARY_JAR_MISSING, LIBRARY_JAR_UNUSABLE -> "library-jar";
            case NATIVES_DIRECTORY_MISSING -> "natives-directory";
            case JAVA_RUNTIME_MISSING -> "java-runtime";
            case PLACEHOLDER_UNBOUND -> "argument-template";
            case ENTRYPOINT_UNREACHABLE, ENTRYPOINT_RESOLUTION_SHAPE_UNSUPPORTED -> "entrypoint-class";
            case GAME_DIRECTORY_MISSING -> "game-directory";
            case ASSETS_DIRECTORY_MISSING -> "assets-directory";
            case BOOT_LOADER_PROFILE_REFUSED, BOOT_LOADER_LIBRARY_REFUSED -> "launch-profile";
            case LAUNCHER_ALIAS_INCOMPLETE -> "launcher-alias";
            case HOST_JAR_UNRESOLVED -> "host-jar";
            case MAPPINGS_UNREADABLE -> "mappings-file";
            case PINNED_LIBRARY_INVALID -> "pinned-library";
            case MODS_DIRECTORY_UNREADABLE -> "mods-directory";
            case HEADLESS_VERSION_GATE_CLASS_MISSING, HEADLESS_VERSION_GATE_CLASS_AMBIGUOUS,
                    HEADLESS_VERSION_DETECTOR_MISSING, HEADLESS_VERSION_GATE_STILL_THROWS,
                    HEADLESS_VERSION_DETECTION_INCOMPLETE -> "headless-version-gate";
            case CHILD_STREAM_UNREADABLE -> "child-stdout";
            case EXIT_GUARD_INTERRUPTED -> "exit-guard";
            case USAGE -> "command-line";
        };
    }

    /**
     * 同一张表的<b>码名</b>形态：入口手里的码是字符串（另有一半来自宿主那一侧，根本不在 {@link BootCode} 里）。
     *
     * <p>认不出的码按 {@link BootMain#EXIT_REFUSED} 处理：那是「带码拒绝」的默认档，崩溃由调用方按
     * {@code Kind.CRASHED} 单独给 {@code 3}——两件事不许在这一张表里互相折。
     */
    public static String subjectOf(String code) {
        return byName(code).map(BootJudgement::subjectOf).orElse(layerOf(code));
    }

    /** 见 {@link #subjectOf(String)}：{@code BootCode} 走枚举那一张表，其余走层归属。 */
    public static int exitCodeOf(String code) {
        return byName(code).map(BootJudgement::exitCodeOf).orElse(BootMain.EXIT_REFUSED);
    }

    /**
     * 「这一条属于哪一层」：{@code game-main}（游戏主类/注入）、{@code boot}（我们自己的引导链）、
     * {@code host-loader}（宿主装配）。
     *
     * <p>两处在问同一个问题：崩溃行的 {@code source=} 与入口判决行的 {@code subject=}。此前只有崩溃行
     * 有这张三分表，判决行没有 subject——于是入口要么编一个，要么干脆不打那条判决行。三档的排查入口
     * 完全不同，所以只能有一处算它。
     */
    public static String layerOf(String code) {
        return layerOf(code, null);
    }

    /**
     * 带异常的那一版：{@code INTERNAL_DEFECT} 这类码自己答不出层，要看**首帧**崩在哪。
     *
     * <p>判据只有一处（{@code failure/FailureDisposition}）：这张三分表此前是「两枚码写死、其余一律
     * {@code host-loader}」的兜底，于是 {@code entry} 与 {@code source} 两个面都在猜；而
     * {@code INTERNAL_DEFECT} 被写死成 {@code boot}——崩在 {@code dev.unimute.host.*} 的 NPE 也会被
     * 记成引导链，读日志的人第一件事就是翻错的那一层。
     *
     * <p>{@code thrown} 为空时（例如判决行在崩溃发生的那一刻还没有帧）落到 {@code boot}：那是这一档的
     * 旧口径，唯一的原因是 {@code subject=} 不允许空段，而崩溃行紧跟着的那一行会用帧给出真实值。
     */
    public static String layerOf(String code, Throwable thrown) {
        FailureDisposition.Layer layer = FailureDisposition.layerOf(code);
        if (layer == FailureDisposition.Layer.UNDETERMINED) {
            FailureDisposition.Layer fromFrame = FailureDisposition.layerOfThrown(thrown);
            return fromFrame == FailureDisposition.Layer.UNDETERMINED ? "boot" : fromFrame.label();
        }
        return layer.label();
    }

    /** 码名 → 枚举：{@link #subjectOf(String)} 与 {@link #exitCodeOf(String)} 的唯一转换点。 */
    private static Optional<BootCode> byName(String code) {
        for (BootCode candidate : BootCode.values()) {
            if (candidate.text().equals(code)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** 退出码：用法错误是 {@link BootMain#EXIT_USAGE}（参数错，不是判决），其余拒绝是 {@link BootMain#EXIT_REFUSED}。 */
    public static int exitCodeOf(BootCode code) {
        return code == BootCode.USAGE ? BootMain.EXIT_USAGE : BootMain.EXIT_REFUSED;
    }

    /**
     * 可执行入口（{@code main}）的拒绝出路：打判决、写副本，然后以该档退出码结束进程。
     *
     * <p>给 {@code main} 里的 {@code catch (BootRefusal)} 用：拒绝从这里离开进程，不许从 {@code main}
     * 抛出去（那会让 JVM 打一段栈、退出码同为 {@code 1}，而 stdout 一条判决都没有）。
     * 名字以 {@code refuse} 开头是给静态检查看的——它只认这个名字形态的汇。
     */
    public static void refuseAndExit(BootRefusal refusal) {
        System.exit(report(System.out, System.err, refusal));
    }

    /**
     * 一个入口的拒绝汇：判决写 stdout、人读副本写 stderr，返回退出码。
     *
     * <p>四个入口共用这一处，免得「哪个入口忘了打判决行」再看下一次事故。
     */
    public static int report(PrintStream out, PrintStream err, BootRefusal refusal) {
        if (refusal.code() == BootCode.USAGE) {
            err.println(refusal.getMessage());
            return BootMain.EXIT_USAGE;
        }
        print(out, OWNER, refusal.code().text(), subjectOf(refusal.code()), refusal.detail());
        err.println(refusal.getMessage());
        return BootMain.EXIT_REFUSED;
    }
}
