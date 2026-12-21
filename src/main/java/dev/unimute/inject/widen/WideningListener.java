package dev.unimute.inject.widen;

/**
 * 放宽过程中发生的事实回送口：命中了哪一条、改成了什么、哪条规则白来了。
 *
 * <h2>为什么改写核心不自己打日志</h2>
 *
 * <p>同一个核心要同时喂两种形状截然不同的记录：AW 那边记「第几条声明真的改了字节」（还有 transitive 单列），
 * AT 那边逐条打 {@code access-transform target=… source=…}。把打印写进核心，就得在核心里按格式分支——
 * 那正是「两份实现」换了个位置。所以核心只回答事实，两种账由 {@link WideningRule.Frontend} 对应的
 * 监听者各自去写。
 */
public interface WideningListener {

    /** 一份字节日志开始：这份字节归这份计划管（{@code started} 只对计划覆盖到的类发生）。 */
    default void started(String internalName) {}

    /** 一条规则真的改了访问位。{@code innerEntry} 表示改的是引用方的 {@code InnerClasses} 表。 */
    default void matched(WideningRule rule, String member, int before, int after, boolean innerEntry) {}

    /** 一条规则命中了、但目标本来就够宽（幂等），没有可改的位。 */
    default void skipped(WideningRule rule, String member, int actual, boolean innerEntry) {}

    /** 一条规则在这一份字节里一个目标都没命中。 */
    default void unmatched(WideningRule rule) {}

    /** 什么都不关心的监听者（预演、比对用）。 */
    WideningListener NONE = new WideningListener() {};
}
