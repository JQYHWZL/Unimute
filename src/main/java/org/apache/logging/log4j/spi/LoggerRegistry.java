package org.apache.logging.log4j.spi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.apache.logging.log4j.message.MessageFactory;

/**
 * upstream: log4j2 <b>2.19.0</b> {@code org.apache.logging.log4j.spi.LoggerRegistry}
 * （{@code class}，{@code T extends ExtendedLogger}）。
 *
 * <p>上游用它做「上下文 → 日志器」的两级登记：外层键是消息工厂的类型名（同一个名字配不同工厂是两只日志器），
 * 内层键是日志器名。{@code LoggerContext} 自己每读一个日志器就往里放一份，于是「同名同实例」和
 * 「这个上下文里现在有哪些日志器」两件事由同一张表回答。
 *
 * <h2>为什么它必须是真的表，而不是空壳</h2>
 *
 * <p>它会出现在<b>上游 {@code LoggerContext} 实现的字节码里</b>（{@code putIfAbsent} / {@code getLogger}），
 * 也会被编排层的代码调用来枚举日志器（{@code getLoggers()}，启动摘要那一类用途）。返回空集合不会报错，
 * 但会让「本次加载注册了哪些日志器」这一类问题永远答「一个都没有」——那正是我们反复禁止的假值。
 *
 * <p>线程安全按上游语义：{@code ConcurrentMap} 承载，读多写少，不整体加锁。
 */
public class LoggerRegistry<T extends ExtendedLogger> {

    /** 外层键：消息工厂的类名（上游用同一口径，{@code (null)} 那一档是「没有工厂」）。 */
    private static final String DEFAULT_KEY = "(null)";

    /** 上游的建表工厂：允许换一份 {@code Map} 实现（例如带弱引用或带上限的）。 */
    public interface MapFactory<T extends ExtendedLogger> {

        /** 内层表：日志器名 → 日志器。 */
        Map<String, T> createInnerMap();

        /** 外层表：消息工厂类名 → 内层表。 */
        Map<String, Map<String, T>> createOuterMap();

        /** 往内层表里放（允许实现方换一份并发策略）。 */
        void putIfAbsent(Map<String, T> innerMap, String name, T logger);
    }

    /** 默认的建表工厂：并发表，与上游缺省一致。 */
    private static final class ConcurrentMapFactory<T extends ExtendedLogger> implements MapFactory<T> {

        @Override
        public Map<String, T> createInnerMap() {
            return new ConcurrentHashMap<>();
        }

        @Override
        public Map<String, Map<String, T>> createOuterMap() {
            return new ConcurrentHashMap<>();
        }

        @Override
        public void putIfAbsent(final Map<String, T> innerMap, final String name, final T logger) {
            innerMap.putIfAbsent(name, logger);
        }
    }

    private final MapFactory<T> factory;

    private final ConcurrentMap<String, Map<String, T>> registry = new ConcurrentHashMap<>();

    /** 用默认建表工厂（上游无参构造）。 */
    public LoggerRegistry() {
        this(new ConcurrentMapFactory<>());
    }

    /** 用调用方给的建表工厂。 */
    public LoggerRegistry(final MapFactory<T> factory) {
        this.factory = Objects.requireNonNull(factory, "MapFactory");
    }

    /** 按名字取日志器（默认工厂那一档）。 */
    public T getLogger(final String name) {
        return getLogger(name, null);
    }

    /** 按名字 + 消息工厂取日志器；没有登记过就答 {@code null}（上游语义：这里不造日志器）。 */
    public T getLogger(final String name, final MessageFactory messageFactory) {
        Map<String, T> inner = registry.get(factoryKey(messageFactory));
        return inner == null ? null : inner.get(name);
    }

    /** 全部已登记日志器。 */
    public Collection<T> getLoggers() {
        return getLoggers(new ArrayList<>());
    }

    /** 把已登记的日志器收集进调用方给的集合（上游同签名：调用方提供容器，避免每次分配）。 */
    public Collection<T> getLoggers(final Collection<T> target) {
        Collection<T> into = target == null ? new ArrayList<>() : target;
        for (Map<String, T> inner : registry.values()) {
            into.addAll(inner.values());
        }
        return into;
    }

    /** 有没有登记过这个名字。 */
    public boolean hasLogger(final String name) {
        return getLogger(name) != null;
    }

    /** 有没有登记过这个名字 + 这个工厂。 */
    public boolean hasLogger(final String name, final MessageFactory messageFactory) {
        return getLogger(name, messageFactory) != null;
    }

    /** 有没有登记过这个名字 + 这个工厂类型。 */
    public boolean hasLogger(final String name, final Class<? extends MessageFactory> messageFactoryClass) {
        Map<String, T> inner = registry.get(factoryKey(messageFactoryClass));
        return inner != null && inner.get(name) != null;
    }

    /**
     * 登记一只日志器（已存在就不动，返回前一只）。
     *
     * <p>与上游一致：同名同工厂只留第一只——日志器的身份在整条链上必须唯一，换掉它会让别处持有的引用
     * 与注册表里的那只不是同一个对象。
     */
    public void putIfAbsent(final String name, final MessageFactory messageFactory, final T logger) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(logger, "logger");
        String key = factoryKey(messageFactory);
        Map<String, T> inner = registry.computeIfAbsent(key, ignored -> factory.createInnerMap());
        factory.putIfAbsent(inner, name, logger);
    }

    /** 外层键：工厂类型名；没有工厂时用上游那一个固定串。 */
    private static String factoryKey(final MessageFactory messageFactory) {
        return messageFactory == null ? DEFAULT_KEY : messageFactory.getClass().getName();
    }

    /** 外层键：按类型（{@code hasLogger(name, Class)} 用它）。 */
    private static String factoryKey(final Class<? extends MessageFactory> messageFactoryClass) {
        return messageFactoryClass == null ? DEFAULT_KEY : messageFactoryClass.getName();
    }
}
