package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link NameQuery} 的表驱动实现：按需用 {@code NamespaceViews.pair(from, to)} 定位方向，查不到时带具体码 + 具体表路径。
 *
 * <p>接线形态照 182 给的原文：类走 {@code pair → resolveClass} 三分派（{@code Mapped}/{@code Identity} 都算
 * {@code Resolved}，只有 {@code Absent} 才是 {@code NotDeclared}）；成员走 {@code mappedMember}，**空时先看
 * {@code memberRowCount}**——为 0 表示该类两侧同名、表里本来就不会有行，那是 {@code Resolved(原名)} 而不是缺；
 * 描述符不在 {@code from} 命名空间时先 {@code projectMethod} 再查，否则键对不上。
 *
 * <p>索引方式：每张表存一份 {@code NamespaceViews}，方向在查询时用 {@code pair(from,to)} 现问。
 * 不预先枚举方向——枚举要靠「视图声明了哪些方向」的额外 API，多猜一个方法名就是把红推给批次 CI。
 */
final class TableNameQuery implements NameQuery {

    /** 表集合里没有覆盖这个方向的表。 */
    static final String NO_TABLE = "NAME_QUERY_NAMESPACE_PAIR_ABSENT";

    /** 表读不出来或表头不成形。 */
    static final String TABLE_UNREADABLE = "NAME_QUERY_TABLE_UNREADABLE";

    /** 表集合自相矛盾（同一方向多张表、或声明覆盖与实际不一致）。 */
    static final String SET_INCONSISTENT = "NAME_QUERY_SET_INCONSISTENT";

    /** 一张表与它的视图。 */
    private record Entry(Path path, HostNameMappings.NamespaceViews views) {}

    private final Scope scope;
    private final List<Entry> entries = new ArrayList<>();
    private final List<String> unreadable = new ArrayList<>();

    private TableNameQuery(Scope scope) {
        this.scope = scope;
    }

    static NameQuery open(Scope scope, List<Path> tables) {
        TableNameQuery query = new TableNameQuery(scope);
        for (Path path : tables) {
            try {
                query.entries.add(new Entry(path, HostNameMappings.fromTinyV2AllPairs(path)));
            } catch (IOException unreadableTable) {
                // 读不出来是一种答案，不是崩溃（open 不许抛），但**必须同时进拒绝记录**：
                // 只塞进本地 list 就是静默处理——SC002 与 uniform-lint 都这么判，而且判得对：
                // 记录表没有这一行，报表就只剩「没有表」，看不出「哪张表坏了」。
                String detail = path + "：" + unreadableTable.getClass().getSimpleName()
                        + (unreadableTable.getMessage() == null ? "" : " " + unreadableTable.getMessage());
                dev.unimute.host.HostBridge.recordGap(
                        TABLE_UNREADABLE, path.toString(), detail, dev.unimute.host.HostBridge.ATTRIBUTION_OURS);
                query.unreadable.add(detail);
            }
        }
        return query;
    }

    @Override
    public Scope scope() {
        return scope;
    }

    @Override
    public Answer classIn(String fromNamespace, String toNamespace, String internalName) {
        Located located = locate(fromNamespace, toNamespace);
        if (located.unavailable() != null) {
            return located.unavailable();
        }
        HostNameMappings table = located.table();
        return switch (table.resolveClass(internalName)) {
            case HostNameMappings.ClassResolution.Mapped mapped ->
                    new Answer.Resolved(table.namespace(), mapped.target());
            case HostNameMappings.ClassResolution.Identity ignored ->
                    new Answer.Resolved(table.namespace(), internalName);
            case HostNameMappings.ClassResolution.Absent absent ->
                    new Answer.NotDeclared(scope, table.namespace(), internalName, absent.reason());
        };
    }

