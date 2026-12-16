package dev.unimute.preflight.host;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 只读成员名查询入口：把 {@link MappingLibrary} 的成员查询暴露成一个可被脚本消费的 CLI。
 *
 * <h2>为什么要有它</h2>
 *
 * <p>Python 侧的生成器（{@code tools/classgate/make_shims.py}）需要「成员名从一个命名空间折到另一个」。
 * 库是 Java 类、没有命令行，于是那边要么自带一份映射读取，要么调这个入口——**两份实现必然漂**：
 * 一处按「名字 + 描述符」定位、另一处按名字定位，症状是两个工具对同一张表给出不同答案。
 * 所以这里只做桥：解析入参 → 问库 → 按固定字段打出来，**没有第二份映射逻辑**。
 *
 * <h2>契约（脚本读这个，字段一个都不许改）</h2>
 *
 * <pre>
 *   MappingLookupMain --from &lt;ns&gt; --to &lt;ns&gt; [--version &lt;v&gt;] [--maps-dir &lt;dir&gt;]
 *                     (--lookup-file &lt;file&gt; | --owner &lt;o&gt; --member &lt;n&gt; --descriptor &lt;d&gt;)
 * </pre>
 *
 * <ul>
 *   <li>入参文件每行制表符分隔：<b>三列</b> {@code owner name descriptor}（精确查询），或
 *       <b>两列</b> {@code name descriptor}（无 owner 查询：唯一才回答）；</li>
 *   <li>stdout 每行在入参列之后多一列结果：命中为<b>目标命名空间的斜杠形态</b>，
 *       否则 {@code ABSENT}，多条不猜时为 {@code AMBIGUOUS:<候选数>:<候选以 ; 连接>}；</li>
 *   <li><b>行数守恒</b>：每个非空入参行恰好一行输出（{@code ABSENT} 也是判定，不是异常）；
 *       空行跳过并在 stderr 记一行 {@code lookup skipped-blank=N}；</li>
 *   <li>输出不含时间戳、不含绝对路径、顺序与入参一致 → 同一输入两次运行逐字节相同；</li>
 *   <li>退出码：{@code 0} 全部有答案（含全部 ABSENT）/ {@code 1} 表不可用（stdout 一行
 *       {@code REFUSED <码>: <证据>}）/ {@code 2} 用法错。</li>
 * </ul>
 *
 * <h2>只读</h2>
 *
 * <p>不写任何文件、不改任何表：它只把库的查询结果搬到 stdout。表从哪来也不新造一套位置解析——
 * {@code --maps-dir} 只是库唯一那个位置开关（{@code -Dunimute.mapsDir}）的命令行形态。
 */
public final class MappingLookupMain {

    private static final String FROM_FLAG = "--from";
    private static final String TO_FLAG = "--to";
    private static final String VERSION_FLAG = "--version";
    private static final String MAPS_DIR_FLAG = "--maps-dir";
    private static final String LOOKUP_FILE_FLAG = "--lookup-file";
    private static final String OWNER_FLAG = "--owner";
    private static final String MEMBER_FLAG = "--member";
    private static final String DESCRIPTOR_FLAG = "--descriptor";

    /** 缺席那一列的固定判定词。它是**判定**，不是异常，也不是「这一行没跑」。 */
    static final String ABSENT = "ABSENT";

    static final int EXIT_ANSWERED = 0;
    static final int EXIT_REFUSED = 1;
    static final int EXIT_USAGE = 2;

