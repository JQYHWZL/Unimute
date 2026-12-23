package org.apache.logging.log4j;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.message.Message;
import org.apache.logging.log4j.message.MessageFactory;
import org.apache.logging.log4j.message.ParameterizedMessageFactory;
import org.apache.logging.log4j.message.StringFormattedMessage;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.LogManager}。
 *
 * <p>模组取日志器的入口。真实制品真跑时，几乎所有模组入口点的第一行都是
 * {@code private static final Logger LOGGER = LogManager.getLogger(...)}；这个类不在，入口点类就
 * {@code MOD_CLASS_UNRESOLVED}（缺 {@code org.apache.logging.log4j.LogManager}），于是<b>所有</b>模组都跑不起来。
 *
 * <h2>后端是 java.util.logging，不是空实现</h2>
 *
 * <p>{@code LogManager.getLogger(name)} 返回的实现把每次调用转给
 * {@code java.util.logging.Logger.getLogger(name)}：级别按 {@link Level} 折算
 * （FATAL/ERROR→{@code SEVERE}、WARN→{@code WARNING}、INFO→{@code INFO}、DEBUG→{@code FINE}、
 * TRACE→{@code FINER}、ALL→{@code ALL}、OFF→{@code OFF}），消息由 {@link Message} 自己格式化，
 * 异常挂在记录上。日志真的会被写出——模组的日志是唯一的线索，吞掉比没有更糟。
 *
 * <p>同一个名字 + 同一个消息工厂永远拿到同一个实例（{@code ConcurrentHashMap} 缓存）：上游语义如此，
 * 而且缓存持有强引用，顺带解决 java.util.logging 只持弱引用、日志器被 GC 掉之后级别与 handler 一起丢失的问题。
 *
 * <h2>已实现的取法（上游 2.19.0 的全部 getLogger/getFormatterLogger 形态）</h2>
 *
 * <ul>
 *   <li>{@link #getLogger()}——用 {@code StackWalker} 推断调用方类名；推不出来时用 {@value #FALLBACK_LOGGER_NAME}；</li>
 *   <li>{@code getLogger(String)}、{@code getLogger(Class)}、{@code getLogger(Object)}；</li>
 *   <li>同上三条的 {@code (…, MessageFactory)} 版本——<b>工厂是真的换了</b>：日志器自己答
 *       {@link Logger#getMessageFactory()}，而每一族消息都经它造，所以传
 *       {@link StringFormattedMessage} 的工厂进来，{@code %s} 风格就真的生效；</li>
 *   <li>{@link #getFormatterLogger()}、{@code getFormatterLogger(String)}、{@code getFormatterLogger(Class)}、
 *       {@code getFormatterLogger(Object)}——上游把「{@code %s} 风格」做成「换一个消息工厂的日志器」，
 *       这里照同一个做法实现，不是换一个名字；</li>
 *   <li>{@link #getRootLogger()}；{@link #exists()}/{@link #exists(String)}（java.util.logging 的日志系统永远在，
 *       答 {@code true} 是事实不是兜底）；{@link #isShutdown()}（我们从不销毁日志后端，答 {@code false}）。</li>
 *   <li>{@code getLogger(String, ClassLoader)}、{@code getLogger(Class, ClassLoader)}：上游 2.19.0 没有这两个形态，
 *       是本类早先的扩展，保留（{@code classLoader} 在 java.util.logging 里没有对应概念，不改变结果）。</li>
 * </ul>
 *
 * <h2>未实现（声明了但调用即抛 {@link UnsupportedOperationException}）</h2>
 *
 * <ul>
 *   <li>{@link #shutdown()}：上游销毁整个 LoggerContext。我们<b>不</b>销毁日志后端——模组在退出阶段
 *       写的日志恰恰是最要紧的那几行，销毁之后它们会无声消失。与其假装完成，不如在这里响亮失败；</li>
 * </ul>
 *
 * <h2>上下文工厂（{@code getFactory} / {@code getContext}）：现在是真的一层</h2>
 *
 * <p>真实制品里 51 条 {@code MOD_SHIM_MEMBER_ABSENT} 全落在 {@code LogManager#getFactory()} 这一条上
 * （15 件制品、102 次调用），根因是这里<b>没有</b>上下文工厂这一层：模组拿不到工厂，就走不到「取上下文 →
 * 取日志器」的链路。现在这一层是真的：
 *
 * <ul>
 *   <li>{@link #getFactory()} 答 {@code org.apache.logging.log4j.core.impl.Log4jContextFactory}
 *       （上游缺省实现，也是模组会 {@code instanceof}/{@code cast} 的那个类）；</li>
 *   <li>它的 {@code getContext(...)} 答<b>同一个</b> {@code org.apache.logging.log4j.core.LoggerContext}
 *       实例（{@code java.util.logging} 全局只有一份日志后端，答一份上下文才忠实）；</li>
 *   <li>{@code getContext()} 家族（上游 7 条 public 形态）全部转给工厂，语义与上游一致。</li>
 * </ul>
 *
 * <p>{@link #setFactory} 与上游同形：换掉工厂之后 {@link #getFactory()} 立刻答新的那个；
 * 传 {@code null} 表示「下次 {@link #getFactory()} 重新建一个缺省工厂」，与上游对 {@code null} 的处理一致。
 *
 * <h2>无参 {@code getLogger()} 的兜底</h2>
 *
 * <p>调用栈里第一帧不在本类、也不在 {@code java.} 下的类名即答案（{@code lambda$…} 帧沿用其外层类名，
 * 不跳过）。拿不到时（例如从纯 java 框架反射进来，栈上只剩 {@code java.} 帧）用
 * {@value #FALLBACK_LOGGER_NAME}——这个兜底**写在日志器名里**，不会静默改变任何行为，只是让这一类调用
 * 在日志里可辨认。
 */
public class LogManager {

    /** 上游同名字段：指定 {@code LoggerContextFactory} 实现的系统属性名。我们只有一种上下文，读它不影响行为。 */
    public static final String FACTORY_PROPERTY_NAME = "log4j2.loggerContextFactory";

    /** 上游同名字段：根日志器的名字。 */
    public static final String ROOT_LOGGER_NAME = "ROOT";

    /** 推断不出调用方类名时用的日志器名。名字里就写着这是兜底，看日志的人不会误认成某个类。 */
    private static final String FALLBACK_LOGGER_NAME = "unimute";

    /** 名字 + 消息工厂 → 日志器。强引用缓存：上游同名同实例，java.util.logging 那边只持弱引用。 */
    private static final ConcurrentHashMap<String, Logger> LOGGERS = new ConcurrentHashMap<>();

    /**
     * 上下文工厂（上游同名字段，{@code volatile} 同上游）。{@code null} 表示「按缺省重建」，
     * 由 {@link #getFactory()} 负责填上。
     */
    private static volatile org.apache.logging.log4j.spi.LoggerContextFactory FACTORY;

    /** 默认消息工厂：{@code {}} 占位符那一套。 */
    private static final MessageFactory PARAMETERIZED = ParameterizedMessageFactory.INSTANCE;

    /** formatter 日志器的消息工厂：{@code %s} 风格。 */
    private static final MessageFactory STRING_FORMATTED = new StringFormattedFactory();

    private LogManager() {
    }

    /** 取调用方类的日志器；调用方推断不出来时用 {@value #FALLBACK_LOGGER_NAME}。 */
    public static Logger getLogger() {
        return getLogger(inferCallerName());
    }

    /** 按名字取日志器；同名永远同实例。 */
    public static Logger getLogger(final String name) {
        return getLogger(name, PARAMETERIZED);
    }

    /** 按名字取日志器，用调用方指定的消息工厂（工厂决定 {@code {}} 还是 {@code %s} 风格）。 */
    public static Logger getLogger(final String name, final MessageFactory messageFactory) {
        MessageFactory factory = messageFactory == null ? PARAMETERIZED : messageFactory;
        return LOGGERS.computeIfAbsent(cacheKey(name, factory), key -> new JulLogger(name, factory));
    }

    /**
     * 按名字取日志器。
     *
     * <p>{@code classLoader} 在 java.util.logging 里没有对应概念：那边按名字全局一张表，不存在按加载器分区的
     * 日志器命名空间。上游需要它是为了在指定加载器里找 {@code ExtendedLogger} 实现与插件；我们只有一种实现，
     * 所以参数接受但不改变结果——这是已知差异，写在文档里而不是假装用上了它。
     */
    public static Logger getLogger(final String name, final ClassLoader classLoader) {
        return getLogger(name);
    }

    /** 按类的全限定名取日志器。 */
    public static Logger getLogger(final Class<?> clazz) {
        return getLogger(clazz.getName());
    }

    /** 按类的全限定名取日志器，用指定的消息工厂。 */
    public static Logger getLogger(final Class<?> clazz, final MessageFactory messageFactory) {
        return getLogger(clazz.getName(), messageFactory);
    }

    /** 按类的全限定名取日志器；{@code classLoader} 同上，不改变结果。 */
    public static Logger getLogger(final Class<?> clazz, final ClassLoader classLoader) {
        return getLogger(clazz.getName());
    }

    /** 上游语义：拿这个对象<b>的类名</b>当日志器名（不是 {@code toString()}）。 */
    public static Logger getLogger(final Object message) {
        return getLogger(message.getClass().getName());
    }

    /** 上游语义：类名当日志器名 + 指定的消息工厂。 */
    public static Logger getLogger(final Object message, final MessageFactory messageFactory) {
        return getLogger(message.getClass().getName(), messageFactory);
    }

    /** 调用方类名的 formatter 日志器（{@code %s} 风格）。 */
    public static Logger getLogger(final MessageFactory messageFactory) {
        return getLogger(inferCallerName(), messageFactory);
    }

    /** 根日志器。java.util.logging 的根日志器名字是空串，所以这里答的就是它。 */
    public static Logger getRootLogger() {
        return getLogger("");
    }

    /** 调用方类名的 formatter 日志器。 */
    public static Logger getFormatterLogger() {
        return getFormatterLogger(inferCallerName());
    }

    /** 按名字取 {@code %s} 风格的日志器。 */
    public static Logger getFormatterLogger(final String name) {
        return getLogger(name, STRING_FORMATTED);
    }

    /** 按类的全限定名取 {@code %s} 风格的日志器。 */
    public static Logger getFormatterLogger(final Class<?> clazz) {
        return getLogger(clazz.getName(), STRING_FORMATTED);
    }

    /** 按对象类名取 {@code %s} 风格的日志器。 */
    public static Logger getFormatterLogger(final Object value) {
        return getLogger(value.getClass().getName(), STRING_FORMATTED);
    }

    /** java.util.logging 的日志系统随 JVM 启动即存在，所以这里答「在」。 */
    public static boolean exists() {
        return true;
    }

    /** 同名版本：{@code java.util.logging} 对任何名字都能给出日志器，所以答「在」。 */
    public static boolean exists(final String name) {
        return java.util.logging.Logger.getLogger(name) != null;
    }

    /** 我们从不销毁日志后端（见 {@link #shutdown()}），所以永远不会处于已关闭状态。 */
    public static boolean isShutdown() {
        return false;
    }

    /**
     * 当前的上下文工厂（上游 {@code LogManager#getFactory()}，返回类型 {@code spi.LoggerContextFactory}）。
     *
     * <p>缺省实现是 {@code org.apache.logging.log4j.core.impl.Log4jContextFactory}——上游缺省值也是它，
     * 而模组里 {@code ((Log4jContextFactory) LogManager.getFactory())} 这种强转确实存在，所以这里给的必须
     * <b>真的是那个类</b>，不是我们另造的匿名实现。
     */
    public static org.apache.logging.log4j.spi.LoggerContextFactory getFactory() {
        org.apache.logging.log4j.spi.LoggerContextFactory current = FACTORY;
        if (current == null) {
            current = new org.apache.logging.log4j.core.impl.Log4jContextFactory();
            FACTORY = current;
        }
        return current;
    }

    /**
     * 换掉上下文工厂（上游 {@code LogManager#setFactory}）。
     *
     * <p>传 {@code null} 与上游一致：表示「下次 {@link #getFactory()} 重新建一个缺省工厂」，
     * 而不是「以后没有工厂」——后者会让 {@link #getContext()} 直接 NPE。
     */
    public static void setFactory(final org.apache.logging.log4j.spi.LoggerContextFactory newFactory) {
        FACTORY = newFactory;
    }

    /** 当前上下文（上游 {@code getContext()}：等价于 {@code getContext(false)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext() {
        return getContext(false);
    }

    /** 当前上下文（上游 {@code getContext(boolean)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final boolean currentContext) {
        return getFactory().getContext(LogManager.class.getName(), null, null, currentContext, null, null);
    }

    /** 当前上下文（上游 {@code getContext(ClassLoader, boolean)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final ClassLoader loader,
            final boolean currentContext) {
        return getFactory().getContext(LogManager.class.getName(), loader, null, currentContext, null, null);
    }

    /** 当前上下文（上游 {@code getContext(ClassLoader, boolean, Object)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final ClassLoader loader,
            final boolean currentContext, final Object externalContext) {
        return getFactory().getContext(LogManager.class.getName(), loader, externalContext, currentContext, null, null);
    }

    /** 当前上下文（上游 {@code getContext(ClassLoader, boolean, URI)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final ClassLoader loader,
            final boolean currentContext, final java.net.URI configLocation) {
        return getFactory().getContext(LogManager.class.getName(), loader, null, currentContext, configLocation, null);
    }

    /** 当前上下文（上游 {@code getContext(ClassLoader, boolean, Object, URI)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final ClassLoader loader,
            final boolean currentContext, final Object externalContext, final java.net.URI configLocation) {
        return getFactory().getContext(LogManager.class.getName(), loader, externalContext, currentContext,
                configLocation, null);
    }

    /** 当前上下文（上游 {@code getContext(ClassLoader, boolean, Object, URI, String)}）。 */
    public static org.apache.logging.log4j.spi.LoggerContext getContext(final ClassLoader loader,
            final boolean currentContext, final Object externalContext, final java.net.URI configLocation,
            final String name) {
        return getFactory().getContext(LogManager.class.getName(), loader, externalContext, currentContext,
                configLocation, name);
    }

    /**
     * 上游会销毁整个 LoggerContext。
     *
     * @throws UnsupportedOperationException 总是抛出：销毁日志后端会让模组在退出阶段写的那几行无声消失，
     *                                       而那是排查崩溃时最要紧的线索。宁可在调用点响亮失败。
     */
    public static void shutdown() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " " +
                "unimute 不销毁日志后端：LogManager.shutdown() 会让模组在退出阶段的日志无声消失，"
                        + "这是故意不实现的成员（见 org.apache.logging.log4j.LogManager 的 javadoc）");
    }

    /**
     * 缓存键：名字 + 工厂类型。
     *
     * <p>为什么按工厂类型分键：上游同一个名字配不同消息工厂是<b>两只日志器</b>（工厂是日志器状态的一部分），
     * 合成一只会让 {@code getFormatterLogger("x")} 把 {@code getLogger("x")} 也变成 {@code %s} 风格。
     * 默认工厂那一档直接用名字当键，保证 {@code getLogger("x")} 与
     * {@code getLogger("x", ParameterizedMessageFactory.INSTANCE)} 是同一个实例。
     */
    private static String cacheKey(final String name, final MessageFactory factory) {
        return factory == PARAMETERIZED ? name : name + '\u0000' + factory.getClass().getName();
    }

    /** 调用栈里第一个既不是本类、也不是 {@code java.} 的帧的类名；取不到时给兜底名。 */
    private static String inferCallerName() {
        return StackWalker.getInstance()
                .walk(frames -> frames
                        .filter(frame -> !LogManager.class.getName().equals(frame.getClassName()))
                        .filter(frame -> !frame.getClassName().startsWith("java."))
                        .findFirst()
                        .map(StackWalker.StackFrame::getClassName)
                        .orElse(FALLBACK_LOGGER_NAME));
    }

    /**
     * {@code %s} 风格的消息工厂：{@code getFormatterLogger} 那一族用它。
     *
     * <p>上游在 {@code getFormatterLogger} 里用的是 {@code StringFormattedMessage}（同一条路），
     * 这里只是把「工厂」也落到我们的实现上，好让 {@link Logger#getMessageFactory()} 答得出来、也接得住
     * 模组自己 {@code factory.newMessage(...)} 的调用。
     */
    private static final class StringFormattedFactory implements MessageFactory {

        @Override
        public Message newMessage(final Object message) {
            return new StringFormattedMessage(Locale.getDefault(Locale.Category.FORMAT), "%s", message);
        }

        @Override
        public Message newMessage(final String message) {
            return new StringFormattedMessage(Locale.getDefault(Locale.Category.FORMAT), "%s", message);
        }

        @Override
        public Message newMessage(final String message, final Object... parameters) {
            return new StringFormattedMessage(Locale.getDefault(Locale.Category.FORMAT), message, parameters);
        }
    }

    /**
     * 把 {@link Logger} 的唯一写出点转给同名 {@code java.util.logging.Logger} 的实现。
     *
     * <p>实现的是 {@code spi.ExtendedLogger}（不是光 {@code Logger}）：上游 {@code LogManager.getLogger}
     * 静态类型是 {@code Logger}，而运行期实例是 {@code AbstractLogger}——它实现 {@code ExtendedLogger}，
     * 因此模组里 {@code (ExtendedLogger) LogManager.getLogger(...)} 这种强转在上游是成立的。
     * 我们这边照同一个事实给出实例，强转不会 {@code ClassCastException}。
     */
    private static final class JulLogger implements org.apache.logging.log4j.spi.ExtendedLogger {

        /** java.util.logging 的级别名 → 我们的级别。CONFIG/FINEST 没有对应的 log4j 常量，按相邻档折算。 */
        private static final java.util.Map<String, Level> KNOWN_LEVELS = java.util.Map.of(
                "OFF", Level.OFF,
                "SEVERE", Level.ERROR,
                "WARNING", Level.WARN,
                "INFO", Level.INFO,
                "CONFIG", Level.DEBUG,
                "FINE", Level.DEBUG,
                "FINER", Level.TRACE,
                "FINEST", Level.TRACE,
                "ALL", Level.ALL);

        private final String name;

        private final java.util.logging.Logger backend;

        private final MessageFactory messageFactory;

        private JulLogger(final String name, final MessageFactory messageFactory) {
            this.name = name;
            this.backend = java.util.logging.Logger.getLogger(name);
            this.messageFactory = messageFactory;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Level getLevel() {
            java.util.logging.Level configured = effectiveBackendLevel();
            return KNOWN_LEVELS.get(configured == null ? "" : configured.getName());
        }

        @Override
        public MessageFactory getMessageFactory() {
            return messageFactory;
        }

        /**
         * 后端实际生效的级别：java.util.logging 允许一个日志器不设级别而继承父节点，上游 log4j 的
         * {@code getLevel()} 答的是「生效值」而不是「有没有设过」，所以这里顺着继承链走到第一个设了级别的节点
         * （根日志器默认 INFO）。链上没有级别时返回 {@code null}——那是后端被配置成「无级别」的极端情形，
         * 我们不编一个值出来。
         */
        private java.util.logging.Level effectiveBackendLevel() {
            java.util.logging.Logger walker = backend;
            java.util.logging.Level configured = walker.getLevel();
            for (int guard = 0; configured == null && walker.getParent() != null && guard < 64; guard++) {
                walker = walker.getParent();
                configured = walker.getLevel();
            }
            return configured;
        }

        @Override
        public boolean isEnabled(final Level level) {
            return level.intValue() > Level.OFF.intValue() && backend.isLoggable(backendLevel(level));
        }

        /**
         * 唯一的写出点（{@link Logger} 的接口里只有这一条是抽象的）。
         *
         * <p>级别门槛在这里判（与上游 {@code AbstractLogger#logMessage} 同判据），所以调用方不需要自己再判一次；
         * {@code throwable} 为空时取消息自带的那个——{@code ParameterizedMessage} 会把「末位实参是异常」的那一条
         * 挂在自己的 {@code getThrowable()} 上，两条路都落到同一条记录。
         *
         * <p>{@code marker}/{@code fqcn}/{@code location} 不参与输出：{@code java.util.logging} 没有
         * marker 过滤，也没有上游那种调用点定位；伪造一份只会让排查的人以为这两样在起作用。
         */
        @Override
        public void logMessage(final Level level, final Marker marker, final String fqcn,
                final StackTraceElement location, final Message message, final Throwable throwable) {
            if (!isEnabled(level)) {
                return;
            }
            String text = message == null ? "null" : message.getFormattedMessage();
            Throwable attached = throwable;
            if (attached == null && message != null) {
                attached = message.getThrowable();
            }
            backend.log(backendLevel(level), text, attached);
        }

        @Override
        public String toString() {
            return name;
        }

        /** log4j 级别 → java.util.logging 级别。数值档位按上游常量排，自定义级别走数值区间。 */
        private static java.util.logging.Level backendLevel(final Level level) {
            return switch (level.name()) {
                case "OFF" -> java.util.logging.Level.OFF;
                case "FATAL", "ERROR" -> java.util.logging.Level.SEVERE;
                case "WARN" -> java.util.logging.Level.WARNING;
                case "INFO" -> java.util.logging.Level.INFO;
                case "DEBUG" -> java.util.logging.Level.FINE;
                case "TRACE" -> java.util.logging.Level.FINER;
                case "ALL" -> java.util.logging.Level.ALL;
                default -> numericLevel(level.intValue());
            };
        }

        /** 上游 {@code Level.forName} 造出来的自定义级别：按数值落进相邻档。 */
        private static java.util.logging.Level numericLevel(final int value) {
            if (value <= Level.OFF.intValue()) {
                return java.util.logging.Level.OFF;
            }
            if (value < Level.WARN.intValue()) {
                return java.util.logging.Level.SEVERE;
            }
            if (value < Level.INFO.intValue()) {
                return java.util.logging.Level.WARNING;
            }
            if (value < Level.DEBUG.intValue()) {
                return java.util.logging.Level.INFO;
            }
            if (value < Level.TRACE.intValue()) {
                return java.util.logging.Level.FINE;
            }
            return java.util.logging.Level.FINER;
        }
    }
}
