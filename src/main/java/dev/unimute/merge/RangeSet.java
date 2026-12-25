package dev.unimute.merge;

import dev.unimute.depend.VersionRange;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 版本区间集合：<b>只回答两个问题——某个版本在不在里面、两个集合有没有公共版本</b>。
 *
 * <h2>为什么这里有一份自己的解析，而不是再加一份求值器</h2>
 *
 * <p>上游两种写法都要认：Forge 的 Maven 区间（{@code [1.20,1.21)} / {@code [1,)} / {@code [1.0]}）与
 * Fabric 的谓词（{@code >=} / {@code ~} / {@code ^} / {@code x} 通配 / 空格并列 / {@code ||} 取或）。
 * 「求某个版本在不在里面」一律委托 {@link VersionRange#matchesOrNull}（比较逻辑只有一个实现）；
 * 本类额外承担的那件事是<b>「两个区间有没有公共版本」</b>——那是集合运算，不是求值，
 * 现有的求值器没有这个入口。为避免两份判据分叉，{@code RangeSetTest} 用同一批区间与版本
 * 对照 {@link VersionRange#matches} 逐格断言两边结论一致。
 *
 * <h2>判不了就不许说「不相交」</h2>
 *
 * <p>{@code 1.20.x} 这种通配（前缀）无法折成一条闭区间，两个通配集合是否相交取决于版本粒度。
 * 这一档一律<b>按「可能相交」处理</b>：宁可放过一对可疑的区间，也不许把正常制品判成依赖冲突。
 */
public final class RangeSet {

    /** 一个合取项：区间下界/上界（可无界）或前缀匹配，二者只会有一种。 */
    private record Bound(
            String lower, boolean lowerInclusive, String upper, boolean upperInclusive, String prefix) {

        boolean contains(String version) {
            if (prefix != null) {
                return version.equals(stripDot(prefix)) || version.startsWith(prefix);
            }
            if (lower != null) {
                int order = VersionRange.compare(version, lower);
                if (order < 0 || (order == 0 && !lowerInclusive)) {
                    return false;
                }
            }
            if (upper != null) {
                int order = VersionRange.compare(version, upper);
                return order < 0 || (order == 0 && upperInclusive);
            }
            return true;
        }
    }

    private final List<List<Bound>> disjuncts;

    private RangeSet(List<List<Bound>> disjuncts) {
        this.disjuncts = List.copyOf(disjuncts);
    }

    /** 全区间（{@code *} 与空串）。 */
    public static RangeSet any() {
        return new RangeSet(List.of(List.of()));
    }

    /**
     * 解析一段区间文本；读不懂返回空（调用方必须把它当拒绝，不许当满足）。
     *
     * @param text {@code [1.20,1.21)} / {@code >=1.0} / {@code >=1.20.1 <1.21} / {@code A || B}
     */
    public static Optional<RangeSet> parse(String text) {
        String trimmed = Texts.orEmpty(text).trim();
        if (trimmed.isEmpty() || trimmed.equals("*")) {
            return Optional.of(any());
        }
        List<List<Bound>> disjuncts = new ArrayList<>();
        boolean valid = true;
        for (String disjunct : trimmed.split("\\|\\|")) {
            String body = disjunct.trim();
            if (body.isEmpty()) {
                continue;
            }
            Optional<List<Bound>> bounds = bounds(body);
            if (bounds.isPresent()) {
                disjuncts.add(bounds.get());
            } else {
                valid = false;
            }
        }
        if (!valid || disjuncts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new RangeSet(disjuncts));
    }

    /** 一个合取项：Maven 区间（{@code [1.20,1.21)}）或空格并列的谓词。读不懂返回空。 */
    private static Optional<List<Bound>> bounds(String body) {
        if (body.charAt(0) == '[' || body.charAt(0) == '(') {
            return maven(body).map(List::of);
        }
        List<Bound> boundList = new ArrayList<>();
        boolean valid = true;
        for (String token : body.split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            Optional<Bound> predicated = predicate(token);
            if (predicated.isPresent()) {
                boundList.add(predicated.get());
            } else {
                valid = false;
            }
        }
        return valid ? Optional.of(boundList) : Optional.empty();
    }

    private static Optional<Bound> maven(String body) {
        char first = body.charAt(0);
        char last = body.charAt(body.length() - 1);
        if ((first != '[' && first != '(') || (last != ']' && last != ')')) {
            return Optional.empty();
        }
        boolean lowerInclusive = first == '[';
        boolean upperInclusive = last == ']';
        String inner = body.substring(1, body.length() - 1);
        int comma = inner.indexOf(',');
        if (comma < 0) {
            String single = inner.trim();
            if (single.isEmpty() || !lowerInclusive || !upperInclusive) {
                return Optional.empty();
            }
            if (!versionLike(single)) {
                return Optional.empty();
            }
            return Optional.of(new Bound(single, true, single, true, null));
        }
        String lower = inner.substring(0, comma).trim();
        String upper = inner.substring(comma + 1).trim();
        if ((!lower.isEmpty() && !versionLike(lower)) || (!upper.isEmpty() && !versionLike(upper))) {
            return Optional.empty();
        }
        return Optional.of(new Bound(
                lower.isEmpty() ? null : lower, lowerInclusive,
                upper.isEmpty() ? null : upper, upperInclusive, null));
    }

    private static Optional<Bound> predicate(String token) {
        String operator = "=";
        String version = token;
        for (String candidate : new String[] {">=", "<=", ">", "<", "=", "~", "^"}) {
            if (token.startsWith(candidate)) {
                operator = candidate;
                version = token.substring(candidate.length()).trim();
                break;
            }
        }
        if (version.endsWith("-")) {
            version = version.substring(0, version.length() - 1).trim();
        }
        if (version.isEmpty()) {
            return Optional.empty();
        }
        String lower = version;
        while (lower.endsWith("x") || lower.endsWith("X") || lower.endsWith("*")) {
            lower = lower.substring(0, lower.length() - 1).trim();
        }
        if (!lower.equals(version)) {
            if (!lower.isEmpty() && !lower.endsWith(".")) {
                lower = lower + ".";
            }
            return Optional.of(new Bound(null, false, null, false, lower.isEmpty() ? null : lower));
        }
        if (!versionLike(version)) {
            return Optional.empty();
        }
        return switch (operator) {
            case ">=" -> Optional.of(new Bound(version, true, null, false, null));
            case ">" -> Optional.of(new Bound(version, false, null, false, null));
            case "<=" -> Optional.of(new Bound(null, false, version, true, null));
            case "<" -> Optional.of(new Bound(null, false, version, false, null));
            case "~", "^" -> Optional.of(hull(operator, version));
            case "=" -> Optional.of(new Bound(version, true, version, true, null));
            default -> throw new IllegalArgumentException("未知的版本谓词运算符：" + operator);
        };
    }

    /** {@code ~1.2.3} → {@code [1.2.3,1.3)}；{@code ~1.2} → {@code [1.2,2)}；{@code ^1.2.3} → {@code [1.2.3,2)}。 */
    private static Bound hull(String operator, String version) {
        String[] segments = version.split("\\.");
        List<String> boundary = new ArrayList<>();
        if (operator.equals("^") || segments.length < 3) {
            boundary.add(bump(segments[0]));
        } else {
            boundary.addAll(List.of(segments).subList(0, segments.length - 2));
            boundary.add(bump(segments[segments.length - 2]));
        }
        return new Bound(version, true, String.join(".", boundary), false, null);
    }

    private static String bump(String segment) {
        StringBuilder digits = new StringBuilder();
        for (int index = 0; index < segment.length(); index++) {
            char current = segment.charAt(index);
            if (!Character.isDigit(current)) {
                break;
            }
            digits.append(current);
        }
        if (digits.isEmpty()) {
            return segment;
        }
        return Integer.toString(Integer.parseInt(digits.toString()) + 1);
    }

    /** 版本号只认点分数字（与求值器同一口径）：别的一律读不懂。 */
    private static boolean versionLike(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (!Character.isDigit(current) && current != '.' && current != '-' && current != '+') {
                return false;
            }
        }
        return Character.isDigit(text.charAt(0));
    }

    private static String stripDot(String prefix) {
        return prefix.endsWith(".") ? prefix.substring(0, prefix.length() - 1) : prefix;
    }

    /** 某个版本是否落在集合里。 */
    public boolean contains(String version) {
        for (List<Bound> bounds : disjuncts) {
            boolean all = true;
            for (Bound bound : bounds) {
                if (!bound.contains(version)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    /**
     * 两个集合有没有公共版本。
     *
     * <p>判定按合取项逐一收窄：下界取较大者、上界取较小者；上界下界相遇且有一侧开区间即为空。
     * 任何一侧出现前缀通配时<b>按可能相交处理</b>——见类注释。
     */
    public boolean overlaps(RangeSet other) {
        for (List<Bound> left : disjuncts) {
            for (List<Bound> right : other.disjuncts) {
                if (conjunctionOverlaps(left, right)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean conjunctionOverlaps(List<Bound> left, List<Bound> right) {
        String lower = null;
        boolean lowerInclusive = false;
        String upper = null;
        boolean upperInclusive = false;
        List<Bound> all = new ArrayList<>(left);
        all.addAll(right);
        for (Bound bound : all) {
            if (bound.prefix() != null) {
                return true;
            }
            if (bound.lower() != null) {
                if (lower == null) {
                    lower = bound.lower();
                    lowerInclusive = bound.lowerInclusive();
                } else {
                    int order = VersionRange.compare(bound.lower(), lower);
                    if (order > 0) {
                        lower = bound.lower();
                        lowerInclusive = bound.lowerInclusive();
                    } else if (order == 0) {
                        lowerInclusive = lowerInclusive && bound.lowerInclusive();
                    }
                }
            }
            if (bound.upper() != null) {
                if (upper == null) {
                    upper = bound.upper();
                    upperInclusive = bound.upperInclusive();
                } else {
                    int order = VersionRange.compare(bound.upper(), upper);
                    if (order < 0) {
                        upper = bound.upper();
                        upperInclusive = bound.upperInclusive();
                    } else if (order == 0) {
                        upperInclusive = upperInclusive && bound.upperInclusive();
                    }
                }
            }
        }
        if (lower == null || upper == null) {
            return true;
        }
        int order = VersionRange.compare(lower, upper);
        return order < 0 || (order == 0 && lowerInclusive && upperInclusive);
    }
}
