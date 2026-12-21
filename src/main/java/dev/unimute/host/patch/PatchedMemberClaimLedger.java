package dev.unimute.host.patch;

import dev.unimute.host.HostJournal;

import dev.unimute.failure.LedgerCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/**
 * 「补丁后字节才能提供」的目标清单在<b>装配通道</b>这一侧的认领台账。
 *
 * <p><b>它解决的那一格</b>：Forge 的二进制补丁会给原版类加类、加成员。AT 只能在 {@code define} 前改
 * access 位，打不到这些目标——它们既不是「我们表里没有」，也不是模组写错，而是**另一条通道的活**。
 * 于是同一批目标必须由两侧各出一份账、并且**条数相等**：一侧说「这些目标 AT 打不到」，另一侧说
 * 「这些目标装配通道认领」。两侧不等就是判据分叉，而分叉的后果是同一批目标在报表里既不算缺口、
 * 也不算被认领——凭空消失。
 *
 * <p><b>输入是 183 那一侧的承载面 TSV</b>（{@code scripts/at-patched-ledger.sh} 的产物
 * {@code surface.tsv}，列见 {@code AccessTransformerSurfaceMain.COLUMNS}）。这里只读它、不重算它：
 * 两侧各算一遍「哪些是补丁后才有」就是两份判据，迟早给出两个答案。
 *
 * <p><b>每一行给三样</b>：认领它的通道（{@link #CHANNEL_CLASS}/{@link #CHANNEL_MEMBER}）、
 * 走不到时我们这边会产出的码（{@code CLIENT_RENDER_TYPE_PATCH_ABSENT}，与装配器的拒绝码同一枚）、
 * 以及一句「为什么这一档只能由装配通道负责」。
 *
 * <p><b>顺序</b>：按 subject 升序，同一输入两次运行逐字节相同（与 183 那一侧同一条口径）。
 */
public final class PatchedMemberClaimLedger {

    /** 认领类别：补丁后才有这个类，装配通道在定义前把它补出来。 */
    public static final String CHANNEL_CLASS = "assembly-patched-class";

    /** 认领类别：补丁后才有这个成员，装配通道在定义前把它追加/改写到原版类上。 */
    public static final String CHANNEL_MEMBER = "assembly-patched-member";

    /** 走不到时的码：与 {@code ClassPatchAppender}/{@code StaticMemberPatch} 的拒绝码同一枚。
     *  引用台账码表里的常量——同一枚码写两处定义，码唯一性闸门会把它算成两个来源。 */
    public static final String REACH_FAILURE_CODE = LedgerCodes.CLIENT_RENDER_TYPE_PATCH_ABSENT;

    /** 输入表里表示「AT 打不到」的 verdict 值；其它 verdict 的行不归本台账。 */
    static final String NOT_CARRIED = "NOT_CARRIED";

    /** 输入表里两类目标的 nature 值。 */
    static final String NATURE_CLASS = "PATCHED_ONLY_CLASS";

    static final String NATURE_MEMBER = "PATCHED_ONLY_MEMBER";

    /** 台账表头：列序写死，写行时逐行自检（表头对、行错位是这类产物最常见的坏法）。 */
    static final List<String> COLUMNS = List.of("kind", "subject", "intermediary", "channel", "code", "why");

    /** 一条认领：哪个目标、走哪条通道、走不到时哪枚码、为什么只能这样。 */
    public record Claim(String kind, String subject, String intermediary, String channel, String code, String why) {

        public Claim {
            Objects.requireNonNull(kind, "claim.kind");
            subject = Objects.requireNonNull(subject, "claim.subject");
            intermediary = intermediary == null ? "" : intermediary;
            channel = Objects.requireNonNull(channel, "claim.channel");
            code = Objects.requireNonNull(code, "claim.code");
            why = Objects.requireNonNull(why, "claim.why");
            if (subject.isBlank()) {
                throw new IllegalArgumentException("claim.subject 不得为空：没有目标的认领行等于没记");
            }
        }

        /** 一行七列（与 {@link #COLUMNS} 一一对应）。 */
        String line() {
            return String.join("\t", kind, subject, intermediary, channel, code, why);
        }
    }

    private PatchedMemberClaimLedger() {}

    /**
     * 从承载面 TSV 里读出装配通道要认领的那些行。
     *
     * <p>列序是 {@code kind, verdict, code, nature, subject, intermediary, written, origin, reason}（1 起）。
     * 表头行与列数不对的行直接抛：半份表比没有表更糟——它会让人以为某几行「本来就不用认领」。
     *
     * @param surfaceTsv {@code scripts/at-patched-ledger.sh} 产出的 {@code surface.tsv} 全文
     * @return 认领行，按 subject 升序
     */
    public static List<Claim> claims(String surfaceTsv) {
        Objects.requireNonNull(surfaceTsv, "claim.surface");
        List<Claim> claims = new ArrayList<>();
        String[] lines = surfaceTsv.split("\\R");
        boolean headerSeen = false;
        for (String raw : lines) {
            if (raw.isBlank()) {
                continue;
            }
            if (!headerSeen) {
                headerSeen = true;
                continue;
            }
            String[] columns = raw.split("\t", -1);
            if (columns.length < 9) {
                throw new IllegalArgumentException("承载面 TSV 的行列数不足 9（实际 " + columns.length + "）：" + raw
                        + "；半份表无法分辨「本来不用认领」与「加载器读漏了」");
            }
            if (!NOT_CARRIED.equals(columns[1])) {
                continue;
            }
            String nature = columns[3];
            if (!NATURE_CLASS.equals(nature) && !NATURE_MEMBER.equals(nature)) {
                continue;
            }
            boolean patchedClass = NATURE_CLASS.equals(nature);
            claims.add(new Claim(
                    nature,
                    columns[4],
                    columns[5],
                    patchedClass ? CHANNEL_CLASS : CHANNEL_MEMBER,
                    REACH_FAILURE_CODE,
                    patchedClass
                            ? "补丁后才有这个类：AT 只能改既有类的 access 位，类本身得由装配通道在"
                                    + "第一次 define 之前补出来；取不到时按 " + REACH_FAILURE_CODE + " 拒绝，"
                                    + "而不是让模组在运行期撞 NoClassDefFoundError"
                            : "补丁后才有这个成员：AT 只能改既有成员的 access 位，成员本身得由装配通道"
                                    + "在定义前追加/改写到原版类上；取不到时按 " + REACH_FAILURE_CODE + " 拒绝，"
                                    + "而不是让模组在运行期撞 NoSuchMethodError/NoSuchFieldError"));
        }
        claims.sort((left, right) -> left.subject().compareTo(right.subject()));
        return List.copyOf(claims);
    }

