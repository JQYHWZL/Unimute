package org.apache.logging.log4j;

import org.apache.logging.log4j.message.DefaultFlowMessageFactory;
import org.apache.logging.log4j.message.EntryMessage;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.MessageFactory;
import org.apache.logging.log4j.message.ParameterizedMessageFactory;
import org.apache.logging.log4j.util.MessageSupplier;
import org.apache.logging.log4j.util.Supplier;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.Logger}（interface，383 个公开成员）。
 *
 * <p>模组拿到的日志句柄。上游本来就是 {@code interface}，这里同样是接口：实现只有一个
 * （{@code LogManager.JulLogger}），把每一次调用转给同名的 {@code java.util.logging.Logger}。
 *
 * <h2>为什么不能是空实现</h2>
 *
 * <p>模组写日志是玩家与开发者唯一的线索：入口点没跑起来、某个注入没生效、某个配置读错了，
 * 全都只有模组自己那一行能说明。一个「什么都不做」的 Logger 会让所有这些线索消失，
 * 而且从外部看与「模组没说话」完全一样——比缺类更难查。所以这里每个 {@code log} 方法都真的落到
 * java.util.logging 上。
 *
 * <h2>定长重载不是可变参的替代品（此前的 javadoc 在这里写错了一句话）</h2>
 *
 * <p>预编译制品里的调用点写的是<b>定长</b>签名。{@code LOGGER.warn("x {}", a)} 与
 * {@code LOGGER.error("x {} {}", a, b)} 编译出来是
 * {@code invokeinterface warn:(Ljava/lang/String;Ljava/lang/Object;)V}、
 * {@code error:(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V}——参数个数在描述符里，
 * 而可变参那条的擦除描述符是 {@code (Ljava/lang/String;[Ljava/lang/Object;)V}。
 * <b>两者不是同一个成员</b>：只声明可变参，源码能编过，链接期就是 {@code NoSuchMethodError}
 * （报错读起来像模组写错了方法名）。旧注释说「同一个调用点在 varargs 形态下能编过且语义相同，所以不逐个声明」，
 * 那句话只在「对着我们自己的类编译」时成立，对预编译制品不成立，已删除。
 *
 * <p>语料实测（45 件 1.20.1 制品，按引用件数）：{@code warn(String)} 19 件、
 * {@code error(String,Object,Object)} 17、{@code error(String,Throwable)} 15、
 * {@code warn(String,Object)} 15、{@code error(String,Object)} 15、{@code error(String)} 14、
 * {@code info(String)} 14、{@code warn(String,Object,Object)} 14、{@code info(String,Object,Object)} 12、
 * {@code debug(String)} 7——前十里八条是定长形。带 {@code Marker} 的重载每件最多 24 处。
 *
 * <h2>单一落地：{@link #logMessage(Level, Marker, String, StackTraceElement, Message, Throwable)}</h2>
 *
 * <p>上游 383 个成员在这里<b>全部声明</b>，并且只有<b>一处</b>写出点。每一族的语义是
 * 「把实参变成一条 {@link Message}，交给那一个写出点」，与上游 {@code AbstractLogger} 的
 * {@code logMessage(Level, Marker, String, StackTraceElement, Message, Throwable)} 同形：
 *
 * <ul>
 *   <li>{@code (String, Object...)} 与 {@code (String, Object p0 … p9)} → {@link MessageFactory#newMessage(String, Object...)}
 *       造 {@code ParameterizedMessage}：{@code {}} 替换、末位实参是异常且多于占位符时当异常挂上、
 *       {@code \{} 转义、多余实参按空格追加——四条都已经用上游 {@code log4j-api-2.19.0.jar} 实跑对齐过；</li>
 *   <li>{@code (String, Throwable)}、{@code (Message, Throwable)} → 异常单独挂在记录上，不占 {@code {}} 槽位；</li>
 *   <li>{@code (Object)}、{@code (CharSequence)} → {@code String.valueOf}；</li>
 *   <li>{@code (Supplier)}、{@code (MessageSupplier)} → <b>先判级别门槛再求值</b>（延迟求值就是它们存在的理由，
 *       先求值再判等于把开销照单全收）；</li>
 *   <li>{@code (String, Supplier<?>...)} → 同上，逐个求值后按 {@code (String, Object...)} 走；</li>
 *   <li>{@code printf(Level, String, …)} → {@code String.format}，<b>不做</b> {@code {}} 替换（上游用另一族消息工厂）；</li>
 *   <li>{@code entry/exit/traceEntry/traceExit} → 真的写一行、真的返回 {@link EntryMessage}
 *       （{@code isTraceEnabled()} 为假时返回的 EntryMessage 的正文为空，与上游「没开就不拼串」一致）。</li>
 * </ul>
 *
 * <h2>Marker 族：声明齐、路由不假装</h2>
 *
 * <p>上游每个级别都有 24 条带 {@code Marker} 的重载。这里<b>全部声明</b>——少一条，用到它的模组就在链接期
 * {@code NoSuchMethodError}，而这类调用在语料里每件最多出现 24 处。语义差距写明：Marker 在上游用于过滤与路由，
 * 我们的后端是 {@code java.util.logging}，没有等价物。**不伪造 Marker 参与过滤的效果**：
 * 带 Marker 的调用写出与不带 Marker 完全相同的一行。需要按 Marker 过滤的模组，表现为「过滤没生效」，
 * 而不是静默丢日志——两种都比直接断链好，但只有前一种是玩家看得懂的。
 *
 * <h2>未实现</h2>
 *
 * <p>上游 {@code Logger} 的 383 个成员在这里<b>一个不缺</b>（由 {@code javap} 对
 * {@code log4j-api-2.19.0.jar} 逐条比对，见 {@code LoggerUpstreamSurfaceTest}）。
 * 语义上有<b>一处</b>已知差距，即上面那条 Marker 不参与过滤；其余成员都落在真实的写出路径上。
 * 本接口没有返回假值的成员。
 */
public interface Logger {

    /** 日志器名：{@code LogManager.getLogger(Class)} 给的是类的全限定名。 */
    String getName();

    /**
     * 后端当前生效的级别。
     *
     * @return 折算回 log4j 级别的结果。按 java.util.logging 的继承链取<b>实际生效</b>的级别（与上游
     *         答 LoggerConfig 级别同义），所以新建的日志器拿到的是根节点级别而不是 {@code null}；
     *         只有继承链上没有级别、或后端级别折算不过来时才是 {@code null}
     */
    Level getLevel();

    /**
     * 该日志器造消息用的工厂（上游同成员）。
     *
     * <p>普通日志器答参数化工厂（{@code {}} 占位符），{@code LogManager.getFormatterLogger(...)} 出来的答
     * {@code String.format} 工厂——那正是 formatter logger 的全部含义，所以它必须是<b>真的换了工厂</b>，
     * 不是同一只日志器换个名字。
     */
    default MessageFactory getMessageFactory() {
        return ParameterizedMessageFactory.INSTANCE;
    }

    /** 该级别是否会真的写出（由后端 {@code isLoggable} 作答，受日志配置控制）。 */
    boolean isEnabled(Level level);

    /** 带 Marker 的版本：级别判据相同，Marker 不参与过滤（见类注释）。 */
    default boolean isEnabled(final Level level, final Marker marker) {
        return isEnabled(level);
    }

    /** TRACE 是否会写出。 */
    default boolean isTraceEnabled() {
        return isEnabled(Level.TRACE);
    }

    /** DEBUG 是否会写出。 */
    default boolean isDebugEnabled() {
        return isEnabled(Level.DEBUG);
    }

    /** INFO 是否会写出。 */
    default boolean isInfoEnabled() {
        return isEnabled(Level.INFO);
    }

    /** WARN 是否会写出。 */
    default boolean isWarnEnabled() {
        return isEnabled(Level.WARN);
    }

    /** ERROR 是否会写出。 */
    default boolean isErrorEnabled() {
        return isEnabled(Level.ERROR);
    }

    /** FATAL 是否会写出。 */
    default boolean isFatalEnabled() {
        return isEnabled(Level.FATAL);
    }

    default boolean isTraceEnabled(final Marker marker) {
        return isTraceEnabled();
    }

    default boolean isDebugEnabled(final Marker marker) {
        return isDebugEnabled();
    }

    default boolean isInfoEnabled(final Marker marker) {
        return isInfoEnabled();
    }

    default boolean isWarnEnabled(final Marker marker) {
        return isWarnEnabled();
    }

    default boolean isErrorEnabled(final Marker marker) {
        return isErrorEnabled();
    }

    default boolean isFatalEnabled(final Marker marker) {
        return isFatalEnabled();
    }

    /**
     * 唯一的写出点（上游同签名成员）。
     *
     * <p>实现方只需要这一个方法就能让上面全部成员工作：{@code message} 为空时正文按 {@code "null"} 写、
     * {@code throwable} 为空时取 {@code message.getThrowable()}、{@code marker}/{@code fqcn}/{@code location}
     * 只用于上游的过滤与定位（我们没有这两样，见类注释），不改变正文。
     *
     * <p>级别门槛在实现方判（上游 {@code AbstractLogger#logMessage} 同样先判 {@code isEnabled}），
     * 所以调用方不需要自己再判一次——但延迟求值那一族<b>必须</b>先判，否则求值开销已经付掉了。
     */
    void logMessage(Level level, Marker marker, String fqcn, StackTraceElement location, Message message,
            Throwable throwable);

    /** 把一条消息交给唯一写出点；异常从消息上取（上游 {@code logMessage(Level, Message)} 同义）。 */
    private void logAt(final Level level, final Message message) {
        logMessage(level, null, null, null, message, null);
    }

    /** 把一条消息与一个显式异常交给唯一写出点。 */
    private void logAt(final Level level, final Message message, final Throwable throwable) {
        logMessage(level, null, null, null, message, throwable);
    }

    /** 逐个求值延迟提供的参数（上游 {@code (String, Supplier<?>...)} 那一族的语义）。 */
    private static Object[] resolve(final Supplier<?>[] suppliers) {
        Object[] resolved = new Object[suppliers.length];
        for (int index = 0; index < suppliers.length; index++) {
            resolved[index] = suppliers[index].get();
        }
        return resolved;
    }

    /**
     * {@code traceEntry} 的落地点：**先写进入行，再把凭据交回调用方**（上游同一次调用做这两件事）。
     *
     * <p>{@code message} 为空表示 TRACE 门槛没过——那时 {@code logAt} 自己会跳过写出，凭据里也不带内容，
     * 与上游「没开就不拼串」一致。
     */
    private EntryMessage enterTrace(final Message message) {
        EntryMessage entry = new DefaultFlowMessageFactory().newEntryMessage(message);
        logAt(Level.TRACE, entry);
        return entry;
    }

    /** 指定级别的 builder。 */
    default LogBuilder atLevel(final Level level) {
        return new dev.unimute.host.logging.LevelLogBuilder(this, level);
    }

    /** TRACE 级别的 builder。 */
    default LogBuilder atTrace() {
        return atLevel(Level.TRACE);
    }

    /** DEBUG 级别的 builder。 */
    default LogBuilder atDebug() {
        return atLevel(Level.DEBUG);
    }

    /** INFO 级别的 builder。 */
    default LogBuilder atInfo() {
        return atLevel(Level.INFO);
    }

    /** WARN 级别的 builder。 */
    default LogBuilder atWarn() {
        return atLevel(Level.WARN);
    }

    /** ERROR 级别的 builder。 */
    default LogBuilder atError() {
        return atLevel(Level.ERROR);
    }

    /** FATAL 级别的 builder。 */
    default LogBuilder atFatal() {
        return atLevel(Level.FATAL);
    }

    /** 不论配置门槛都要写出的一行（上游用 {@link Level#ALL} 表达）。 */
    default LogBuilder always() {
        return atLevel(Level.ALL);
    }

    // ── 以下 357 条由上游字节生成：每一条都对应 log4j-api-2.19.0 里同名同描述符的成员 ───────────
    //
    // 生成口径（tools 侧脚本，一次性）：读 `log4j-api-2.19.0.jar` 的 javap 面 → 按「形参形态」选语义 →
    // 产出一条 `default`。没有对应上游成员时生成器直接失败，所以这里不会有「我们独有的重载」，
    // 也不会有「上游有、这里没有」的静默缺口（由 LoggerUpstreamSurfaceTest 逐条复核，不是靠生成器自证）。

    default void catching(Throwable throwable) {
        catching(Level.ERROR, throwable);
    }

    default void catching(Level level, Throwable throwable) {
        if (isEnabled(level)) {
            logAt(level, getMessageFactory().newMessage(String.valueOf(throwable)), throwable);
        }
    }

    default void debug(CharSequence message) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void debug(CharSequence message, Throwable throwable) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void debug(Object message) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message));
    }

    default void debug(Object message, Throwable throwable) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message), throwable);
    }

    default void debug(String message) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message));
    }

    default void debug(String message, Object p0) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void debug(String message, Object p0, Object p1) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void debug(String message, Object p0, Object p1, Object p2) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void debug(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void debug(String message, Throwable throwable) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message), throwable);
    }

    default void debug(String message, Object... params) {
        logAt(Level.DEBUG, getMessageFactory().newMessage(message, params));
    }

    default void debug(String message, Supplier<?>... params) {
        if (isEnabled(Level.DEBUG)) {
            logAt(Level.DEBUG, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void debug(Marker marker, CharSequence message) {
        debug(message);
    }

    default void debug(Marker marker, CharSequence message, Throwable throwable) {
        debug(message, throwable);
    }

    default void debug(Marker marker, Object message) {
        debug(message);
    }

    default void debug(Marker marker, Object message, Throwable throwable) {
        debug(message, throwable);
    }

    default void debug(Marker marker, String message) {
        debug(message);
    }

    default void debug(Marker marker, String message, Object p0) {
        debug(message, p0);
    }

    default void debug(Marker marker, String message, Object p0, Object p1) {
        debug(message, p0, p1);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2) {
        debug(message, p0, p1, p2);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        debug(message, p0, p1, p2, p3);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        debug(message, p0, p1, p2, p3, p4);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        debug(message, p0, p1, p2, p3, p4, p5);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        debug(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        debug(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        debug(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void debug(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        debug(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void debug(Marker marker, String message, Throwable throwable) {
        debug(message, throwable);
    }

    default void debug(Marker marker, String message, Object... params) {
        debug(message, params);
    }

    default void debug(Marker marker, String message, Supplier<?>... params) {
        debug(message, params);
    }

    default void debug(Marker marker, Message message) {
        debug(message);
    }

    default void debug(Marker marker, Message message, Throwable throwable) {
        debug(message, throwable);
    }

    default void debug(Marker marker, MessageSupplier messageSupplier) {
        debug(messageSupplier);
    }

    default void debug(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        debug(messageSupplier, throwable);
    }

    default void debug(Marker marker, Supplier<?> messageSupplier) {
        debug(messageSupplier);
    }

    default void debug(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        debug(messageSupplier, throwable);
    }

    default void debug(Message message) {
        logAt(Level.DEBUG, message);
    }

    default void debug(Message message, Throwable throwable) {
        logAt(Level.DEBUG, message, throwable);
    }

    default void debug(MessageSupplier messageSupplier) {
        if (isEnabled(Level.DEBUG)) {
            logAt(Level.DEBUG, messageSupplier.get());
        }
    }

    default void debug(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.DEBUG)) {
            logAt(Level.DEBUG, messageSupplier.get(), throwable);
        }
    }

    default void debug(Supplier<?> messageSupplier) {
        if (isEnabled(Level.DEBUG)) {
            logAt(Level.DEBUG, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void debug(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.DEBUG)) {
            logAt(Level.DEBUG, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default void entry() {
        logAt(Level.TRACE, getMessageFactory().newMessage("Enter"));
    }

    default void entry(Object... params) {
        logAt(Level.TRACE, getMessageFactory().newMessage("Enter", params));
    }

    default void error(CharSequence message) {
        logAt(Level.ERROR, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void error(CharSequence message, Throwable throwable) {
        logAt(Level.ERROR, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void error(Object message) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message));
    }

    default void error(Object message, Throwable throwable) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message), throwable);
    }

    default void error(String message) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message));
    }

    default void error(String message, Object p0) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void error(String message, Object p0, Object p1) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void error(String message, Object p0, Object p1, Object p2) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void error(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void error(String message, Throwable throwable) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message), throwable);
    }

    default void error(String message, Object... params) {
        logAt(Level.ERROR, getMessageFactory().newMessage(message, params));
    }

    default void error(String message, Supplier<?>... params) {
        if (isEnabled(Level.ERROR)) {
            logAt(Level.ERROR, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void error(Marker marker, CharSequence message) {
        error(message);
    }

    default void error(Marker marker, CharSequence message, Throwable throwable) {
        error(message, throwable);
    }

    default void error(Marker marker, Object message) {
        error(message);
    }

    default void error(Marker marker, Object message, Throwable throwable) {
        error(message, throwable);
    }

    default void error(Marker marker, String message) {
        error(message);
    }

    default void error(Marker marker, String message, Object p0) {
        error(message, p0);
    }

    default void error(Marker marker, String message, Object p0, Object p1) {
        error(message, p0, p1);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2) {
        error(message, p0, p1, p2);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        error(message, p0, p1, p2, p3);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        error(message, p0, p1, p2, p3, p4);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        error(message, p0, p1, p2, p3, p4, p5);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        error(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        error(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        error(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void error(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        error(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void error(Marker marker, String message, Throwable throwable) {
        error(message, throwable);
    }

    default void error(Marker marker, String message, Object... params) {
        error(message, params);
    }

    default void error(Marker marker, String message, Supplier<?>... params) {
        error(message, params);
    }

    default void error(Marker marker, Message message) {
        error(message);
    }

    default void error(Marker marker, Message message, Throwable throwable) {
        error(message, throwable);
    }

    default void error(Marker marker, MessageSupplier messageSupplier) {
        error(messageSupplier);
    }

    default void error(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        error(messageSupplier, throwable);
    }

    default void error(Marker marker, Supplier<?> messageSupplier) {
        error(messageSupplier);
    }

    default void error(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        error(messageSupplier, throwable);
    }

    default void error(Message message) {
        logAt(Level.ERROR, message);
    }

    default void error(Message message, Throwable throwable) {
        logAt(Level.ERROR, message, throwable);
    }

    default void error(MessageSupplier messageSupplier) {
        if (isEnabled(Level.ERROR)) {
            logAt(Level.ERROR, messageSupplier.get());
        }
    }

    default void error(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.ERROR)) {
            logAt(Level.ERROR, messageSupplier.get(), throwable);
        }
    }

    default void error(Supplier<?> messageSupplier) {
        if (isEnabled(Level.ERROR)) {
            logAt(Level.ERROR, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void error(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.ERROR)) {
            logAt(Level.ERROR, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default void exit() {
        logAt(Level.TRACE, getMessageFactory().newMessage("Exit"));
    }

    default java.lang.Object exit(Object message) {
        logAt(Level.TRACE, getMessageFactory().newMessage("Exit returning " + message));
        return message;
    }

    default void fatal(CharSequence message) {
        logAt(Level.FATAL, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void fatal(CharSequence message, Throwable throwable) {
        logAt(Level.FATAL, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void fatal(Object message) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message));
    }

    default void fatal(Object message, Throwable throwable) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message), throwable);
    }

    default void fatal(String message) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message));
    }

    default void fatal(String message, Object p0) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void fatal(String message, Object p0, Object p1) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void fatal(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void fatal(String message, Throwable throwable) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message), throwable);
    }

    default void fatal(String message, Object... params) {
        logAt(Level.FATAL, getMessageFactory().newMessage(message, params));
    }

    default void fatal(String message, Supplier<?>... params) {
        if (isEnabled(Level.FATAL)) {
            logAt(Level.FATAL, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void fatal(Marker marker, CharSequence message) {
        fatal(message);
    }

    default void fatal(Marker marker, CharSequence message, Throwable throwable) {
        fatal(message, throwable);
    }

    default void fatal(Marker marker, Object message) {
        fatal(message);
    }

    default void fatal(Marker marker, Object message, Throwable throwable) {
        fatal(message, throwable);
    }

    default void fatal(Marker marker, String message) {
        fatal(message);
    }

    default void fatal(Marker marker, String message, Object p0) {
        fatal(message, p0);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1) {
        fatal(message, p0, p1);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2) {
        fatal(message, p0, p1, p2);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        fatal(message, p0, p1, p2, p3);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        fatal(message, p0, p1, p2, p3, p4);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        fatal(message, p0, p1, p2, p3, p4, p5);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        fatal(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        fatal(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        fatal(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void fatal(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        fatal(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void fatal(Marker marker, String message, Throwable throwable) {
        fatal(message, throwable);
    }

    default void fatal(Marker marker, String message, Object... params) {
        fatal(message, params);
    }

    default void fatal(Marker marker, String message, Supplier<?>... params) {
        fatal(message, params);
    }

    default void fatal(Marker marker, Message message) {
        fatal(message);
    }

    default void fatal(Marker marker, Message message, Throwable throwable) {
        fatal(message, throwable);
    }

    default void fatal(Marker marker, MessageSupplier messageSupplier) {
        fatal(messageSupplier);
    }

    default void fatal(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        fatal(messageSupplier, throwable);
    }

    default void fatal(Marker marker, Supplier<?> messageSupplier) {
        fatal(messageSupplier);
    }

    default void fatal(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        fatal(messageSupplier, throwable);
    }

    default void fatal(Message message) {
        logAt(Level.FATAL, message);
    }

    default void fatal(Message message, Throwable throwable) {
        logAt(Level.FATAL, message, throwable);
    }

    default void fatal(MessageSupplier messageSupplier) {
        if (isEnabled(Level.FATAL)) {
            logAt(Level.FATAL, messageSupplier.get());
        }
    }

    default void fatal(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.FATAL)) {
            logAt(Level.FATAL, messageSupplier.get(), throwable);
        }
    }

    default void fatal(Supplier<?> messageSupplier) {
        if (isEnabled(Level.FATAL)) {
            logAt(Level.FATAL, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void fatal(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.FATAL)) {
            logAt(Level.FATAL, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default void info(CharSequence message) {
        logAt(Level.INFO, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void info(CharSequence message, Throwable throwable) {
        logAt(Level.INFO, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void info(Object message) {
        logAt(Level.INFO, getMessageFactory().newMessage(message));
    }

    default void info(Object message, Throwable throwable) {
        logAt(Level.INFO, getMessageFactory().newMessage(message), throwable);
    }

    default void info(String message) {
        logAt(Level.INFO, getMessageFactory().newMessage(message));
    }

    default void info(String message, Object p0) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void info(String message, Object p0, Object p1) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void info(String message, Object p0, Object p1, Object p2) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void info(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void info(String message, Throwable throwable) {
        logAt(Level.INFO, getMessageFactory().newMessage(message), throwable);
    }

    default void info(String message, Object... params) {
        logAt(Level.INFO, getMessageFactory().newMessage(message, params));
    }

    default void info(String message, Supplier<?>... params) {
        if (isEnabled(Level.INFO)) {
            logAt(Level.INFO, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void info(Marker marker, CharSequence message) {
        info(message);
    }

    default void info(Marker marker, CharSequence message, Throwable throwable) {
        info(message, throwable);
    }

    default void info(Marker marker, Object message) {
        info(message);
    }

    default void info(Marker marker, Object message, Throwable throwable) {
        info(message, throwable);
    }

    default void info(Marker marker, String message) {
        info(message);
    }

    default void info(Marker marker, String message, Object p0) {
        info(message, p0);
    }

    default void info(Marker marker, String message, Object p0, Object p1) {
        info(message, p0, p1);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2) {
        info(message, p0, p1, p2);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        info(message, p0, p1, p2, p3);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        info(message, p0, p1, p2, p3, p4);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        info(message, p0, p1, p2, p3, p4, p5);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        info(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        info(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        info(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void info(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        info(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void info(Marker marker, String message, Throwable throwable) {
        info(message, throwable);
    }

    default void info(Marker marker, String message, Object... params) {
        info(message, params);
    }

    default void info(Marker marker, String message, Supplier<?>... params) {
        info(message, params);
    }

    default void info(Marker marker, Message message) {
        info(message);
    }

    default void info(Marker marker, Message message, Throwable throwable) {
        info(message, throwable);
    }

    default void info(Marker marker, MessageSupplier messageSupplier) {
        info(messageSupplier);
    }

    default void info(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        info(messageSupplier, throwable);
    }

    default void info(Marker marker, Supplier<?> messageSupplier) {
        info(messageSupplier);
    }

    default void info(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        info(messageSupplier, throwable);
    }

    default void info(Message message) {
        logAt(Level.INFO, message);
    }

    default void info(Message message, Throwable throwable) {
        logAt(Level.INFO, message, throwable);
    }

    default void info(MessageSupplier messageSupplier) {
        if (isEnabled(Level.INFO)) {
            logAt(Level.INFO, messageSupplier.get());
        }
    }

    default void info(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.INFO)) {
            logAt(Level.INFO, messageSupplier.get(), throwable);
        }
    }

    default void info(Supplier<?> messageSupplier) {
        if (isEnabled(Level.INFO)) {
            logAt(Level.INFO, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void info(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.INFO)) {
            logAt(Level.INFO, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default void log(Level level, CharSequence message) {
        logAt(level, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void log(Level level, CharSequence message, Throwable throwable) {
        logAt(level, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void log(Level level, Object message) {
        logAt(level, getMessageFactory().newMessage(message));
    }

    default void log(Level level, Object message, Throwable throwable) {
        logAt(level, getMessageFactory().newMessage(message), throwable);
    }

    default void log(Level level, String message) {
        logAt(level, getMessageFactory().newMessage(message));
    }

    default void log(Level level, String message, Object p0) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void log(Level level, String message, Object p0, Object p1) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void log(Level level, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(level, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void log(Level level, String message, Throwable throwable) {
        logAt(level, getMessageFactory().newMessage(message), throwable);
    }

    default void log(Level level, String message, Object... params) {
        logAt(level, getMessageFactory().newMessage(message, params));
    }

    default void log(Level level, String message, Supplier<?>... params) {
        if (isEnabled(level)) {
            logAt(level, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void log(Level level, Marker marker, CharSequence message) {
        log(level, message);
    }

    default void log(Level level, Marker marker, CharSequence message, Throwable throwable) {
        log(level, message, throwable);
    }

    default void log(Level level, Marker marker, Object message) {
        log(level, message);
    }

    default void log(Level level, Marker marker, Object message, Throwable throwable) {
        log(level, message, throwable);
    }

    default void log(Level level, Marker marker, String message) {
        log(level, message);
    }

    default void log(Level level, Marker marker, String message, Object p0) {
        log(level, message, p0);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1) {
        log(level, message, p0, p1);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2) {
        log(level, message, p0, p1, p2);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        log(level, message, p0, p1, p2, p3);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        log(level, message, p0, p1, p2, p3, p4);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        log(level, message, p0, p1, p2, p3, p4, p5);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        log(level, message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        log(level, message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        log(level, message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void log(Level level, Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        log(level, message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void log(Level level, Marker marker, String message, Throwable throwable) {
        log(level, message, throwable);
    }

    default void log(Level level, Marker marker, String message, Object... params) {
        log(level, message, params);
    }

    default void log(Level level, Marker marker, String message, Supplier<?>... params) {
        log(level, message, params);
    }

    default void log(Level level, Marker marker, Message message) {
        log(level, message);
    }

    default void log(Level level, Marker marker, Message message, Throwable throwable) {
        log(level, message, throwable);
    }

    default void log(Level level, Marker marker, MessageSupplier messageSupplier) {
        log(level, messageSupplier);
    }

    default void log(Level level, Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        log(level, messageSupplier, throwable);
    }

    default void log(Level level, Marker marker, Supplier<?> messageSupplier) {
        log(level, messageSupplier);
    }

    default void log(Level level, Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        log(level, messageSupplier, throwable);
    }

    default void log(Level level, Message message) {
        logAt(level, message);
    }

    default void log(Level level, Message message, Throwable throwable) {
        logAt(level, message, throwable);
    }

    default void log(Level level, MessageSupplier messageSupplier) {
        if (isEnabled(level)) {
            logAt(level, messageSupplier.get());
        }
    }

    default void log(Level level, MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(level)) {
            logAt(level, messageSupplier.get(), throwable);
        }
    }

    default void log(Level level, Supplier<?> messageSupplier) {
        if (isEnabled(level)) {
            logAt(level, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void log(Level level, Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(level)) {
            logAt(level, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default void printf(Level level, String message, Object... params) {
        logAt(level, getMessageFactory().newMessage(String.format(message, params)));
    }

    default void printf(Level level, Marker marker, String message, Object... params) {
        logAt(level, getMessageFactory().newMessage(String.format(message, params)));
    }

    default java.lang.Throwable throwing(Throwable throwable) {
        throwing(Level.ERROR, throwable);
        return throwable;
    }

    default java.lang.Throwable throwing(Level level, Throwable throwable) {
        if (isEnabled(level)) {
            logAt(level, getMessageFactory().newMessage(String.valueOf(throwable)), throwable);
        }
        return throwable;
    }

    default void trace(CharSequence message) {
        logAt(Level.TRACE, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void trace(CharSequence message, Throwable throwable) {
        logAt(Level.TRACE, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void trace(Object message) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message));
    }

    default void trace(Object message, Throwable throwable) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message), throwable);
    }

    default void trace(String message) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message));
    }

    default void trace(String message, Object p0) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void trace(String message, Object p0, Object p1) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void trace(String message, Object p0, Object p1, Object p2) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void trace(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void trace(String message, Throwable throwable) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message), throwable);
    }

    default void trace(String message, Object... params) {
        logAt(Level.TRACE, getMessageFactory().newMessage(message, params));
    }

    default void trace(String message, Supplier<?>... params) {
        if (isEnabled(Level.TRACE)) {
            logAt(Level.TRACE, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void trace(Marker marker, CharSequence message) {
        trace(message);
    }

    default void trace(Marker marker, CharSequence message, Throwable throwable) {
        trace(message, throwable);
    }

    default void trace(Marker marker, Object message) {
        trace(message);
    }

    default void trace(Marker marker, Object message, Throwable throwable) {
        trace(message, throwable);
    }

    default void trace(Marker marker, String message) {
        trace(message);
    }

    default void trace(Marker marker, String message, Object p0) {
        trace(message, p0);
    }

    default void trace(Marker marker, String message, Object p0, Object p1) {
        trace(message, p0, p1);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2) {
        trace(message, p0, p1, p2);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        trace(message, p0, p1, p2, p3);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        trace(message, p0, p1, p2, p3, p4);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        trace(message, p0, p1, p2, p3, p4, p5);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        trace(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        trace(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        trace(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void trace(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        trace(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void trace(Marker marker, String message, Throwable throwable) {
        trace(message, throwable);
    }

    default void trace(Marker marker, String message, Object... params) {
        trace(message, params);
    }

    default void trace(Marker marker, String message, Supplier<?>... params) {
        trace(message, params);
    }

    default void trace(Marker marker, Message message) {
        trace(message);
    }

    default void trace(Marker marker, Message message, Throwable throwable) {
        trace(message, throwable);
    }

    default void trace(Marker marker, MessageSupplier messageSupplier) {
        trace(messageSupplier);
    }

    default void trace(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        trace(messageSupplier, throwable);
    }

    default void trace(Marker marker, Supplier<?> messageSupplier) {
        trace(messageSupplier);
    }

    default void trace(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        trace(messageSupplier, throwable);
    }

    default void trace(Message message) {
        logAt(Level.TRACE, message);
    }

    default void trace(Message message, Throwable throwable) {
        logAt(Level.TRACE, message, throwable);
    }

    default void trace(MessageSupplier messageSupplier) {
        if (isEnabled(Level.TRACE)) {
            logAt(Level.TRACE, messageSupplier.get());
        }
    }

    default void trace(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.TRACE)) {
            logAt(Level.TRACE, messageSupplier.get(), throwable);
        }
    }

    default void trace(Supplier<?> messageSupplier) {
        if (isEnabled(Level.TRACE)) {
            logAt(Level.TRACE, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void trace(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.TRACE)) {
            logAt(Level.TRACE, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }

    default org.apache.logging.log4j.message.EntryMessage traceEntry() {
        return enterTrace(getMessageFactory().newMessage("Enter"));
    }

    default org.apache.logging.log4j.message.EntryMessage traceEntry(String message, Object... params) {
        return enterTrace(isTraceEnabled()
                ? getMessageFactory().newMessage(message, params)
                : null);
    }

    default org.apache.logging.log4j.message.EntryMessage traceEntry(String message, Supplier<?>... params) {
        return enterTrace(isTraceEnabled()
                ? getMessageFactory().newMessage(message, resolve(params))
                : null);
    }

    default org.apache.logging.log4j.message.EntryMessage traceEntry(Message message) {
        return enterTrace(message);
    }

    default org.apache.logging.log4j.message.EntryMessage traceEntry(Supplier<?>... params) {
        return enterTrace(isTraceEnabled()
                ? getMessageFactory().newMessage("Enter", resolve(params))
                : null);
    }

    default void traceExit() {
        logAt(Level.TRACE, getMessageFactory().newMessage("Exit"));
    }

    default java.lang.Object traceExit(Object message) {
        logAt(Level.TRACE, getMessageFactory().newMessage("Exit returning {}", message));
        return message;
    }

    default java.lang.Object traceExit(String message, Object p0) {
        logAt(Level.TRACE,
                    getMessageFactory().newMessage("Exit {} returning {}", message, p0));
        return p0;
    }

    default void traceExit(EntryMessage message) {
        logAt(Level.TRACE, getMessageFactory().newMessage("Exit {}", message.getText()));
    }

    default java.lang.Object traceExit(EntryMessage message, Object p0) {
        logAt(Level.TRACE,
                    getMessageFactory().newMessage("Exit {} returning {}", message.getText(), p0));
        return p0;
    }

    default java.lang.Object traceExit(Message message, Object p0) {
        logAt(Level.TRACE,
                    getMessageFactory().newMessage("Exit {} returning {}",
                            message.getFormattedMessage(), p0));
        return p0;
    }

    default void warn(CharSequence message) {
        logAt(Level.WARN, getMessageFactory().newMessage(String.valueOf(message)));
    }

    default void warn(CharSequence message, Throwable throwable) {
        logAt(Level.WARN, getMessageFactory().newMessage(String.valueOf(message)), throwable);
    }

    default void warn(Object message) {
        logAt(Level.WARN, getMessageFactory().newMessage(message));
    }

    default void warn(Object message, Throwable throwable) {
        logAt(Level.WARN, getMessageFactory().newMessage(message), throwable);
    }

    default void warn(String message) {
        logAt(Level.WARN, getMessageFactory().newMessage(message));
    }

    default void warn(String message, Object p0) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0}));
    }

    default void warn(String message, Object p0, Object p1) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1}));
    }

    default void warn(String message, Object p0, Object p1, Object p2) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8}));
    }

    default void warn(String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, new Object[] {p0, p1, p2, p3, p4, p5, p6, p7, p8, p9}));
    }

    default void warn(String message, Throwable throwable) {
        logAt(Level.WARN, getMessageFactory().newMessage(message), throwable);
    }

    default void warn(String message, Object... params) {
        logAt(Level.WARN, getMessageFactory().newMessage(message, params));
    }

    default void warn(String message, Supplier<?>... params) {
        if (isEnabled(Level.WARN)) {
            logAt(Level.WARN, getMessageFactory().newMessage(message, resolve(params)));
        }
    }

    default void warn(Marker marker, CharSequence message) {
        warn(message);
    }

    default void warn(Marker marker, CharSequence message, Throwable throwable) {
        warn(message, throwable);
    }

    default void warn(Marker marker, Object message) {
        warn(message);
    }

    default void warn(Marker marker, Object message, Throwable throwable) {
        warn(message, throwable);
    }

    default void warn(Marker marker, String message) {
        warn(message);
    }

    default void warn(Marker marker, String message, Object p0) {
        warn(message, p0);
    }

    default void warn(Marker marker, String message, Object p0, Object p1) {
        warn(message, p0, p1);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2) {
        warn(message, p0, p1, p2);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3) {
        warn(message, p0, p1, p2, p3);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4) {
        warn(message, p0, p1, p2, p3, p4);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5) {
        warn(message, p0, p1, p2, p3, p4, p5);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6) {
        warn(message, p0, p1, p2, p3, p4, p5, p6);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7) {
        warn(message, p0, p1, p2, p3, p4, p5, p6, p7);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8) {
        warn(message, p0, p1, p2, p3, p4, p5, p6, p7, p8);
    }

    default void warn(Marker marker, String message, Object p0, Object p1, Object p2, Object p3, Object p4, Object p5, Object p6, Object p7, Object p8, Object p9) {
        warn(message, p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);
    }

    default void warn(Marker marker, String message, Throwable throwable) {
        warn(message, throwable);
    }

    default void warn(Marker marker, String message, Object... params) {
        warn(message, params);
    }

    default void warn(Marker marker, String message, Supplier<?>... params) {
        warn(message, params);
    }

    default void warn(Marker marker, Message message) {
        warn(message);
    }

    default void warn(Marker marker, Message message, Throwable throwable) {
        warn(message, throwable);
    }

    default void warn(Marker marker, MessageSupplier messageSupplier) {
        warn(messageSupplier);
    }

    default void warn(Marker marker, MessageSupplier messageSupplier, Throwable throwable) {
        warn(messageSupplier, throwable);
    }

    default void warn(Marker marker, Supplier<?> messageSupplier) {
        warn(messageSupplier);
    }

    default void warn(Marker marker, Supplier<?> messageSupplier, Throwable throwable) {
        warn(messageSupplier, throwable);
    }

    default void warn(Message message) {
        logAt(Level.WARN, message);
    }

    default void warn(Message message, Throwable throwable) {
        logAt(Level.WARN, message, throwable);
    }

    default void warn(MessageSupplier messageSupplier) {
        if (isEnabled(Level.WARN)) {
            logAt(Level.WARN, messageSupplier.get());
        }
    }

    default void warn(MessageSupplier messageSupplier, Throwable throwable) {
        if (isEnabled(Level.WARN)) {
            logAt(Level.WARN, messageSupplier.get(), throwable);
        }
    }

    default void warn(Supplier<?> messageSupplier) {
        if (isEnabled(Level.WARN)) {
            logAt(Level.WARN, getMessageFactory().newMessage(messageSupplier.get()));
        }
    }

    default void warn(Supplier<?> messageSupplier, Throwable throwable) {
        if (isEnabled(Level.WARN)) {
            logAt(Level.WARN, getMessageFactory().newMessage(messageSupplier.get()), throwable);
        }
    }
}