    private MappingLookupMain() {}

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    /** 供用例与脚本直接调用：不退出 JVM，返回本应使用的退出码。 */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        Options options;
        try {
            options = Options.parse(args);
        } catch (IllegalArgumentException usage) {
            return failWith(usage.getMessage(), err);
        }
        if (options.help()) {
            out.println(usage());
            return EXIT_ANSWERED;
        }
        MappingLibrary.Resolution resolution;
        try {
            resolution = options.version().isPresent()
                    ? MappingLibrary.find(options.version().get(), options.from(), options.to())
                    : MappingLibrary.findDeclared(options.from(), options.to());
        } catch (IOException unreadable) {
            // 表字节读不出来是「表坏了」，不是「没有表」：码与正文都按前者写。
            return failWith(MappingTables.SHA_MISMATCH_CODE, "表字节读不出来（不是「没有表」）：" + unreadable, out);
        }
        if (resolution instanceof MappingLibrary.Resolution.Absent absent) {
            return failWith(absent.code(), absent.detail(), out);
        }
        MappingLibrary library = ((MappingLibrary.Resolution.Hit) resolution).library();

        List<String> queries;
        if (options.lookupFile().isPresent()) {
            try {
                queries = Files.readAllLines(options.lookupFile().get(), StandardCharsets.UTF_8);
            } catch (IOException unreadable) {
                return failWith("读不出 --lookup-file " + options.lookupFile().get() + "：" + unreadable, err);
            }
        } else {
            queries = List.of(String.join("\t", options.owner().orElse(""), options.member().orElse(""),
                    options.descriptor().orElse("")));
        }

