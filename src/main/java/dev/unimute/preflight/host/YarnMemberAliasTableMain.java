package dev.unimute.preflight.host;

import dev.unimute.preflight.selector.YarnMemberTable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * 从 yarn 的 tiny v2 生成「yarn 成员名 → intermediary 成员名」别名表。
 *
 * <p>为什么必须有它：`YarnAliasTableMain` 只出**类级**行（6941 条），而我们手上真实语料里有 165 条
 * 声明写的是 yarn 成员名——类我们知道（`class_known_spelling`），成员名我们一张表都没有，
 * 于是那 165 条只能记成「成员不存在」。类级表补不了成员级，这是两个层级。
 *
 * <p><b>硬规矩</b>：只从 yarn 官方发布物来，方向写死为 tiny 里的 {@code intermediary → named}；
 * 不许从 mojmap 反推，也不许拿「名字看起来像」来补行。
 *
 * <p>产物 {@code yarn-member-alias-<sha8>.tsv}，四列、无表头、按整行升序：
 * {@code namedOwner \t namedMember \t descriptor \t intermediaryMember}。
 * 描述符一律取 tiny 里的原始写法（intermediary 侧），因为 tiny 只给一份。
 * 旁附 {@code .properties}：源 jar 名与 sha256、类行数、成员行数、表自身 sha256、跳过计数与原因。
 *
 * <p><b>解析与导出只有一份实现</b>：行由 {@link YarnMemberTable#exportRows()} 产出，本类只负责
 * 「读文件 → 落盘 → 写 provenance → 印三个数」。此前这里另有一份自己的 tiny 扫描循环，与
 * {@code YarnMemberTable} 是两套解析、产物却是同一个文件名——两份的差别只会在某天变成
 * 「表能读、导出却少行」，而那天的读数正是发行包清单里的 sha256。
 *
 * <p>失败一律以未捕获异常结束（非零退出），不做「打印一句然后继续」。
 */
public final class YarnMemberAliasTableMain {

    private YarnMemberAliasTableMain() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("REFUSED/USAGE: 需要 3 个参数 —— 用法: YarnMemberAliasTableMain"
                    + " <yarn-v2.jar|mappings.tiny> <源 jar 名> <输出目录>");
            System.exit(2);
            return;
        }
        Path source = Path.of(args[0]);
        String sourceName = args[1];
        Path directory = Path.of(args[2]);
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("找不到 yarn 表: " + source);
        }
        Files.createDirectories(directory);

        // `.jar` 时读 `mappings/mappings.tiny`（官方发布物就是这一条）；方向由 parse 判：
        // ns0 必须是 intermediary（描述符所在列），命名空间对不是 intermediary→named 就抛。
        YarnMemberTable table = YarnMemberTable.fromFile(source);
        YarnMemberTable.Provenance provenance = table.provenance();
        if (!(YarnMemberTable.INTERMEDIARY + "," + YarnMemberTable.NAMED).equals(provenance.namespaces())) {
            throw new IllegalStateException("yarn 表的命名空间对不是 "
                    + YarnMemberTable.INTERMEDIARY + "→" + YarnMemberTable.NAMED + "，而是 " + provenance.namespaces()
                    + "，方向与预期不符: " + source);
        }
        if (provenance.memberRows() == 0) {
            throw new IllegalStateException("yarn 表里一条成员行都没取到: " + source);
        }
        List<String> rows = table.exportRows();

        StringBuilder text = new StringBuilder();
        for (String row : rows) {
            text.append(row).append('\n');
        }
        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        String sha = sha256(bytes);
        Path tableFile = directory.resolve("yarn-member-alias-" + sha.substring(0, 8) + ".tsv");
        Files.write(tableFile, bytes);
        String provenanceText = String.join("\n",
                "table=" + tableFile.getFileName(),
                "table.sha256=" + sha,
                "format=tsv",
                "columns=namedOwner,namedMember,descriptor,intermediaryMember",
                "namespaces=named->intermediary",
                "source=" + sourceName,
                "source.sha256=" + sha256(Files.readAllBytes(source)),
                "source.class.rows=" + provenance.classRows(),
                "rows=" + rows.size(),
                "skipped.unnamed=" + provenance.unnamedMembers(),
                "generator=" + YarnMemberAliasTableMain.class.getName(),
                "");
        Path properties = directory.resolve(tableFile.getFileName().toString().replace(".tsv", ".properties"));
        Files.write(properties, provenanceText.getBytes(StandardCharsets.UTF_8));
        System.out.println("yarn member alias rows=" + rows.size() + " classes=" + provenance.classRows()
                + " skipped.unnamed=" + provenance.unnamedMembers());
        System.out.println("table " + tableFile);
        System.out.println("properties " + properties);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 不含 SHA-256", missing);
        }
    }
}