    /**
     * 从<b>入库的补丁后台账</b>（{@code libs/version-tables/patched-member/patched-ledger-*.tsv}）读出认领行。
     *
     * <p>为什么还要这一档：补丁后客户端不进 CI，所以 CI 里没有能重算补丁面的输入；能对的是**这份入库数据
     * 与装配通道认领口径是否一致**——每一行的 {@code kind} 必须落在我认得的两类上，{@code channel} 必须
     * 等于该类的通道（{@code PATCHED_ONLY_CLASS → assembly-patched-class}），{@code code} 不许为空。
     * 任何一条不满足就抛：入库数据与认领口径分叉时，条数相等也没有意义。
     *
     * <p>列序：{@code kind, subject, intermediary, channel, code, why}（1 起）。
     *
     * @param ledgerTsv 入库台账全文
     * @return 认领行，按 subject 升序（与 {@link #claims(String)} 同一顺序口径）
     */
    public static List<Claim> claimsFromLedger(String ledgerTsv) {
        Objects.requireNonNull(ledgerTsv, "claim.ledger");
        List<Claim> claims = new ArrayList<>();
        List<String> lines = ledgerTsv.lines().toList();
        boolean headerSeen = false;
        for (String raw : lines) {
            if (raw.isBlank() || raw.startsWith("#")) {
                continue;
            }
            if (!headerSeen) {
                headerSeen = true;
                continue;
            }
            String[] columns = raw.split("	", -1);
            if (columns.length < 6) {
                throw new IllegalArgumentException("入库台账行不足 6 列（实际 " + columns.length + "）：" + raw);
            }
            String kind = columns[0];
            if (!NATURE_CLASS.equals(kind) && !NATURE_MEMBER.equals(kind)) {
                throw new IllegalArgumentException("入库台账里出现加载器不认得的 kind=" + kind + "：" + raw
                        + "；认领口径与数据分叉时必须停下，不许把它算成「其它」那一档");
            }
            boolean patchedClass = NATURE_CLASS.equals(kind);
            String expectedChannel = patchedClass ? CHANNEL_CLASS : CHANNEL_MEMBER;
            if (!expectedChannel.equals(columns[3])) {
                throw new IllegalArgumentException("kind=" + kind + " 的 channel 应该是 " + expectedChannel
                        + "，台账里写的是 " + columns[3] + "：" + raw);
            }
            if (columns[4].isBlank()) {
                throw new IllegalArgumentException("走不到时的码不许为空：" + raw);
            }
            claims.add(new Claim(kind, columns[1], columns[2], columns[3], columns[4], columns[5]));
        }
        claims.sort((left, right) -> left.subject().compareTo(right.subject()));
        return List.copyOf(claims);
    }

    /** 台账全文：表头 + 每行七列。 */
    public static String tsv(List<Claim> claims) {
        Objects.requireNonNull(claims, "claim.tsv");
        StringBuilder out = new StringBuilder(String.join("\t", COLUMNS)).append('\n');
        for (Claim claim : claims) {
            out.append(claim.line()).append('\n');
        }
        return out.toString();
    }

    /**
     * 命令行入口（由 {@code scripts/patched-member-claim.sh} 调）。
     *
     * @param args {@code --surface <surface.tsv> --out <dir>}
     */
    public static void main(String[] args) throws IOException {
        Path surface = null;
        Path ledger = null;
        Path out = null;
        for (int index = 0; index < args.length; index++) {
            switch (args[index]) {
                case "--surface" -> surface = Path.of(args[++index]);
                case "--ledger" -> ledger = Path.of(args[++index]);
                case "--out" -> out = Path.of(args[++index]);
                default -> throw new IllegalArgumentException("不认识的参数: " + args[index]);
            }
        }
        if (out == null || (surface == null && ledger == null)) {
            throw new IllegalArgumentException("用法: --surface <surface.tsv> | --ledger <patched-ledger.tsv> --out <dir>");
        }
        List<Claim> claims = ledger != null
                ? claimsFromLedger(Files.readString(ledger, StandardCharsets.UTF_8))
                : claims(Files.readString(surface, StandardCharsets.UTF_8));
        Files.createDirectories(out);
        Files.writeString(out.resolve("claim.tsv"), tsv(claims), StandardCharsets.UTF_8);
        Files.writeString(out.resolve("claim.count"), claims.size() + "\n", StandardCharsets.UTF_8);
        TreeSet<String> kinds = new TreeSet<>();
        for (Claim claim : claims) {
            kinds.add(claim.kind() + "=" + claim.channel());
        }
        HostJournal.out().println("AT_PATCHED_CLAIM count=" + claims.size());
        HostJournal.out().println("AT_PATCHED_CLAIM channels=" + String.join(",", kinds));
    }
}
