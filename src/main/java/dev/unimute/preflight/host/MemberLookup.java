package dev.unimute.preflight.host;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * 成员名解析的**唯一入口**：先在本类查，查不到沿 superclass + superinterfaces 上溯，按「名字 + 描述符」精确匹配。
 *
 * <h2>为什么必须共用一个实现</h2>
 *
 * <p>同一个问题（「这个成员在这个 owner 上叫什么运行期名」）此前有两个入口：{@code HostMemberProjection.resolve}
 * 带上溯，{@code ModByteProjection.mapMethodName} 不带。于是同一条引用在两个入口得到不同答案——
 * 真机形态：Forge 制品的 `BuiltInRegistries.BLOCK.getTagNames()`（owner 静态类型是子接口
 * {@code DefaultedRegistry}，声明在父接口 {@code Registry}）经成员投影后**成员名留在 mojmap**，
 * 运行期 `NoSuchMethodError: 'java.util.stream.Stream net.minecraft.class_7922.getTagNames()'`。
 * 谁再复制一份上溯，下一次就会再分叉一次——所以这里只有一份。
 *
 * <h2>三条「查不到」必须分得开</h2>
 *
 * <ul>
 *   <li>{@link Result.Absent}：<b>上溯过</b>，沿途每一层的成员表里都没有这条（名字 + 描述符都对过）；</li>
 *   <li>{@link Result.NotWalked}：<b>没法上溯</b>（层级来源不可用 / 环 / 超界）。这一档不许当成 Absent——
 *       它只说明我们的视野不够，不说明成员不存在；</li>
 *   <li>{@link Result.Found}：命中，附「在哪一层找到的」，读日志的人能看出这次是直查还是上溯。</li>
 * </ul>
 *
 * <h2>边界</h2>
 *
 * <p>上溯有界（{@link #MAX_DEPTH}）且防环：父链互指这种畸形表会停下并报 {@link Result.Cycle}，
 * 不死循环、也不静默当成 Absent。
 */
public final class MemberLookup {

    /** 上溯层数上限：真实类层级远小于它；撞到上限说明表畸形，按「没上溯」报出去。 */
    public static final int MAX_DEPTH = 32;

    private MemberLookup() {}

    /** 层级来源：给一个类名，回它的直接父类型（superclass + superinterfaces）；**不可用**时返回 {@link Optional#empty()}。 */
    public interface Supertypes {

        /**
         * @return 父类型列表；{@code Optional.empty()} 表示「我们查不到层级」（索引没装、类不在索引里），
         *         与「它确实没有父类型」（空列表）是两件事，不许互相冒充
         */
        Optional<List<String>> of(String className);
    }

    /** 一次解析的结局。 */
    public sealed interface Result {

        /** 命中：{@code owner} 是真正声明它的那一层（直查时与请求的 owner 相同）。 */
        record Found(String name, String owner, List<String> trail) implements Result {}

        /** 上溯过，沿途都没有这一条。 */
        record Absent(List<String> trail, String detail) implements Result {}

        /** 没能上溯（层级不可用 / 撞上限 / 环）：**不许**当成「不存在」。 */
        record NotWalked(String reason, List<String> trail) implements Result {}
    }

    /**
     * 解析一个成员名。
     *
     * @param tables     名称对照表，按优先级排列（产品里是「投影表 → 拼写表」那一串）
     * @param kind       方法还是字段（同名的 {@code foo()V} 与 {@code foo:I} 不得混成一条）
     * @param owner      请求里的 owner（可能是子类型）
     * @param name       源命名空间里的成员名
     * @param descriptor 源命名空间里的描述符
     * @param supertypes 层级来源（见 {@link Supertypes}）
     */
    public static Result resolve(
            List<HostNameMappings> tables,
            HostNameMappings.MemberKind kind,
            String owner,
            String name,
            String descriptor,
            Supertypes supertypes) {
        return resolve(tables, kind, owner, name, descriptor, supertypes, java.util.function.UnaryOperator.identity());
    }

    /**
     * 同一个解析，但允许**请求的 owner 与表的键不在同一个命名空间**（真机常态：模组字节是 mojmap、
     * 索引层级是 intermediary）。换算只走调用方给的那一个函数，**本类不存第二份名字**。
     *
     * @param toTableNamespace 请求 owner → 表键命名空间（父类型由 {@code supertypes} 直接回成同一空间）
     */
    public static Result resolve(
            List<HostNameMappings> tables,
            HostNameMappings.MemberKind kind,
            String owner,
            String name,
            String descriptor,
            Supertypes supertypes,
            java.util.function.UnaryOperator<String> toTableNamespace) {
        List<String> trail = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        String tableOwner = toTableNamespace.apply(owner);
        if (tableOwner == null || tableOwner.isBlank()) {
            return new Result.NotWalked("owner 换算不到表键命名空间：" + owner, List.of());
        }
        List<String> pending = List.of(tableOwner);
        int depth = 0;
        while (!pending.isEmpty()) {
            List<String> next = new ArrayList<>();
            for (String current : pending) {
                if (!visited.add(current)) {
                    continue;
                }
                trail.add(current);
                for (HostNameMappings table : tables) {
                    Optional<String> mapped = table.mappedMember(current, name, descriptor, kind);
                    if (mapped.isPresent()) {
                        return new Result.Found(mapped.get(), current, List.copyOf(trail));
                    }
                }
                if (depth >= MAX_DEPTH) {
                    return new Result.NotWalked("上溯超过 " + MAX_DEPTH + " 层（层级畸形？）", List.copyOf(trail));
                }
                Optional<List<String>> parents = supertypes.of(current);
                if (parents.isEmpty()) {
                    return new Result.NotWalked("层级来源不可用：查不到 " + current + " 的父类型", List.copyOf(trail));
                }
                for (String parent : parents.get()) {
                    if (parent == null || parent.isBlank() || visited.contains(parent)) {
                        if (parent != null && !parent.isBlank()) {
                            // 环：接口互指这类畸形表。停下并报出来，不许再往下走。
                            return new Result.NotWalked("父链成环：" + trail + " → " + parent, List.copyOf(trail));
                        }
                        continue;
                    }
                    next.add(parent);
                }
            }
            pending = next;
            depth++;
        }
        return new Result.Absent(List.copyOf(trail),
                "上溯过 " + trail.size() + " 层（" + trail + "），沿途成员表里都没有 " + name + descriptor);
    }

    /** 从一个「类 → 直接父类型」的静态表建层级来源；表里查不到类时返回空（= 不可用，不是「没有父类型」）。 */
    public static Supertypes fromTable(Function<String, List<String>> parents) {
        return className -> Optional.ofNullable(parents.apply(className));
    }

    /** 恒定不可用（没装索引时用它，让结局老老实实是 {@link Result.NotWalked}）。 */
    public static Supertypes unavailable(String reason) {
        return className -> Optional.empty();
    }
}
