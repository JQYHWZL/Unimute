package dev.unimute.host;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 一次启动的客户端声明读数**记录表**：{@link HostRunner} 在打 stdout 摘要行的同一处按**同一批扫描对象**
 * 记一条，落盘时（{@link LoadReportWriter}）整批取走。
 *
 * <p>为什么不另存一份：报表侧重算一次，就是第二份判据——两处迟早分叉。这里是同一份值的搬运，
 * 不是第二份计算。
 *
 * <p>为什么是进程级：一份 {@code unimute-report.json} 对应一次启动、一个进程；{@link #begin()}
 * 在每次声明扫描开始时清空，所以同一个 JVM 里跑多次（用例、门面自测）不会串。
 */
final class ClientDeclarationLedger {

    private static final List<ClientDeclarationsReport.ModClientDeclarations> ENTRIES =
            new CopyOnWriteArrayList<>();

    private ClientDeclarationLedger() {}

    /** 一次扫描开始：清掉上一轮的读数（进程内多次启动不串账）。 */
    static void begin() {
        ENTRIES.clear();
    }

    /** 记一件制品的读数；值必须来自刚刚打过摘要行的那一批扫描结果。 */
    static void add(ClientDeclarationsReport.ModClientDeclarations entry) {
        ENTRIES.add(entry);
    }

    /** 当前这次启动的全部读数（快照；顺序与扫描顺序一致）。 */
    static ClientDeclarationsReport snapshot() {
        return new ClientDeclarationsReport(List.copyOf(ENTRIES));
    }
}
