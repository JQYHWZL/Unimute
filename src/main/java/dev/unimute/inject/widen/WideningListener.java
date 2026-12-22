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

    /**
     * 一条**没写描述符**的规则在这份字节里命中了不止一个成员：同名重载，我们无从判定它指的是哪一个。
     *
     * <p>为什么这件事要单独回送而不是塞进 {@link #matched}：{@code matched} 回答的是「改到了谁」，
     * 这条回答的是「这条规则本身不够精确」。两种读者的处置不同——前者进自证行，后者进缺口台账
     * （我们欠一个描述符，不是模组写错了）。规则写了描述符就不会走到这里：那是精确命中。
     */
    default void ambiguous(WideningRule rule, java.util.List<String> members) {}

    /**
     * 规则写了描述符，而这份字节里<b>没有那个成员</b>（名字 + 描述符对不上），但同名成员在：按名字重试了一次。
     *
     * <p>为什么要有这一档：描述符是我们从上游 AT 抄下来的，抄的是哪一版就决定了它对不对。上游换了版本、
     * 我们的资产没跟上时，症状与「规则从没生效」一模一样——而只按名字匹配的旧行为反而会命中。
     * 于是这一档的处置是「退回按名字 + 记一条缺口」：功能不丢，事实不藏。{@code members} 是按名字真正命中的那几条。
     */
    default void descriptorDrifted(WideningRule rule, java.util.List<String> members) {}

    /** 什么都不关心的监听者（预演、比对用）。 */
    WideningListener NONE = new WideningListener() {};
}
