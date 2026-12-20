package org.spongepowered.asm.mixin.injection.selectors;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.ITargetSelector}：
 * 「一个选择器」（{@code @Inject(method=…)} 里那一串）的接口。
 *
 * <h2>语料引用</h2>
 *
 * <p>本接口及其嵌套 {@code Configure} 在 45 件语料里是**类型/枚举引用**；逐条证据见
 * {@code handoffs/UNIM-279/gap-ledger.tsv} 的 mixin 段。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public interface org.spongepowered.asm.mixin.injection.selectors.ITargetSelector {
 *   ITargetSelector next();
 *   ITargetSelector configure(ITargetSelector.Configure, java.lang.String...);
 *   ITargetSelector validate() throws InvalidSelectorException;
 *   ITargetSelector attach(ISelectorContext) throws InvalidSelectorException;
 *   int getMinMatchCount();
 *   int getMaxMatchCount();
 *   &lt;TNode&gt; MatchResult match(ElementNode&lt;TNode&gt;);
 *   enum Configure { SELECT_MEMBER, SELECT_INSTRUCTION, MOVE, ORPHAN, TRANSFORM, PERMISSIVE, CLEAR_LIMITS }
 * }
 * </pre>
 *
 * <p><b>实现了</b>：接口全部方法 + 嵌套枚举 {@link Configure} 的七个取值（顺序与名字照抄：
 * 顺序进了 {@code values()}，换序会让按序号的序列化/比较错位）。
 *
 * <p><b>没实现</b>：{@code toString}/{@code getCandidateId} 一类上游的 {@code default} 方法——
 * 它们只影响日志文案，语料零引用；不声明即 {@code NoSuchMethodError}，不会静默返回空串。
 */
public interface ITargetSelector {

    ITargetSelector next();

    ITargetSelector configure(Configure adjustment, String... args);

    ITargetSelector validate() throws InvalidSelectorException;

    ITargetSelector attach(ISelectorContext context) throws InvalidSelectorException;

    int getMinMatchCount();

    int getMaxMatchCount();

    <TNode> MatchResult match(ElementNode<TNode> node);

    /** 上游的选择器配置档位（顺序照抄）。 */
    enum Configure {
        SELECT_MEMBER,
        SELECT_INSTRUCTION,
        MOVE,
        ORPHAN,
        TRANSFORM,
        PERMISSIVE,
        CLEAR_LIMITS
    }
}
