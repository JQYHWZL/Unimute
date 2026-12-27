package org.apache.maven.artifact.versioning;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

/**
 * 上游 {@code maven-artifact 3.8.5} 的 {@code org.apache.maven.artifact.versioning.VersionRange}。
 *
 * <p><b>为什么由我们提供</b>：{@code IModInfo.UNBOUNDED} 与 {@code IModInfo.ModVersion#getVersionRange()}
 * 的描述符里都是这个类型（语料里 mixinextras / flywheel 拿它做版本判定）；缺它，上游那两个签名就声明不出来。
 * 与 {@link ArtifactVersion} 是同一条理由，不是「顺手补一个」。
 *
 * <h2>已实现（照 Maven 语义）</h2>
 *
 * <ul>
 *   <li>空规格串 = 无推荐版本、无限制（{@link #hasRestrictions()} 为 {@code false}）——这正是上游
 *       {@code IModInfo.UNBOUNDED} 的取值方式；</li>
 *   <li>区间：{@code [1.0,2.0)}、{@code (1.0,2.0]}、{@code [1.0,2.0]}、{@code (1.0,2.0)}、
 *       开区间 {@code [1.0,)} 与 {@code (,2.0]}，以及逗号并列的并集（任一满足即可）；</li>
 *   <li>单点 {@code [1.0]}、推荐版本 {@link #createFromVersion(String)}。</li>
 * </ul>
 *
 * <h2>读不懂就抛，不当成「没有限制」</h2>
 *
 * <p>{@link #createFromVersionSpec(String)} 遇到不认识的形态抛 {@link InvalidVersionSpecificationException}。
 * 把读不懂的范围折成「满足一切」，等于把一次拒绝变成一次放行——那正是本项目反复出现的那类静默错误。
 */
public class VersionRange {

    private final ArtifactVersion recommendedVersion;
    private final List<Restriction> restrictions;

    private VersionRange(ArtifactVersion recommendedVersion, List<Restriction> restrictions) {
        this.recommendedVersion = recommendedVersion;
        this.restrictions = restrictions == null ? null : List.copyOf(restrictions);
    }

    /** 只有一个推荐版本、不限制上下界（上游 {@code createFromVersion} 的语义）。 */
    public static VersionRange createFromVersion(String version) {
        return new VersionRange(new DefaultArtifactVersion(Objects.requireNonNull(version, "version")), null);
    }

    /**
     * 按 Maven 的范围语法建一个范围。空串表示无任何限制。
     *
     * @throws InvalidVersionSpecificationException 规格读不懂（缺括号、上下界都空还带逗号等）
     */
    public static VersionRange createFromVersionSpec(String spec) throws InvalidVersionSpecificationException {
        Objects.requireNonNull(spec, "spec");
        String trimmed = spec.trim();
        if (trimmed.isEmpty()) {
            return new VersionRange(null, null);
        }
        List<Restriction> parsed = new ArrayList<>();
        for (String clause : splitOnTopLevelCommas(trimmed)) {
            parsed.add(parseClause(clause));
        }
        return new VersionRange(null, List.copyOf(parsed));
    }

    public ArtifactVersion getRecommendedVersion() {
        return recommendedVersion;
    }

    /** 范围内的各段；{@code null} 表示这一段根本没有下界。 */
    /** 两个范围的交集（Maven 3.8.5 {@code VersionRange.restrict} 的语义）。 */
    public VersionRange restrict(VersionRange restriction) {
        Objects.requireNonNull(restriction, "restriction");
        List<Restriction> left = this.restrictions;
        List<Restriction> right = restriction.restrictions;
        List<Restriction> restricted;
        if (left == null || left.isEmpty()) {
            restricted = right;
        } else if (right == null || right.isEmpty()) {
            restricted = left;
        } else {
            List<Restriction> intersected = new ArrayList<>();
            for (Restriction a : left) {
                for (Restriction b : right) {
                    Restriction merged = intersect(a, b);
                    if (merged != null) {
                        intersected.add(merged);
                    }
                }
            }
            restricted = intersected;
        }
        return new VersionRange(this.recommendedVersion, restricted);
    }

