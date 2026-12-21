package org.spongepowered.asm.mixin.injection.selectors;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorByName}：
 * 一个**按名字**指目标的选择器（{@code owner.name(desc)} 这一族）。
 *
 * <p>上游 {@code javap} 原文（0.8.5）：
 *
 * <pre>
 * public interface ITargetSelectorByName extends ITargetSelector {
 *   String getOwner(); String getName(); String getDesc(); String toDescriptor();
 *   MatchResult matches(String owner, String name, String desc);
 * }
 * </pre>
 *
 * <p>其余成员（{@code next}/{@code configure}/{@code validate}/{@code attach}/
 * {@code getMinMatchCount}/{@code getMaxMatchCount}/{@code match}）继承自 {@link ITargetSelector}。
 * 本接口**不多声明任何成员**：多一条，实现类就被要求实现一条上游从未要求的方法。
 */
public interface ITargetSelectorByName extends ITargetSelector {

    String getOwner();

    String getName();

    String getDesc();

    /** 上游原样：把这条引用拼成带描述的形态（{@code Lowner;name(desc)return}）。 */
    String toDescriptor();

    /** 上游原样：对一条「候选成员」判匹配强度。 */
    MatchResult matches(String owner, String name, String desc);
}
