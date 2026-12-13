package dev.unimute.adapt.client;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 客户端侧注册点白名单：本适配层只承认这两类 Fabric 客户端 API 的注册形态，
 * 以及每个注册点下允许的规范化锚点（资源类型 / tick 阶段）。
 *
 * <p>白名单之外的注册点与锚点一律走 {@link ClientRule#HOOK} / {@link ClientRule#POINT} 的
 * 未映射结果，不扩白名单、不静默跳过。锚点保留 Fabric 常量名（{@code CLIENT_RESOURCES}、
 * {@code END_CLIENT_TICK}），因为它们已经是稳定且唯一的规范化形式；映射表按常量名排序构建，
 * 保证查找与遍历顺序无关。
 */
public enum ClientHook {
    RESOURCE_RELOAD(
            "resource_reload",
            "ResourceManagerHelper.get(<ResourceType>).registerReloadListener(<listener>)",
            List.of("CLIENT_RESOURCES")),
    TICK(
            "tick",
            "ClientTickEvents.<PHASE>.register(<listener>)",
            // 四个常量全部来自 fabric-lifecycle-events-v1-0.92.12.jar（fabric-api 0.92.12+1.20.1，MC 1.20.1）：
            // javap -p net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents 给出
            // START_CLIENT_TICK / END_CLIENT_TICK / START_WORLD_TICK / END_WORLD_TICK。
            // 此前只认前两个——后两个（world tick）是**同一类 surface 的另外两个锚点**，
            // 漏掉它们等于把「世界 tick 钩子」整族记成「注册面不在白名单」。
            List.of("END_CLIENT_TICK", "END_WORLD_TICK", "START_CLIENT_TICK", "START_WORLD_TICK"));

    private static final Map<String, ClientHook> BY_KEY = buildByKey();

    /**
     * **尚未接上派发出口**的锚点：进白名单但没有任何 emit 点的那些。
     *
     * <p>为什么要有这张表而不是「先加进白名单再说」：加进表却没人调，正是本项目今天升 P0 的那种形态
     * （注册成功了、永远不会被调用，日志里一行说明都没有）。所以「没有出口」必须**显式标记**，
     * 由 {@code ClientHookDispatchGateTest} 逐项核对：每个锚点要么在派发出口集合里，要么在这里。
     */
    private static final java.util.Set<String> PENDING_DISPATCH = java.util.Set.of();

    private final String key;
    private final String declarationShape;
    private final List<String> points;

    ClientHook(String key, String declarationShape, List<String> points) {
        this.key = key;
        this.declarationShape = declarationShape;
        this.points = List.copyOf(points);
    }

    /** 规范化注册点名称，例如 {@code resource_reload}。 */
    public String key() {
        return key;
    }

    /** 该注册点在 Fabric 侧的声明形态，用于未映射理由。 */
    public String declarationShape() {
        return declarationShape;
    }

    /** 该注册点允许的锚点常量，按字典序排列。 */
    public List<String> points() {
        return points;
    }

    /**
     * 这个锚点是否已被标记为「待派发」（进白名单、但派发出口还没接）。
     *
     * <p>闸门用例读它：新增一个既不在派发出口集合里、又没在这里登记的锚点会让用例变红。
     */
    public static boolean pendingDispatch(String point) {
        return PENDING_DISPATCH.contains(point);
    }

    public boolean supportsPoint(String point) {
        return points.contains(point);
    }

    /** 注册点名称 → 注册点种类。白名单外的名称不在映射里。 */
    public static Map<String, ClientHook> byKey() {
        return BY_KEY;
    }

    private static Map<String, ClientHook> buildByKey() {
        Map<String, ClientHook> byKey = new TreeMap<>();
        for (ClientHook hook : values()) {
            byKey.put(hook.key, hook);
        }
        return Collections.unmodifiableMap(byKey);
    }
}
