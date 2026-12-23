package dev.unimute.merge;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 一条合并冲突：<b>哪一类、撞在哪个对象上、双方是谁、见证是什么</b>。
 *
 * <h2>见证不是一段文字，是一个可重算的断言</h2>
 *
 * <p>{@link #minimalSet()} 是最小冲突集，{@link #singletonVerdicts()} 是「只放其中一件时本层是否放行」。
 * 两者一起构成 {@link Attribution.ConflictWitness}，而 <b>归因判定只有 {@link FailureClassifier} 一处</b>：
 * 见证不成立（少于两件、成员重复、有一件单独就不通过）时那条拒绝会被它降级成
 * {@code ATTRIBUTION_UNPROVEN}（我方债）。本类不自己判「算不算冲突」——自己判一遍就会出现
 * 「本层说冲突、归因表说加载器缺陷」的两份答案。
 *
 * <p>{@link #detail()} 是给人看的那一句：哪个制品、和谁、撞在哪个成员/路径/依赖上、原文是什么。
 * 少了它，见证只剩两个 id，读的人不知道该由哪一家改。
 */
public record MergeFinding(
        MergeSubject subject,
        String code,
        String clause,
        String target,
        List<String> minimalSet,
        Map<String, Boolean> singletonVerdicts,
        String detail) {

    public MergeFinding {
        Objects.requireNonNull(subject, "subject");
        code = Texts.require(code, "merge.finding.code");
        clause = Texts.require(clause, "merge.finding.clause");
        target = Texts.require(target, "merge.finding.target");
        detail = Texts.require(detail, "merge.finding.detail");
        minimalSet = List.copyOf(minimalSet);
        singletonVerdicts = Map.copyOf(new LinkedHashMap<>(singletonVerdicts));
    }

    /**
     * 只有「至少两件、互不相同、且每一件单独存在时本层都放行」才算可定责的冲突。
     *
     * <p>判据与 {@link FailureClassifier} 的残余分支同形，但<b>这里只用来回答「见证是否成形」</b>，
     * 不参与归因；归因仍由那次 {@link #toRefusal()} 里的分类给出。
     */
    public boolean witnessed() {
        if (minimalSet.size() < 2 || new LinkedHashSet<>(minimalSet).size() != minimalSet.size()) {
            return false;
        }
        for (String member : minimalSet) {
            if (!Boolean.TRUE.equals(singletonVerdicts.get(member))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 转成拒绝记录：<b>无论见证是否成形都走同一条 {@link Attribution} 通道</b>。
     *
     * <p>成形 → {@code MOD_CONFLICT}；不成形 → 分类器把码换成 {@code ATTRIBUTION_UNPROVEN} 并归我方。
     * 这就是「给不出见证的冲突降级为我方缺陷」的<b>唯一实现</b>，不在本层再写一遍。
     */
    public LoadRefusal toRefusal() {
        return Refusals.refuse(new FailureClassifier.Draft(
                code,
                target,
                clause,
                detail,
                new Attribution.ConflictWitness(minimalSet, singletonVerdicts)));
    }
}
