package dev.unimute.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.depend.VersionRange;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 区间集合与求值器必须给出同一个结论——这是「同一能力两个入口要说一样的话」的落实点。
 *
 * <p>{@link RangeSet} 只多做一件求值器没有的事：两个区间集合有没有公共版本。
 * 包含关系一律与 {@link VersionRange#matches} 逐格对照；分歧就是缺陷，不是「两种口径」。
 */
class RangeSetTest {

    @Test
    void containmentAgreesWithTheEvaluatorOnSharedForms() {
        record Case(String range, String version, boolean inside) {}

        List<Case> cases = List.of(
                new Case("[1.20,1.21)", "1.20.1", true),
                new Case("[1.20,1.21)", "1.21", false),
                new Case("[1.20,1.21)", "1.19.9", false),
                new Case("[1,)", "1.20.1", true),
                new Case("(,1.20.1]", "1.20.1", true),
                new Case("(,1.20.1]", "1.20.2", false),
                new Case("[1.0]", "1.0", true),
                new Case("[1.0]", "1.0.1", false),
                new Case(">=1.20.1 <1.21", "1.20.1", true),
                new Case(">=1.20.1 <1.21", "1.21.1", false),
                new Case(">=1.2", "1.10", true),
                new Case(">=1.2", "1.1", false),
                new Case("<2.0", "1.99", true),
                new Case("<2.0", "2.0", false),
                new Case("*", "0.0.1", true));

        for (Case one : cases) {
            boolean evaluator = VersionRange.matches(one.range(), one.version());
            boolean ours = RangeSet.parse(one.range()).orElseThrow().contains(one.version());
            assertEquals(evaluator, ours, "区间 " + one.range() + " 对版本 " + one.version() + " 的结论必须一致");
            assertEquals(one.inside(), ours, "期望值：" + one.range() + " / " + one.version());
        }
    }

    @Test
    void fabricConjunctionIsTheIntersectionOfItsClauses() {
        RangeSet set = RangeSet.parse(">=1.20.1 <1.21").orElseThrow();

        assertTrue(set.contains("1.20.1"));
        assertFalse(set.contains("1.21.1"));
    }

    @Test
    void disjunctionAcceptsAnyClause() {
        RangeSet set = RangeSet.parse("[1.19,1.19.4) || [1.20,1.21)").orElseThrow();

        assertTrue(set.contains("1.19.2"));
        assertTrue(set.contains("1.20.1"));
        assertFalse(set.contains("1.19.4"));
    }

    @Test
    void disjointRangesDoNotOverlap() {
        RangeSet left = RangeSet.parse("[1.0,1.2)").orElseThrow();
        RangeSet right = RangeSet.parse("[1.5,)").orElseThrow();

        assertFalse(left.overlaps(right));
        assertFalse(right.overlaps(left));
    }

    @Test
    void touchingIntervalsOverlapOnlyWhenBothSidesIncludeTheBoundary() {
        RangeSet left = RangeSet.parse("[1.0,1.5)").orElseThrow();
        RangeSet closed = RangeSet.parse("[1.5,2.0)").orElseThrow();
        RangeSet open = RangeSet.parse("(1.5,2.0)").orElseThrow();

        assertFalse(left.overlaps(closed), "[1.0,1.5) 与 [1.5,…) 在 1.5 处相通但不重叠");
        assertFalse(left.overlaps(open));
        assertTrue(RangeSet.parse("[1.0,1.5]").orElseThrow().overlaps(closed));
    }

    @Test
    void wildcardIsTreatedAsPossiblyOverlapping() {
        RangeSet wildcard = RangeSet.parse("1.20.x").orElseThrow();
        RangeSet other = RangeSet.parse("[1.19,1.19.4)").orElseThrow();

        assertTrue(wildcard.contains("1.20.1"));
        assertFalse(wildcard.contains("1.19.2"));
        assertTrue(wildcard.overlaps(other), "通配判不出粒度，宁可放过一对可疑区间，也不许误判冲突");
    }

    @Test
    void unparsableTextIsEmptyNotUniversal() {
        assertTrue(RangeSet.parse(">=banana").isEmpty(), "读不懂必须能被调用方看出来");
        assertTrue(RangeSet.parse("[1.0").isEmpty());
    }
}
