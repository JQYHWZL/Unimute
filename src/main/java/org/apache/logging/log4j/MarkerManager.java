package org.apache.logging.log4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Marker 管理器（上游 log4j2 2.19.0 的公开面：{@code clear} / {@code exists} /
 * {@code getMarker(String)} / {@code getMarker(String, String)} / {@code getMarker(String, Marker)}）。
 *
 * <p><b>是谁被引用</b>：那一轮成员需求普查里带 Marker 的那一行原样是
 * {@code org/apache/logging/log4j/MarkerManager  getMarker  (Ljava/lang/String;)Lorg/apache/logging/log4j/Marker;}
 * ，两件制品引用（journeymap、touhoulittlemaid）。
 *
 * <p><b>语义</b>：同名恒等（模组之间 {@code ==} 比较与 Map 键都成立）；marker 的 parent 层次、
 * {@code isInstanceOf}、{@code remove} 按上游实现，不再「按名字相等判定」了事——上游「子 marker 也是
 * 父 marker 的实例」这条模组会拿它分支，折成「只有同名才是实例」就是假语义。
 *
 * <p>与上游的差别只有一处且写在这里：我们没有 log4j 的过滤器（{@code Filter}）体系，
 * 因此 {@code Marker} 上的过滤器相关成员上游本来也没有，不存在缺口。
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
public final class MarkerManager {

    private static final Map<String, Marker> MARKERS = new ConcurrentHashMap<>();

    /** 没有父 marker 时的共享空数组：{@code getParents()} 要返回副本，不能把 null 交出去。 */
    private static final Marker[] NO_PARENTS = new Marker[0];

    private MarkerManager() {
    }

    /** 清空注册表（上游语义：测试与热重载用）。 */
    public static void clear() {
        MARKERS.clear();
    }

    /** 这个名字的 marker 在不在注册表里（上游语义：不创建）。 */
    public static boolean exists(String name) {
        return name != null && MARKERS.containsKey(name);
    }

    /**
     * 按名字取 marker：同名恒等（模组拿它做 {@code ==} 或 Map 键都成立）。
     *
     * @param name marker 名（上游要求非空）
     */
    public static Marker getMarker(String name) {
        Objects.requireNonNull(name, "name");
        return MARKERS.computeIfAbsent(name, SimpleMarker::new);
    }

    /** 取 marker 并给它一个按名字取的父 marker（上游语义：先取父、再挂上）。 */
    public static Marker getMarker(String name, String parent) {
        return getMarker(name, getMarker(parent));
    }

    /** 取 marker 并给它一个父 marker（上游语义：重复挂同一个父只保留一次）。 */
    public static Marker getMarker(String name, Marker parent) {
        return getMarker(name).addParents(parent);
    }

    /** 带父链的 marker：语义按上游，见 {@link Marker}。 */
    private static final class SimpleMarker implements Marker {

        private final String name;

        private volatile Marker[] parents = NO_PARENTS;

        private SimpleMarker(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Marker[] getParents() {
            return parents.clone();
        }

        @Override
        public boolean hasParents() {
            return parents.length > 0;
        }

        @Override
        public Marker setParents(Marker... markers) {
            if (markers == null || markers.length == 0) {
                parents = NO_PARENTS;
                return this;
            }
            parents = copyOf(markers);
            return this;
        }

        @Override
        public Marker addParents(Marker... markers) {
            if (markers == null || markers.length == 0) {
                return this;
            }
            List<Marker> merged = new ArrayList<>(List.of(parents));
            for (Marker marker : markers) {
                Objects.requireNonNull(marker, "parent marker");
                if (!merged.contains(marker)) {
                    merged.add(marker);
                }
            }
            parents = merged.toArray(NO_PARENTS);
            return this;
        }

        @Override
        public boolean remove(Marker marker) {
            // null 是「没给要摘哪一个」：用 Optional 表达缺席，而不是一个早退分支
            // （上游对 null 恒返回 false，不是「我们少了一种输入」）。
            return Optional.ofNullable(marker)
                    .map(target -> {
                        List<Marker> kept = new ArrayList<>(List.of(parents));
                        boolean removed = kept.remove(target);
                        parents = kept.toArray(NO_PARENTS);
                        // 上游语义：父链的父链上挂着同一个 marker 时也一并摘掉，否则 isInstanceOf 会继续命中。
                        boolean removedFromAncestors = false;
                        for (Marker parent : parents) {
                            removedFromAncestors |= parent.remove(target);
                        }
                        return removed || removedFromAncestors;
                    })
                    .orElse(false);
        }

        @Override
        public boolean isInstanceOf(Marker marker) {
            return Optional.ofNullable(marker)
                    .map(candidate -> this == candidate
                            || java.util.Arrays.stream(parents).anyMatch(parent -> parent.isInstanceOf(candidate)))
                    .orElse(false);
        }

        @Override
        public boolean isInstanceOf(String other) {
            return Optional.ofNullable(other)
                    .map(candidate -> candidate.equals(name)
                            || java.util.Arrays.stream(parents).anyMatch(parent -> parent.isInstanceOf(candidate)))
                    .orElse(false);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Marker marker && name.equals(marker.getName());
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }

        @Override
        public String toString() {
            return name;
        }

        /** 上游 {@code setParents} 的入参校验：null 元素直接拒，不留到 {@code isInstanceOf} 里炸。 */
        private static Marker[] copyOf(Marker[] markers) {
            Marker[] copy = markers.clone();
            for (Marker marker : copy) {
                Objects.requireNonNull(marker, "parent marker");
            }
            return copy;
        }
    }
}
