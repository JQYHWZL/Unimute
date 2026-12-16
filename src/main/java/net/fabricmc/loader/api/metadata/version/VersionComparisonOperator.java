package net.fabricmc.loader.api.metadata.version;

import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.api.metadata.version.VersionComparisonOperator}。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/api/metadata/version/VersionComparisonOperator.java（常量顺序 + 每个常量的 test/min/max）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 里同名文件逐行对照（该 jar 的 sha256
 * 与 {@code tools/classgate/upstream/manifest.tsv} 的 {@code fabric-loader-0.15.11} 行一致：
 * {@code f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08}）。常量的
 * <b>名字、顺序、构造参数</b>都是上游原文：{@code GREATER_EQUAL}/{@code LESS_EQUAL}/{@code GREATER}/
 * {@code LESS}/{@code EQUAL}/{@code SAME_TO_NEXT_MINOR}/{@code SAME_TO_NEXT_MAJOR}，顺序保证
 * {@code ">="} 先于 {@code ">"} 被串匹配命中；{@code ordinal()} 对模组可见，所以顺序不许改。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #getSerialized()}、{@link #isMinInclusive()}、{@link #isMaxInclusive()}：实现，向上游照抄。</li>
 *   <li>{@link #test(Version, Version)}：实现。上游的两支语义照抄——两边都是语义版本时按组件比；
 *       否则只要有一端是闭区间就退化成「友好串相等」，两端都是开区间则 {@code false}。
 *       这条退化不是我们的发明，是上游原文，模组可能依赖它（{@code "1.20.1" = "1.20.1"} 走的就是这支）。</li>
 *   <li>{@link #test(SemanticVersion, SemanticVersion)}：每个常量各自实现，与上游每个常量体逐行一致。</li>
 *   <li>{@link #minVersion(SemanticVersion)}：默认 {@code null}（上游默认实现），{@code >=}/{@code <=}/{@code >}/{@code <}/{@code =}/{@code ~}/{@code ^} 里
 *       上游给了实现的六个常量都照抄。</li>
 *   <li>{@link #maxVersion(SemanticVersion)}：{@code ~} 与 {@code ^} 上游用
 *       {@code new SemanticVersionImpl(new int[]{…}, "", null)} 造上界。我们唯一的版本实现是
 *       {@link SemanticVersion#parse(String)}（{@code dev.unimute.host.FabricModIndex.parseVersion}），
 *       所以这里用<b>同一个</b>工厂把「组件数组」写成版本串再解析（{@code ~1.20} 的上界是 {@code 1.21}，
 *       {@code ^1} 的上界是 {@code 2}），语义与上游那个构造器一致（无预发布、无构建键）。
 *       <b>不通融的一格</b>：组件里有通配段（{@link SemanticVersion#COMPONENT_WILDCARD}）时，
 *       上游会算出一个 {@code Integer.MIN_VALUE+1} 的组件——那既不能写成版本串，也不是任何真实版本；
 *       我们抛 {@link UnsupportedOperationException} 并带缺口码，不返回一个编出来的上界。</li>
 * </ul>
 */
public enum VersionComparisonOperator {
    // order is important to match the longest substring (e.g. try >= before >)
    GREATER_EQUAL(">=", true, false) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) >= 0;
        }

        @Override
        public SemanticVersion minVersion(SemanticVersion version) {
            return version;
        }
    },
    LESS_EQUAL("<=", false, true) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) <= 0;
        }

        @Override
        public SemanticVersion maxVersion(SemanticVersion version) {
            return version;
        }
    },
    GREATER(">", false, false) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) > 0;
        }

        @Override
        public SemanticVersion minVersion(SemanticVersion version) {
            return version;
        }
    },
    LESS("<", false, false) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) < 0;
        }

        @Override
        public SemanticVersion maxVersion(SemanticVersion version) {
            return version;
        }
    },
    EQUAL("=", true, true) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) == 0;
        }

        @Override
        public SemanticVersion minVersion(SemanticVersion version) {
            return version;
        }

        @Override
        public SemanticVersion maxVersion(SemanticVersion version) {
            return version;
        }
    },
    SAME_TO_NEXT_MINOR("~", true, false) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) >= 0
                    && a.getVersionComponent(0) == b.getVersionComponent(0)
                    && a.getVersionComponent(1) == b.getVersionComponent(1);
        }

        @Override
        public SemanticVersion minVersion(SemanticVersion version) {
            return version;
        }

        @Override
        public SemanticVersion maxVersion(SemanticVersion version) {
            requireConcrete("~", version, 0, 1);
            return components("~" + version.getFriendlyString(),
                    version.getVersionComponent(0), version.getVersionComponent(1) + 1);
        }
    },
    SAME_TO_NEXT_MAJOR("^", true, false) {
        @Override
        public boolean test(SemanticVersion a, SemanticVersion b) {
            return a.compareTo((Version) b) >= 0
                    && a.getVersionComponent(0) == b.getVersionComponent(0);
        }

        @Override
        public SemanticVersion minVersion(SemanticVersion version) {
            return version;
        }

        @Override
        public SemanticVersion maxVersion(SemanticVersion version) {
            requireConcrete("^", version, 0);
            return components("^" + version.getFriendlyString(),
                    version.getVersionComponent(0) + 1);
        }
    };

    private final String serialized;
    private final boolean minInclusive;
    private final boolean maxInclusive;

    VersionComparisonOperator(String serialized, boolean minInclusive, boolean maxInclusive) {
        this.serialized = serialized;
        this.minInclusive = minInclusive;
        this.maxInclusive = maxInclusive;
    }

    public final String getSerialized() {
        return serialized;
    }

    public final boolean isMinInclusive() {
        return minInclusive;
    }

    public final boolean isMaxInclusive() {
        return maxInclusive;
    }

    public final boolean test(Version a, Version b) {
        if (a instanceof SemanticVersion && b instanceof SemanticVersion) {
            return test((SemanticVersion) a, (SemanticVersion) b);
        } else if (minInclusive || maxInclusive) {
            return a.getFriendlyString().equals(b.getFriendlyString());
        } else {
            return false;
        }
    }

    public abstract boolean test(SemanticVersion a, SemanticVersion b);

    public SemanticVersion minVersion(SemanticVersion version) {
        return null;
    }

    public SemanticVersion maxVersion(SemanticVersion version) {
        return null;
    }

    /**
     * 上界只能从「具体组件」算出来：通配段（{@link SemanticVersion#COMPONENT_WILDCARD}）没有「下一个」可言。
     *
     * <p>上游这一格会做 {@code Integer.MIN_VALUE + 1}，得到一个不是任何版本的组件；我们不重复那个算术，
     * 直接带缺口码拒绝——区间求值拿到一个编出来的上界，比拿不到更贵。
     */
    private static void requireConcrete(String operator, SemanticVersion version, int... positions) {
        for (int position : positions) {
            if (version.getVersionComponent(position) == SemanticVersion.COMPONENT_WILDCARD) {
                throw new UnsupportedOperationException(
                        dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                                + " VersionComparisonOperator#maxVersion 需要「带通配段的语义版本上界」这一能力，"
                                + "宿主没有：组件 " + position + " 是通配段（"
                                + SemanticVersion.COMPONENT_WILDCARD + "），没有「下一个」可加"
                                + "（operator=" + operator + " version=" + version.getFriendlyString() + "）。");
            }
        }
    }

    /**
     * 用「组件数组」造上界，走的是本仓库<b>唯一</b>的版本解析入口（{@link SemanticVersion#parse(String)}）。
     *
     * <p>为什么不是 {@code new SemanticVersionImpl(...)}：那是 {@code net/fabricmc/loader/impl/util/version}
     * 的类，属于上游 loader 内部实现，我们的垫片树里没有、也不该为了两个上界多造一个版本实现——
     * 两份版本比较迟早会分叉，那时「区间算得对不对」就没有唯一答案了。
     */
    private static SemanticVersion components(String operatorAndVersion, int... parts) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < parts.length; index++) {
            if (index > 0) {
                text.append('.');
            }
            text.append(parts[index]);
        }
        try {
            return SemanticVersion.parse(text.toString());
        } catch (VersionParsingException e) {
            throw new IllegalStateException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " VersionComparisonOperator#maxVersion 造出的上界版本串解析不了（operator+version="
                            + operatorAndVersion + "，造出的串=" + text + "）："
                            + e.getMessage(), e);
        }
    }
}
