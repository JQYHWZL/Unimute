package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link NameQuery} 的表驱动实现：按 {@code (from, to)} 给每张表建一格索引，查不到时带上「哪张表、期望什么」。
 *
 * <p><b>当前状态：表集合的索引与自证已接线，类/成员查询尚未接到底层表解析</b>（见
 * {@link #LOOKUP_NOT_WIRED}）。这一步卡在「{@code HostNameMappings} 里按 (from,to) 取类名 / 取成员名的
 * 方法名」上——本机不允许跑编译（CRW 22），猜一个方法名就会把红推到批次 CI，所以先落可编译的骨架，
 * 由 182 确认调用形态后补齐。骨架对查询一律答 {@code Unavailable} 并写明原因，**不会假装 Resolved 或
 * NotDeclared**：假值比缺口更贵。
 */
final class TableNameQuery implements NameQuery {

    /** 查询面尚未接线（不是拒绝码，是本层内部的可辨识串）。 */
    static final String LOOKUP_NOT_WIRED = "NAME_QUERY_LOOKUP_NOT_WIRED";

    /** 表集合里没有覆盖这个方向的表。 */
    static final String NO_TABLE = "NAME_QUERY_NO_TABLE";

    /** 表读不出来或表头不成形。 */
    static final String TABLE_UNREADABLE = "NAME_QUERY_TABLE_UNREADABLE";

    /** 表集合自相矛盾（同一方向有多张表、或声明覆盖的命名空间与实际表不一致）。 */
    static final String SET_INCONSISTENT = "NAME_QUERY_SET_INCONSISTENT";

    private final Scope scope;

    /** 方向 → 命中该方向的表（保序）；一个方向多张表时视为自相矛盾，不猜。 */
    private final Map<String, List<Path>> byDirection = new LinkedHashMap<>();

    /** 读不出来的表与原因（自证与缺表汇总都要带上）。 */
    private final List<String> unreadable = new ArrayList<>();

    private TableNameQuery(Scope scope) {
        this.scope = scope;
    }

    static NameQuery open(Scope scope, List<Path> tables) {
        TableNameQuery query = new TableNameQuery(scope);
        for (Path table : tables) {
            try {
                List<String> namespaces = ModProjectionTables.headerNamespaces(table);
                String direction = namespaces.get(0) + "->" + namespaces.get(namespaces.size() - 1);
                query.byDirection.computeIfAbsent(direction, ignored -> new ArrayList<>()).add(table);
            } catch (IOException | IllegalArgumentException unreadableTable) {
                // 读不出来是一种答案，不是崩溃：一次启动要把「缺哪几张表」的全貌交出去。
                query.unreadable.add(table + "：" + unreadableTable.getClass().getSimpleName()
                        + (unreadableTable.getMessage() == null ? "" : " " + unreadableTable.getMessage()));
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
        Answer availability = tablesFor(fromNamespace, toNamespace);
        if (availability != null) {
            return availability;
        }
        return notWired(fromNamespace, toNamespace, internalName);
    }

    @Override
    public Answer memberIn(String fromNamespace, String toNamespace, String ownerInternalName, String memberName,
            String descriptor) {
        Answer availability = tablesFor(fromNamespace, toNamespace);
        if (availability != null) {
            return availability;
        }
        return notWired(fromNamespace, toNamespace, ownerInternalName + "#" + memberName + descriptor);
    }

    @Override
    public Answer tablesSelfConsistent() {
        if (!unreadable.isEmpty()) {
            return new Answer.Unavailable(TABLE_UNREADABLE, "这些表读不出来：" + unreadable + "；本次表集合="
                    + byDirection.values().stream().flatMap(List::stream).toList());
        }
        for (Map.Entry<String, List<Path>> entry : byDirection.entrySet()) {
            if (entry.getValue().size() > 1) {
                return new Answer.Unavailable(SET_INCONSISTENT, "方向 " + entry.getKey() + " 有多张表："
                        + entry.getValue() + "；同一个方向用哪一张必须唯一，两张一起用就是混版");
            }
        }
        List<String> covered = new ArrayList<>();
        for (String direction : byDirection.keySet()) {
            for (String side : direction.split("->")) {
                if (!covered.contains(side)) {
                    covered.add(side);
                }
            }
        }
        if (!covered.containsAll(scope.namespaces())) {
            return new Answer.Unavailable(SET_INCONSISTENT, "作用域声明覆盖 " + scope.namespaces() + "，而表集合实际只覆盖 "
                    + covered + "（版本 " + scope.version() + "）：声明与实际不一致时读数不可用");
        }
        return new Answer.Resolved("set", "consistent=" + byDirection.keySet() + " tables="
                + byDirection.values().stream().flatMap(List::stream).map(Path::getFileName).toList());
    }

    /** 这个方向有没有可用的表；有就返回 {@code null}（继续查），没有就返回 {@link Answer.Unavailable}。 */
    private Answer tablesFor(String fromNamespace, String toNamespace) {
        String direction = fromNamespace + "->" + toNamespace;
        List<Path> tables = byDirection.getOrDefault(direction, List.of());
        if (tables.isEmpty()) {
            return new Answer.Unavailable(NO_TABLE, "没有 " + direction + " 这一方向的表：本次表集合覆盖 "
                    + byDirection.keySet() + "；读不出来的表 " + (unreadable.isEmpty() ? "无" : unreadable)
                    + "；作用域 version=" + scope.version() + " namespaces=" + scope.namespaces());
        }
        if (tables.size() > 1) {
            return new Answer.Unavailable(SET_INCONSISTENT, "方向 " + direction + " 有多张表：" + tables);
        }
        return null;
    }

    private Answer notWired(String fromNamespace, String toNamespace, String what) {
        String direction = fromNamespace + "->" + toNamespace;
        Path table = byDirection.get(direction).get(0);
        return new Answer.Unavailable(LOOKUP_NOT_WIRED, "表集合已定位到 " + table + "（方向 " + direction
                + "），但查询面尚未接到底层表解析：问的是 " + what
                + "。此时不回答 Resolved/NotDeclared——那两种结论都要有真实查表依据");
    }
}
