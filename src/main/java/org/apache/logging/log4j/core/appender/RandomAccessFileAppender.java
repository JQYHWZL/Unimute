package org.apache.logging.log4j.core.appender;

/**
 * 上游 log4j-core 2.19.0 的 {@code org.apache.logging.log4j.core.appender.RandomAccessFileAppender}：
 * 往一个随机访问文件里写日志的 appender。
 *
 * <h2>为什么这是一个「只有类型」的类</h2>
 *
 * <p>上游本类是 {@code final class extends AbstractOutputStreamAppender<RandomAccessFileManager>}——
 * 写出链上的一整条（manager + 缓冲 + 生命周期 + {@code Builder}）。语料对本类的引用是**类型引用**，
 * 没有任何成员调用；而本宿主**没有 appender 链**：模组日志由我们的
 * {@code org.apache.logging.log4j.LogManager} 直接送标准输出（见 {@code core/Appender} 的类注释）。
 *
 * <p>因此这里只提供类型本身：模组链接得到它，成员调用拿到 {@code NoSuchMethodError}。
 * **不声明 {@code append(LogEvent)} 的空实现**——那会让一个「写文件」的调用静默变成「什么都没写」，
 * 玩家装了模组却找不到日志文件，而这正是我们反复写过的「空的比缺的更坏」。
 *
 * <p>构造器同样不提供：上游是私有的，实例只能由 {@code createAppender(...)}/{@code newBuilder()} 造，
 * 我们不提供那两个入口。
 */
public final class RandomAccessFileAppender {

    private RandomAccessFileAppender() {
    }
}