    private static Restriction intersect(Restriction a, Restriction b) {
        ArtifactVersion lower = a.getLowerBound();
        boolean lowerInclusive = a.isLowerBoundInclusive();
        if (b.getLowerBound() != null) {
            int cmp = lower == null ? 1 : lower.compareTo(b.getLowerBound());
            if (cmp < 0) {
                lower = b.getLowerBound();
                lowerInclusive = b.isLowerBoundInclusive();
            } else if (cmp == 0) {
                lowerInclusive = lowerInclusive && b.isLowerBoundInclusive();
            }
        }
        ArtifactVersion upper = a.getUpperBound();
        boolean upperInclusive = a.isUpperBoundInclusive();
        if (b.getUpperBound() != null) {
            int cmp = upper == null ? -1 : upper.compareTo(b.getUpperBound());
            if (cmp > 0) {
                upper = b.getUpperBound();
                upperInclusive = b.isUpperBoundInclusive();
            } else if (cmp == 0) {
                upperInclusive = upperInclusive && b.isUpperBoundInclusive();
            }
        }
        if (lower != null && upper != null) {
            int cmp = lower.compareTo(upper);
            if (cmp > 0 || (cmp == 0 && !(lowerInclusive && upperInclusive))) {
                return null;
            }
        }
        return new Restriction(lower, lowerInclusive, upper, upperInclusive);
    }

    public List<Restriction> getRestrictions() {
        return restrictions == null ? null : Collections.unmodifiableList(restrictions);
    }

    /** 上游 {@code VersionRange#cloneOf()}：复制一份 Restrictions 列表。 */
    @Deprecated
    public VersionRange cloneOf() {
        List<Restriction> copiedRestrictions = null;
        if (restrictions != null) {
            copiedRestrictions = new ArrayList<>();
            if (!restrictions.isEmpty()) {
                copiedRestrictions.addAll(restrictions);
            }
        }
        return new VersionRange(recommendedVersion, copiedRestrictions);
    }

    /** 上游 {@code VersionRange#restrict(VersionRange)}：两段范围的交集。 */
    @Deprecated
    public VersionRange restrict(VersionRange restriction) {
        List<Restriction> r1 = restrictions == null ? Collections.emptyList() : restrictions;
        List<Restriction> r2 = restriction.restrictions == null
                ? Collections.emptyList() : restriction.restrictions;
        List<Restriction> restricted;
        if (r1.isEmpty() || r2.isEmpty()) {
            restricted = Collections.emptyList();
        } else {
            restricted = Collections.unmodifiableList(intersection(r1, r2));
        }
        ArtifactVersion version = null;
        if (!restricted.isEmpty()) {
            for (Restriction r : restricted) {
                if (recommendedVersion != null && r.containsVersion(recommendedVersion)) {
                    version = recommendedVersion;
                    break;
                } else if (version == null && restriction.getRecommendedVersion() != null
                        && r.containsVersion(restriction.getRecommendedVersion())) {
                    version = restriction.getRecommendedVersion();
                }
            }
        } else if (recommendedVersion != null) {
            version = recommendedVersion;
        } else if (restriction.recommendedVersion != null) {
            version = restriction.recommendedVersion;
        }
        return new VersionRange(version, restricted);
    }

