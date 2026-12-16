package net.fabricmc.loader.api;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.api.EntrypointException}。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/api/EntrypointException.java（四条构造的消息原文逐字照抄）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 里同名文件逐行对照（jar 的 sha256 见
 * {@code tools/classgate/upstream/manifest.tsv} 的 {@code fabric-loader-0.15.11} 行）。
 * 真实的 1.20.1 制品会引用它：{@code jei-1.20.1-fabric-15.75.0.243.jar} 引用了这个类型
 * （{@code tools/classgate/workorders/shims-to-fill.tsv} 的 P0 行）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>四条构造：实现，<b>消息原文照抄</b>。模组/玩家的日志里会出现这两句
 *       （{@code Exception while loading entries for entrypoint '…'!} 与带 {@code provided by '…'} 的那句），
 *       抄错一个字，按日志文本做判据的脚本就分不清是哪一类入口点失败。</li>
 *   <li>{@link #getKey()}：实现，返回构造时给的键；{@code (String)}/{@code (Throwable)} 两条上游填的是空串，
 *       这里也填空串——上游原样，不改成 {@code null}（模组侧 {@code key.isEmpty()} 的写法很常见）。</li>
 * </ul>
 *
 * <p>上游自己把这四条构造标成 {@code @Deprecated}（「仅内部使用」），模组却仍会 {@code catch} 它，
 * 所以类型与成员一个都不能少；这里保留 {@code @Deprecated} 标记，与上游的 javadoc 语气一致。
 */
@SuppressWarnings("serial")
public class EntrypointException extends RuntimeException {

    private final String key;

    /**
     * @deprecated 上游原样：内部使用，将来会删。
     */
    @Deprecated
    public EntrypointException(String key, Throwable cause) {
        super("Exception while loading entries for entrypoint '" + key + "'!", cause);
        this.key = key;
    }

    /**
     * @deprecated 上游原样：内部使用，用普通异常即可。
     */
    @Deprecated
    public EntrypointException(String key, String causingMod, Throwable cause) {
        super("Exception while loading entries for entrypoint '" + key + "' provided by '" + causingMod + "'", cause);
        this.key = key;
    }

    /**
     * @deprecated 上游原样：内部使用，将来会删。
     */
    @Deprecated
    public EntrypointException(String s) {
        super(s);
        this.key = "";
    }

    /**
     * @deprecated 上游原样：内部使用，将来会删。
     */
    @Deprecated
    public EntrypointException(Throwable t) {
        super(t);
        this.key = "";
    }

    /**
     * 抛出这个异常的那个入口点键。
     *
     * @return 入口点键；{@code (String)}/{@code (Throwable)} 两条构造下是空串
     */
    public String getKey() {
        return key;
    }
}
