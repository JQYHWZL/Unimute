package dev.unimute.depend;

import dev.unimute.ir.UmIr;
import java.util.Comparator;
import java.util.Objects;

/**
 * 与来源加载器无关的依赖声明：被依赖方标识 + 依赖性质 + 版本范围原串 + 溯源。
 *
 * <p>v1 只做无损搬运：{@code versionRange} 逐字符保留来源字符串，不做区间求解、合并或替代；
 * 来源未给出版本范围时为 {@code null}（UMIR schema 允许可空，且“没给”本身就是可审计的事实）。
 *
 * <p>排序键固定为 {@code modId → kind}，与遍历顺序无关（CLS-008）。
 *
 * <p>{@code declaredBy} 是「这条依赖是谁声明的」：Forge / NeoForge 的 {@code [[dependencies.<modid>]]}
 * 表头写着归属模组，一个 jar 声明多个模组时它是把依赖分回各模组的唯一依据；Fabric 的
 * {@code fabric.mod.json} 依赖段属于整份描述符，格式本身不携带归属，因此为 {@code null}。
 */
public record DependencyDeclaration(
        String modId,
        UmIr.DependencyKind kind,
        String versionRange,
        UmIr.Origin origin,
        String declaredBy,
        String ordering) {

    /**
     * 上游 {@code [[dependencies.x]].ordering} 的三态：{@code BEFORE} / {@code AFTER} / 「没有约束」。
     *
     * <p>{@code NONE}、{@code BY_DEPENDENCY_ORDERING} 与缺省一律折成「没有约束」：前两者在 Forge 1.20.1 的
     * {@code ModSorter} 上分别等价于「不加边」与「按依赖序」——后者已经被 {@code REQUIRED} 边覆盖，
     * 再算一次就是把同一件事记两遍。
     */
    public enum Ordering {
        NONE,
        BEFORE,
        AFTER;

        /** 读取端：把描述符原文折成三态；认不出的取值由调用方判为块结构违规，不在这里猜。 */
        public static Ordering of(String raw) {
            if (raw == null || raw.isBlank()) {
                return NONE;
            }
            return switch (raw.trim()) {
                case "BEFORE" -> BEFORE;
                case "AFTER" -> AFTER;
                default -> NONE;
            };
        }
    }

    /** UMIR 规定的依赖排序键：先 modId，再 kind。 */
    public static final Comparator<DependencyDeclaration> ORDER =
            Comparator.comparing(DependencyDeclaration::modId).thenComparing(declaration -> declaration.kind().name());

    public DependencyDeclaration {
        if (modId == null || modId.isBlank()) {
            throw new IllegalArgumentException("dependency.modId 不得为空");
        }
        Objects.requireNonNull(kind, "dependency.kind 不得为空");
        Objects.requireNonNull(origin, "dependency.origin 不得为空（CLS-007：派生元素必须可溯源）");
    }

    /** 归属未知（描述符不携带归属）的声明的便捷构造。 */
    public DependencyDeclaration(
            String modId, UmIr.DependencyKind kind, String versionRange, UmIr.Origin origin) {
        this(modId, kind, versionRange, origin, null, null);
    }

    /** 不带 {@code ordering} 的构造：与「声明里没有顺序约束」同义。 */
    public DependencyDeclaration(
            String modId, UmIr.DependencyKind kind, String versionRange, UmIr.Origin origin, String declaredBy) {
        this(modId, kind, versionRange, origin, declaredBy, null);
    }

    /** 这条依赖声明的顺序约束（已折成三态）。 */
    public Ordering orderingValue() {
        return Ordering.of(ordering);
    }

    /** 转成 UMIR 的依赖条目；版本范围与顺序约束原样搬运，包括 {@code null}。 */
    public UmIr.Dependency toIrDependency() {
        return new UmIr.Dependency(modId, kind, versionRange, origin, ordering);
    }
}