        int skippedBlank = 0;
        for (String line : queries) {
            if (line.isBlank()) {
                skippedBlank++;
                continue;
            }
            try {
                out.println(answer(library, options.from(), options.to(), line));
            } catch (IllegalArgumentException malformed) {
                // 畸形入参行是用法错（2）：前面已答的行留在 stdout，这不构成「少答」——
                // 少答指的是把一行悄悄跳过，而这里的退出码明说这次调用没走完。
                return failWith(malformed.getMessage(), err);
            }
        }
        if (skippedBlank > 0) {
            err.println("lookup skipped-blank=" + skippedBlank);
        }
        return EXIT_ANSWERED;
    }

    /**
     * 一行查询 → 一行输出。两个形态各自走库里的**同一条**查询路径：
     * 三列用 {@code project(from,to,owner,name,descriptor)}，两列用 {@code lookupBare}。
     */
    static String answer(MappingLibrary library, String from, String to, String line) {
        String[] cells = line.split("\t", -1);
        if (cells.length == 3) {
            String owner = cells[0].strip();
            String name = cells[1].strip();
            String descriptor = cells[2].strip();
            String result = library.project(from, to, owner, name, descriptor).orElse(ABSENT);
            return owner + '\t' + name + '\t' + descriptor + '\t' + result;
        }
        if (cells.length == 2) {
            String name = cells[0].strip();
            String descriptor = cells[1].strip();
            return name + '\t' + descriptor + '\t' + describe(library.lookupBare(from, to, name, descriptor));
        }
        throw new IllegalArgumentException("入参行要么三列 owner/name/descriptor，要么两列 name/descriptor："
                + "实际 " + cells.length + " 列（" + line.replace('\t', '|') + "）");
    }

    private static String describe(MappingLibrary.BareMember bare) {
        if (bare instanceof MappingLibrary.BareMember.Unique unique) {
            return unique.target();
        }
        if (bare instanceof MappingLibrary.BareMember.Ambiguous ambiguous) {
            // 候选必须列全：只给个数的话，下游知道「有歧义」却不知道跟谁歧义，最容易被人随手取第一个。
            return "AMBIGUOUS:" + ambiguous.candidates().size() + ':' + String.join(";", ambiguous.candidates());
        }
        if (bare instanceof MappingLibrary.BareMember.Absent absent) {
            // 缺席的 (名字, 描述符) 已经在输出列里；这里回固定判定词，免得下游把 ABSENT 读成「这一行没跑」。
            return ABSENT;
        }
        throw new IllegalStateException("未覆盖的 BareMember 形态：" + bare);
    }

    /** 两个失败汇共用一个名字（SC008）：用法错印 {@code lookup-usage}，表不可用印带码的 {@code REFUSED}。 */
    private static int failWith(String message, PrintStream err) {
        err.println("lookup-usage " + message);
        err.println(usage());
        return EXIT_USAGE;
    }

    private static int failWith(String code, String detail, PrintStream out) {
        out.println("REFUSED " + code + ": " + detail);
        return EXIT_REFUSED;
    }

    /** 一次调用的入参；解析期就把互斥关系判掉，免得后面每种结局各写一遍。 */
    private record Options(
            String from,
            String to,
            java.util.Optional<String> version,
            java.util.Optional<Path> lookupFile,
            java.util.Optional<String> owner,
            java.util.Optional<String> member,
            java.util.Optional<String> descriptor,
            boolean help) {

        static Options parse(String[] args) {
            String from = null;
            String to = null;
            String version = null;
            String mapsDir = null;
            String lookupFile = null;
            String owner = null;
            String member = null;
            String descriptor = null;
            boolean help = false;
            for (int index = 0; index < args.length; index++) {
                String flag = args[index];
                switch (flag) {
                    case "-h", "--help" -> help = true;
                    case FROM_FLAG -> from = value(args, ++index, flag);
                    case TO_FLAG -> to = value(args, ++index, flag);
                    case VERSION_FLAG -> version = value(args, ++index, flag);
                    case MAPS_DIR_FLAG -> mapsDir = value(args, ++index, flag);
                    case LOOKUP_FILE_FLAG -> lookupFile = value(args, ++index, flag);
                    case OWNER_FLAG -> owner = value(args, ++index, flag);
                    case MEMBER_FLAG -> member = value(args, ++index, flag);
                    case DESCRIPTOR_FLAG -> descriptor = value(args, ++index, flag);
                    default -> throw new IllegalArgumentException("不认识的参数：" + flag);
                }
            }
            if (help) {
                return new Options("", "", java.util.Optional.empty(), java.util.Optional.empty(),
                        java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty(), true);
            }
            if (from == null || from.isBlank() || to == null || to.isBlank()) {
                throw new IllegalArgumentException("--from 与 --to 都是必填：不给命名空间就只能猜查哪一列");
            }
            if (mapsDir != null) {
                // 库唯一的位置开关就是它（-Dunimute.mapsDir）；CLI 不新造第二套位置解析。
                System.setProperty(MappingTables.DIR_PROPERTY, mapsDir);
            }
            boolean batch = lookupFile != null;
            boolean single = owner != null || member != null || descriptor != null;
            if (batch == single) {
                throw new IllegalArgumentException("--lookup-file 与 --owner/--member/--descriptor 二选一");
            }
            if (single && (member == null || descriptor == null)) {
                throw new IllegalArgumentException("单条查询要 --member 与 --descriptor；--owner 可选（不给则按全表唯一匹配）");
            }
            return new Options(from, to, java.util.Optional.ofNullable(version),
                    java.util.Optional.ofNullable(lookupFile).map(Path::of),
                    java.util.Optional.ofNullable(owner), java.util.Optional.ofNullable(member),
                    java.util.Optional.ofNullable(descriptor), false);
        }

        private static String value(String[] args, int index, String flag) {
            if (index >= args.length) {
                throw new IllegalArgumentException(flag + " 缺少取值");
            }
            return args[index];
        }
    }

    private static String usage() {
        return String.join("\n",
                "用法: MappingLookupMain --from <ns> --to <ns> [--version <v>] [--maps-dir <dir>]",
                "                      (--lookup-file <file> | --owner <o> --member <n> --descriptor <d>)",
                "入参行（制表符分隔）：owner<TAB>name<TAB>descriptor  或  name<TAB>descriptor",
                "输出行：入参各列 + 结果（目标命名空间的斜杠形态 / ABSENT / AMBIGUOUS:<n>:<候选…>）",
                "退出码：0 全部有答案 / 1 表不可用（REFUSED <码>: <证据>）/ 2 用法错");
    }
}
