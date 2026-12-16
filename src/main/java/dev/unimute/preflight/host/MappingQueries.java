package dev.unimute.preflight.host;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * 「按命名空间问名字」的唯一查询接口：**两个实现，两种格式，一个出口**。
 *
 * <h2>为什么是两个实现而不是一个泛化实现</h2>
 *
 * <p>tiny 与 ProGuard 描述的是同一类事实（两个命名空间的名字对照），但**载体不同**：tiny 是行式表、
 * 带表头与描述符列；ProGuard 是派生的类块 + 成员行。把两者塞进一个「通用表」抽象里，就得假装它们的
 * 覆盖与描述符语义一样——而 {@code docs/} 里记过：**不许用一个接口假装两种格式一样**。
 * 所以这里定的是**查询语义**（四个问题），不是**存储语义**；每个后端自己回答，谁都不假装另一种。
 *
 * <h2>为什么这里的类型借用了 {@code MappingLibrary} 的嵌套记录</h2>
 *
 * <p>{@code MemberFact} / {@code Coverage} 已经是对外公开的事实类型（{@code MappingLookupMain} 与既有用例都用
 * {@code MappingLibrary.MemberFact}），把它们挪到接口里会改动一批已冻结的引用而不带来语义收益。
 * 所以接口只借用类型、不发明新形状——**同一份事实只有一个定义**。
 */
public interface MappingQueries {

    /** 后端标识：{@code tiny-v2} / {@code proguard}。日志与报表按它区分「这条答案来自哪种格式」。 */
    String backend();

    /** 这个后端认得哪些命名空间（顺序即载体里的列序/方向），查询前先问它，不许猜。 */
    List<String> namespaces();

    /** 某个类在某个命名空间里的写法；表里没有就是空。 */
    Optional<String> classIn(String namespace, String className);

    /** 类名从一个命名空间投到另一个；表里没有这个类就是空。 */
    Optional<String> project(String from, String to, String className);

    /** 某个类在某个命名空间里登记过的成员（名字 + 描述符 + 种类）。 */
    List<MappingLibrary.MemberFact> members(String namespace, String className);

    /** 这个前缀在不在覆盖范围里（带证据，见 {@link MappingLibrary.Coverage}）。 */
    MappingLibrary.Coverage coverage(String namespace, String prefix);

    /**
     * 覆盖判定的公共算法：按**包根**（两段为限）量，两态 + 两侧计数。
     *
     * <p>两个后端共用它，因为「哪些前缀算看过」是查询语义而不是载体语义；各写一份就会在
     * {@code UNCOVERED} 的边界上分叉。
     */
    static MappingLibrary.Coverage coverageOf(
            String namespace,
            String prefix,
            String rootNamespace,
            List<String> classesInNamespace,
            List<String> pairSourceClasses) {
        List<String> roots = new ArrayList<>(new TreeSet<>(
                classesInNamespace.stream().map(MappingQueries::root).toList()));
        String wanted = prefix.endsWith("/") ? prefix : prefix + "/";
        Optional<String> matched = roots.stream()
                .filter(root -> root.isEmpty() || wanted.startsWith(root) || root.startsWith(wanted))
                .findFirst();
        if (matched.isEmpty()) {
            return new MappingLibrary.Coverage(namespace, prefix, "", MappingLibrary.Area.UNCOVERED,
                    java.util.Map.of(), 0);
        }
        String root = matched.get();
        java.util.Map<String, Integer> bySide = new java.util.LinkedHashMap<>();
        int under = 0;
        for (String name : classesInNamespace) {
            if (root.isEmpty() || name.startsWith(root)) {
                under++;
            }
        }
        bySide.put(namespace, under);
        int paired = 0;
        for (String name : pairSourceClasses) {
            if (root.isEmpty() || name.startsWith(root)) {
                paired++;
            }
        }
        return new MappingLibrary.Coverage(namespace, prefix, root, MappingLibrary.Area.COVERED, bySide, paired);
    }

    /** 包根：两段为限（够把 {@code net/minecraft/} 与 {@code net/fabricmc/} 分开），无包名记空串。 */
    static String root(String internalName) {
        String[] parts = internalName.split("/");
        if (parts.length <= 1) {
            return "";
        }
        return parts.length == 2 ? parts[0] + "/" : parts[0] + "/" + parts[1] + "/";
    }

    /** 两个实现共用的排序辅助：成员按名字、再按描述符（结果与线程调度无关）。 */
    static List<MappingLibrary.MemberFact> sorted(java.util.Collection<MappingLibrary.MemberFact> facts) {
        return facts.stream()
                .sorted(java.util.Comparator.comparing(MappingLibrary.MemberFact::name)
                        .thenComparing(MappingLibrary.MemberFact::descriptor))
                .toList();
    }

    /** 去重辅助（{@code pair()} 那类接口会把同一行喂两遍）。 */
    static <T> List<T> distinct(java.util.Collection<T> values) {
        return List.copyOf(new LinkedHashSet<>(values));
    }

    /** 成员种类：描述符带括号是方法，否则字段——tiny 的 m/f 行本来就按这个分。 */
    static HostNameMappings.MemberKind kindOf(String descriptor) {
        return descriptor.startsWith("(") ? HostNameMappings.MemberKind.METHOD : HostNameMappings.MemberKind.FIELD;
    }

    /** 读一份由调用方交进来的表的失败：**带码**，不回落成「没有映射」。 */
    final class Unreadable extends IOException {

        private final String code;

        public Unreadable(String code, String detail, Throwable cause) {
            super(code + ": " + detail, cause);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    /** 便捷：这个后端认不认这个命名空间；不认就抛（不许静默给空）。 */
    default void requireNamespace(String namespace) {
        if (!namespaces().contains(namespace)) {
            throw new IllegalArgumentException("NAMESPACE_UNKNOWN: 这个后端只有 " + namespaces()
                    + "，没有 " + namespace + "（后端 " + backend() + "）");
        }
    }

    /** 后端实现自检用：类名集合（两个后端各自给一份「我认得哪些类」）。 */
    Set<String> classNames(String namespace);

    /** 从路径开一个后端；异常统一带码。 */
    static MappingQueries open(Path file, String targetNamespace) throws IOException {
        return ProguardMappings.open(file, targetNamespace);
    }
}