    @Override
    public Answer memberIn(String fromNamespace, String toNamespace, String ownerInternalName, String memberName,
            String descriptor) {
        Located located = locate(fromNamespace, toNamespace);
        if (located.unavailable() != null) {
            return located.unavailable();
        }
        HostNameMappings table = located.table();
        HostNameMappings.MemberKind kind =
                descriptor.startsWith("(") ? HostNameMappings.MemberKind.METHOD : HostNameMappings.MemberKind.FIELD;

        Optional<String> mapped = table.mappedMember(ownerInternalName, memberName, descriptor, kind);
        if (mapped.isEmpty()) {
            // 描述符可能不在 from 命名空间里：先投影再查，否则键对不上——那是「查不到」里最像「表缺行」的一种。
            Optional<String> projected = located.views()
                    .projectMethod(fromNamespace, toNamespace, ownerInternalName, memberName, descriptor);
            if (projected.isPresent() && !projected.get().equals(descriptor)) {
                mapped = table.mappedMember(ownerInternalName, memberName, projected.get(), kind);
            }
        }
        if (mapped.isPresent()) {
            return new Answer.Resolved(table.namespace(), mapped.get());
        }
        int rows = table.memberRowCount(ownerInternalName);
        if (rows == 0) {
            // 「空」不等于「缺」：该类两侧同名时表里本来就不会有它的一行。
            return new Answer.Resolved(table.namespace(), memberName);
        }
        return new Answer.NotDeclared(scope, table.namespace(), ownerInternalName + "#" + memberName + descriptor,
                "映射表(namespace=" + table.namespace() + "，登记 " + rows + " 条 " + ownerInternalName
                        + " 的成员)里没有 " + memberName + descriptor);
    }

    @Override
    public Answer tablesSelfConsistent() {
        if (!unreadable.isEmpty()) {
            return new Answer.Unavailable(TABLE_UNREADABLE, "这些表读不出来：" + unreadable + "；本次表集合="
                    + entries.stream().map(entry -> entry.path().getFileName()).toList());
        }
        // 两种混版各查一遍：同一方向多张表、作用域声明的命名空间没有任何一张表覆盖。
        for (String from : scope.namespaces()) {
            for (String to : scope.namespaces()) {
                if (from.equals(to)) {
                    continue;
                }
                List<Path> hits = new ArrayList<>();
                for (Entry entry : entries) {
                    if (entry.views().pair(from, to).isPresent()) {
                        hits.add(entry.path());
                    }
                }
                if (hits.size() > 1) {
                    return new Answer.Unavailable(SET_INCONSISTENT, "方向 " + from + "->" + to + " 有多张表：" + hits
                            + "；同一个方向用哪一张必须唯一，两张一起用就是混版");
                }
            }
        }
        List<String> covered = new ArrayList<>();
        for (Entry entry : entries) {
            for (String from : scope.namespaces()) {
                for (String to : scope.namespaces()) {
                    if (!from.equals(to) && entry.views().pair(from, to).isPresent()) {
                        for (String side : List.of(from, to)) {
                            if (!covered.contains(side)) {
                                covered.add(side);
                            }
                        }
                    }
                }
            }
        }
        if (!covered.containsAll(scope.namespaces())) {
            return new Answer.Unavailable(SET_INCONSISTENT, "作用域声明覆盖 " + scope.namespaces()
                    + "，而表集合实际只覆盖 " + covered + "（版本 " + scope.version() + "）：声明与实际不一致时读数不可用");
        }
        return new Answer.Resolved("set", "consistent tables=" + entries.stream()
                .map(entry -> entry.path().getFileName().toString()).toList());
    }

    /** 方向定位结果：要么唯一一张表（带视图），要么一条 {@link Answer.Unavailable}。 */
    private record Located(HostNameMappings table, HostNameMappings.NamespaceViews views, Answer unavailable) {}

    private Located locate(String fromNamespace, String toNamespace) {
        String direction = fromNamespace + "->" + toNamespace;
        List<Entry> hits = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.views().pair(fromNamespace, toNamespace).isPresent()) {
                hits.add(entry);
            }
        }
        if (hits.isEmpty()) {
            return new Located(null, null, new Answer.Unavailable(NO_TABLE, "没有 " + direction + " 这一方向的表：本次表集合="
                    + entries.stream().map(entry -> entry.path().getFileName()).toList()
                    + "；读不出来的表 " + (unreadable.isEmpty() ? "无" : unreadable)
                    + "；作用域 version=" + scope.version() + " namespaces=" + scope.namespaces()));
        }
        if (hits.size() > 1) {
            return new Located(null, null, new Answer.Unavailable(SET_INCONSISTENT, "方向 " + direction + " 有多张表："
                    + hits.stream().map(entry -> entry.path()).toList()));
        }
        Entry only = hits.get(0);
        Optional<HostNameMappings> table = only.views().pair(fromNamespace, toNamespace);
        return table.map(found -> new Located(found, only.views(), null))
                .orElseGet(() -> new Located(null, null, new Answer.Unavailable(NO_TABLE,
                        "方向 " + direction + " 在 " + only.path() + " 里问不到：" + (unreadable.isEmpty()
                                ? "视图没给出这一对" : "读不出来的表 " + unreadable))));
    }
}
