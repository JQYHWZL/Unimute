package dev.unimute.alias;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * 把别名表导出来：{@code AliasExportMain [--out=<文件>] [--kind=tag|class|member]}。
 *
 * <p>表是<b>数据</b>，就得能整份拿出来给别的线程、脚本、人核对——否则「可枚举」只是句口号。
 * 导出文本带表头（格式版本、行数与各 kind 条数）、每行带来源依据，并且在标准输出上留一行自述：
 * 行数、各 kind 条数、写到哪儿、内容的 sha256。那一行是「这份导出到底是什么」的唯一凭据，
 * 复制走的人不必去猜它是哪一版代码产出的。
 *
 * <p>不给 {@code --out} 时打到标准输出。参数不认识时打用法并以 2 退出（与仓里其它 CLI 的参数错同码）。
 */
public final class AliasExportMain {

    private AliasExportMain() {}

    public static void main(String[] args) throws IOException {
        Path out = null;
        SemanticKind only = null;
        for (String arg : args) {
            if (arg.startsWith("--out=")) {
                out = Path.of(arg.substring("--out=".length()));
            } else if (arg.startsWith("--kind=")) {
                only = kind(arg.substring("--kind=".length()));
                if (only == null) {
                    usage("不认识的 kind：" + arg.substring("--kind=".length()));
                    System.exit(2);
                }
            } else {
                usage("不认识的参数：" + arg);
                System.exit(2);
            }
        }
        AliasTable table = AliasTable.catalog();
        String text = only == null ? table.export() : exportOf(table, only);
        if (out == null) {
            PrintStream stdout = new PrintStream(new FileOutputStream(FileDescriptor.out), true,
                    StandardCharsets.UTF_8);
            stdout.print(text);
            stdout.println(notice(table, only, "stdout", text));
            return;
        }
        Files.writeString(out, text, StandardCharsets.UTF_8);
        PrintStream stdout = new PrintStream(new FileOutputStream(FileDescriptor.out), true,
                StandardCharsets.UTF_8);
        stdout.println(notice(table, only, out.toString(), text));
    }

    private static String exportOf(AliasTable table, SemanticKind kind) {
        List<AliasRow> rows = table.rows(kind);
        StringBuilder text = new StringBuilder();
        text.append("# unimute-alias-table/1\n");
        text.append("# rows=").append(rows.size()).append(' ').append(kind.id()).append("=1\n");
        text.append("# 列：kind\tnotation\tspelling\tsemantic\tspec\tversion\tevidence\n");
        for (AliasRow row : rows) {
            text.append(row.exportLine()).append('\n');
        }
        return text.toString();
    }

    private static String notice(AliasTable table, SemanticKind only, String where, String text) {
        StringBuilder notice = new StringBuilder("alias-table");
        if (only != null) {
            notice.append(" kind=").append(only.id());
        }
        notice.append(" rows=").append(only == null ? table.size() : table.size(only))
                .append(" tag=").append(table.size(SemanticKind.TAG))
                .append(" class=").append(table.size(SemanticKind.CLASS))
                .append(" member=").append(table.size(SemanticKind.MEMBER))
                .append(" out=").append(where)
                .append(" sha256=").append(sha256(text));
        return notice.toString();
    }

    private static SemanticKind kind(String text) {
        for (SemanticKind kind : SemanticKind.values()) {
            if (kind.id().equals(text)) {
                return kind;
            }
        }
        return null;
    }

    /**
     * 参数错：先打一行判决行再退出。
     *
     * <p>没有那一行时，`exit=2` 在日志里与「被拒绝」「崩溃」长得一样——退出码本身分不清三件事，
     * 这是仓里已经付过学费的形态（`NO-DECISION-EXIT`）。所以第一行固定是 {@code REFUSED/USAGE: …}。
     */
    private static void usage(String problem) {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        out.println("REFUSED/USAGE: " + problem);
        out.println("用法: AliasExportMain [--out=<文件>] [--kind=tag|class|member]");
        out.println("  --out 不给时打到标准输出；--kind 只导某一档（class/member 各自可单独导出）。");
    }

    /** 导出内容的指纹：内容寻址的那一条规矩，别的线程复制走之后能核对它是哪一份。 */
    static String sha256(String text) {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("这个 JVM 没有 SHA-256：导出指纹是这份文件的身份，不能降级成不校验",
                    absent);
        }
    }
}
