package dev.unimute.boot;

import dev.unimute.failure.RefusalLine;
import java.io.PrintStream;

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
        out.println("REFUSED");
        out.println("refusal " + RefusalLine.head(owner, code) + " "
                + RefusalLine.fields().clause("-").subject(subject).detail(detail).render());
        out.flush();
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