    private List<Restriction> intersection(List<Restriction> r1, List<Restriction> r2) {
        List<Restriction> result = new ArrayList<>(r1.size() + r2.size());
        Iterator<Restriction> i1 = r1.iterator();
        Iterator<Restriction> i2 = r2.iterator();
        Restriction res1 = i1.next();
        Restriction res2 = i2.next();
        boolean done = false;
        while (!done) {
            if (res1.getLowerBound() == null || res2.getUpperBound() == null
                    || res1.getLowerBound().compareTo(res2.getUpperBound()) <= 0) {
                if (res1.getUpperBound() == null || res2.getLowerBound() == null
                        || res1.getUpperBound().compareTo(res2.getLowerBound()) >= 0) {
                    ArtifactVersion lower;
                    ArtifactVersion upper;
                    boolean lowerInclusive;
                    boolean upperInclusive;
                    if (res1.getLowerBound() == null) {
                        lower = res2.getLowerBound();
                        lowerInclusive = res2.isLowerBoundInclusive();
                    } else if (res2.getLowerBound() == null) {
                        lower = res1.getLowerBound();
                        lowerInclusive = res1.isLowerBoundInclusive();
                    } else {
                        int comparison = res1.getLowerBound().compareTo(res2.getLowerBound());
                        if (comparison < 0) {
                            lower = res2.getLowerBound();
                            lowerInclusive = res2.isLowerBoundInclusive();
                        } else if (comparison == 0) {
                            lower = res1.getLowerBound();
                            lowerInclusive = res1.isLowerBoundInclusive() && res2.isLowerBoundInclusive();
                        } else {
                            lower = res1.getLowerBound();
                            lowerInclusive = res1.isLowerBoundInclusive();
                        }
                    }
                    if (res1.getUpperBound() == null) {
                        upper = res2.getUpperBound();
                        upperInclusive = res2.isUpperBoundInclusive();
                    } else if (res2.getUpperBound() == null) {
                        upper = res1.getUpperBound();
                        upperInclusive = res1.isUpperBoundInclusive();
                    } else {
                        int comparison = res1.getUpperBound().compareTo(res2.getUpperBound());
                        if (comparison < 0) {
                            upper = res1.getUpperBound();
                            upperInclusive = res1.isUpperBoundInclusive();
                        } else if (comparison == 0) {
                            upper = res1.getUpperBound();
                            upperInclusive = res1.isUpperBoundInclusive() && res2.isUpperBoundInclusive();
                        } else {
                            upper = res2.getUpperBound();
                            upperInclusive = res2.isUpperBoundInclusive();
                        }
                    }
                    if (lower == null || upper == null || lower.compareTo(upper) != 0) {
                        result.add(new Restriction(lower, lowerInclusive, upper, upperInclusive));
                    } else if (lowerInclusive && upperInclusive) {
                        result.add(new Restriction(lower, lowerInclusive, upper, upperInclusive));
                    }
                    if (upper == res2.getUpperBound()) {
                        if (i2.hasNext()) {
                            res2 = i2.next();
                        } else {
                            done = true;
                        }
                    } else if (i1.hasNext()) {
                        res1 = i1.next();
                    } else {
                        done = true;
                    }
                } else if (i1.hasNext()) {
                    res1 = i1.next();
                } else {
                    done = true;
                }
            } else if (i2.hasNext()) {
                res2 = i2.next();
            } else {
                done = true;
            }
        }
        return result;
    }

    /** 上游 {@code VersionRange#matchVersion(List)}：在给定版本里挑满足本范围的最大者。 */
    public ArtifactVersion matchVersion(List<ArtifactVersion> versions) {
        ArtifactVersion matched = null;
        for (ArtifactVersion version : versions) {
            if (containsVersion(version)) {
                if (matched == null || version.compareTo(matched) > 0) {
                    matched = version;
                }
            }
        }
        return matched;
    }

    /** 有没有上下界限制。空规格串答 {@code false}。 */
    public boolean hasRestrictions() {
        return restrictions != null && !restrictions.isEmpty();
    }

    /**
     * 上游 {@code getSelectedVersion}：只给推荐版本；只有范围没有推荐版本时抛
     * {@link OverConstrainedVersionException}（与上游 3.8.5 一致，不替调用方挑版本）。
     */
    public ArtifactVersion getSelectedVersion(org.apache.maven.artifact.Artifact artifact)
            throws OverConstrainedVersionException {
        if (recommendedVersion != null) {
            return recommendedVersion;
        }
        if (restrictions == null || restrictions.isEmpty()) {
            throw new OverConstrainedVersionException("The artifact has no valid ranges", artifact);
        }
        return null;
    }

