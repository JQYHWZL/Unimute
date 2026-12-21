package dev.unimute.host.builtin;

import dev.unimute.host.HostJournal;

/**
 * {@link ModelBakeryHook} 的落点：把「原版来问这个模型了」如实报出来，并自证**打的是哪一份字节**。
 *
 * <p>本阶段（阶段①）只做两件事，都是自证，不改行为：
 *
 * <ol>
 *   <li>每个被问到的模型打一行 {@code model-bakery-hook invoked target=<模型 id> handled=false}；</li>
 *   <li>第一次被调用时再打一行 {@code model-bakery-hook target-source=<位置> target-source-verdict=<OK|MISMATCH|UNKNOWN>}。</li>
 * </ol>
 *
 * <p>为什么要第二行：仓里 {@code net/fabricmc/fabric/**} 这一族还有同名垫片没撤干净。如果其中有谁提供了
 * 同名的目标类，这个钩子会打在**我们的假实现**上——那时 {@code handled=false} 看起来「正常但没生效」，
 * 比一条红更难查。位置取的是**定义本类（也就是定义目标类）的那个加载器**服务的 jar：
 * {@code dev/unimute/host/builtin/**} 由 {@code HostClassLoader} 定义，它给宿主类挂的
 * {@code CodeSource} 就指向它服务的那份 jar（见 {@code HostClassLoader} 类头的不变量）。
 *
 * <p>判定用「位置像不像原版客户端 jar」，不用「像不像我们自己的产物」：后者会把「从没见过的第三方 jar
 * 提供同名类」判成通过。{@code MISMATCH} 不抛异常——阶段①的产物还不参与渲染，抛了只会让一次探测变成
 * 一次启动失败；但这一行必须在沙箱日志里出现，且 verdict 必须是 {@code OK}，否则阶段①按未完成处理。
 */
public final class ModelBakeryInvocations {

    /** 自证只打一次：这个值是进程级事实，每个模型打一遍会把日志淹掉。 */
    private static boolean sourceReported;

    private ModelBakeryInvocations() {}

    /**
     * 原版问某个模型时调用一次。
     *
     * <p>{@code public} 不是风格问题：处理器被合进原版 {@code ModelBakery}，跨包访问非 public 成员会在
     * {@code Initializing game} 阶段抛 {@code IllegalAccessError}；{@code InjectionWiring.HANDLER_CALLS}
     * 会按 public 逐条核对。
     */
    public static void record(Object modelLocation) {
        HostJournal.out().println("model-bakery-hook invoked target=" + modelLocation + " handled=false");
        if (!sourceReported) {
            sourceReported = true;
            HostJournal.out().println(targetSourceLine());
        }
    }

    /** 目标的来处 + 判定。位置取自定义本类的加载器（{@code builtin/**} 与宿主类同属 {@code HostClassLoader}）。 */
    static String targetSourceLine() {
        ClassLoader loader = ModelBakeryInvocations.class.getClassLoader();
        if (loader == null) {
            return "model-bakery-hook target-source=<bootstrap> target-source-verdict=MISMATCH"
                    + "（定义本类的加载器是 bootstrap：这个钩子不可能挂在加载器读出来的宿主字节上）";
        }
        if (!(loader instanceof java.net.URLClassLoader urls) || urls.getURLs().length == 0) {
            return "model-bakery-hook target-source=<non-url-loader:" + loader.getClass().getName() + ">"
                    + " target-source-verdict=UNKNOWN（拿不到服务位置，无法分辨原版 jar 与同名垫片）";
        }
        StringBuilder joined = new StringBuilder();
        for (java.net.URL url : urls.getURLs()) {
            if (!joined.isEmpty()) {
                joined.append(';');
            }
            joined.append(url);
        }
        String location = joined.toString();
        boolean looksLikeClient = location.contains("minecraft") || location.contains("/client");
        boolean looksLikeOurOwn = location.contains("unimute-loader") || location.endsWith("/classes/");
        String verdict = looksLikeClient && !looksLikeOurOwn ? "OK" : "MISMATCH";
        return "model-bakery-hook target-source=" + location + " target-source-verdict=" + verdict;
    }
}
