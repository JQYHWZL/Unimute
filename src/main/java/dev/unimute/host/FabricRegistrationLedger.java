package dev.unimute.host;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 一次启动的 Fabric 事件订阅记录表：扫描阶段按同一份扫描结果记下，派发阶段整批取走。
 *
 * <p>为什么是进程级：一次启动一个进程、一份记录表；{@link #begin()} 在声明扫描开始时清空，
 * 所以同一个 JVM 跑多次（用例、门面自测）不会串账。与 {@code ClientDeclarationLedger} 同一约定：
 * 这是**同一份值的搬运**，不是第二份计算。
 */
final class FabricRegistrationLedger {

    private static final List<FabricEventDispatch.Registration> ENTRIES = new CopyOnWriteArrayList<>();

    private FabricRegistrationLedger() {}

    /** 一次扫描开始：清掉上一轮的登记（进程内多次启动不串账）。 */
    static void begin() {
        ENTRIES.clear();
    }

    static void addAll(List<FabricEventDispatch.Registration> registrations) {
        ENTRIES.addAll(registrations);
    }

    static List<FabricEventDispatch.Registration> snapshot() {
        return List.copyOf(ENTRIES);
    }
}