    /**
     * 上游 {@code isSelectedVersionKnown}：有推荐版本才答 {@code true}；只有范围没有推荐版本时抛
     * {@link OverConstrainedVersionException}（与上游 3.8.5 一致）。
     */
    public boolean isSelectedVersionKnown(org.apache.maven.artifact.Artifact artifact)
            throws OverConstrainedVersionException {
        if (recommendedVersion != null) {
            return true;
        }
        if (restrictions == null || restrictions.isEmpty()) {
            throw new OverConstrainedVersionException("The artifact has no valid ranges", artifact);
        }
        return false;
    }

    /** 版本是否落在这个范围里；无限制的范围恒真。 */
    public boolean containsVersion(ArtifactVersion version) {
        Objects.requireNonNull(version, "version");
        if (!hasRestrictions()) {
            if (recommendedVersion == null) {
                return true;
            }
            return recommendedVersion.compareTo(version) == 0;
        }
        for (Restriction restriction : restrictions) {
            if (restriction.containsVersion(version)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        if (!hasRestrictions()) {
            return recommendedVersion == null ? "(,)" : recommendedVersion.toString();
        }
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < restrictions.size(); index++) {
            if (index > 0) {
                text.append(',');
            }
            text.append(restrictions.get(index));
        }
        return text.toString();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof VersionRange)) {
            return false;
        }
        VersionRange other = (VersionRange) obj;
        return Objects.equals(recommendedVersion, other.recommendedVersion)
                && Objects.equals(restrictions, other.restrictions);
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 31 * hash + (recommendedVersion == null ? 0 : recommendedVersion.hashCode());
        hash = 31 * hash + (restrictions == null ? 0 : restrictions.hashCode());
        return hash;
    }

    private static List<String> splitOnTopLevelCommas(String spec) {
        List<String> clauses = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int index = 0; index < spec.length(); index++) {
            char character = spec.charAt(index);
            if (character == '[' || character == '(') {
                depth++;
            } else if (character == ']' || character == ')') {
                depth--;
            } else if (character == ',' && depth == 0) {
                clauses.add(spec.substring(start, index));
                start = index + 1;
            }
        }
        clauses.add(spec.substring(start));
        return clauses;
    }

    private static Restriction parseClause(String clause) throws InvalidVersionSpecificationException {
        String text = clause.trim();
        if (text.length() < 2) {
            throw new InvalidVersionSpecificationException("范围片段太短，读不懂: '" + clause + "'");
        }
        char open = text.charAt(0);
        char close = text.charAt(text.length() - 1);
        if ((open != '[' && open != '(') || (close != ']' && close != ')')) {
            throw new InvalidVersionSpecificationException("范围片段缺括号，读不懂: '" + clause + "'");
        }
        String body = text.substring(1, text.length() - 1);
        int comma = body.indexOf(',');
        if (comma < 0) {
            if (open != '[' || close != ']' || body.isBlank()) {
                throw new InvalidVersionSpecificationException("单点范围必须写成 [版本]: '" + clause + "'");
            }
            DefaultArtifactVersion single = new DefaultArtifactVersion(body.trim());
            return new Restriction(single, true, single, true);
        }
        String lower = body.substring(0, comma).trim();
        String upper = body.substring(comma + 1).trim();
        boolean noLower = lower.isEmpty();
        boolean noUpper = upper.isEmpty();
        if (noLower && noUpper && open == '[' && close == ']') {
            return Restriction.EVERYTHING;
        }
        if (noLower && noUpper) {
            throw new InvalidVersionSpecificationException("上下界都空且不是 [ , ]，读不懂: '" + clause + "'");
        }
        return new Restriction(
                noLower ? null : new DefaultArtifactVersion(lower),
                open == '[',
                noUpper ? null : new DefaultArtifactVersion(upper),
                close == ']');
    }
}
