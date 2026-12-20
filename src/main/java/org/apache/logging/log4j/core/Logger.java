package org.apache.logging.log4j.core;

import org.apache.logging.log4j.Level;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.Logger}：log4j-core 版 logger
 * （比 {@code org.apache.logging.log4j.Logger} 多了 {@code getContext()} 与可改级别）。
 *
 * <h2>这一批只给类型与三条成员：为什么</h2>
 *
 * <p>上游本类的继承面是 {@code spi.AbstractLogger}——一个上百条方法的抽象类，把 {@code info/debug/error}
 * 的全部重载都放在那里。语料里对本类的引用是**类型引用**（描述符/字段），没有任何成员调用
 * （{@code handoffs/UNIM-279/gap-ledger.tsv} 的 log4j 段可以复核）。
 *
 * <p>所以这里**不造**那层壳：只声明 {@code getContext}/{@code getName}/{@code setLevel} 三条，
 * 并把「继承面未实现」写在明处。模组拿到本类实例的路径只有 {@code LoggerContext#getLogger}，
 * 而我们的 {@code LogManager} 返回的是 {@code org.apache.logging.log4j.Logger}（我们自己的实现），
 * 不经过这里——**没有被引用到的能力，不编一个空壳出来**。
 *
 * <p>对齐情况（{@code javap} 原文，2.19.0，我们声明的那一段）：
 *
 * <pre>
 * public class org.apache.logging.log4j.core.Logger extends org.apache.logging.log4j.spi.AbstractLogger {
 *   public org.apache.logging.log4j.core.Logger getParent();
 *   public org.apache.logging.log4j.core.LoggerContext getContext();
 *   public synchronized void setLevel(org.apache.logging.log4j.Level);
 * }
 * </pre>
 *
 * <p><b>没实现</b>：{@code extends spi.AbstractLogger}（上百条方法）与 {@code getParent()}（要父子 logger 树，
 * 我们没有配置树）——两者都在类注释里点名，缺了就是 {@code NoSuchMethodError}，不静默。
 */
public class Logger {

    private final LoggerContext context;

    private final String name;

    private volatile Level level;

    /**
     * 上游本类的构造器是 {@code protected}（只给自己人与子类），这里保持同样的可见性——
     * 公开化会让人以为可以自己造一个 core logger，而它没有配置树可依附。
     */
    protected Logger(LoggerContext context, String name, org.apache.logging.log4j.message.MessageFactory messageFactory) {
        this.context = context;
        this.name = name == null ? "" : name;
    }

    public LoggerContext getContext() {
        return context;
    }

    public String getName() {
        return name;
    }

    /** 上游语义：改这个 logger 自己的级别门槛（{@code null} = 继承父级；我们没有父级，所以 null 就是「不过滤」）。 */
    public synchronized void setLevel(Level level) {
        this.level = level;
    }

    /** 当前的级别门槛；没设过是 {@code null}（上游对「没有自己的级别」同样用 null）。 */
    public Level getLevel() {
        return level;
    }
}
