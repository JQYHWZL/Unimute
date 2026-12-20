package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.TargetType}：AT 行的目标种类。
 *
 * <h2>对齐情况（{@code libs/shim-upstream-surface-fe28d5b9.tsv.gz} 的 MEMBER 行）</h2>
 *
 * <pre>
 * CLASS  net/minecraftforge/accesstransformer/TargetType
 *   F CLASS  F FIELD  F METHOD  M values()  M valueOf(String)
 * </pre>
 *
 * <p><b>实现了</b>：全部三个取值与枚举自带方法。顺序照抄上游（`CLASS` → `FIELD` → `METHOD`）：
 * 换序会让 {@code values()} 与 {@code ordinal()} 变化，而 AT 行按序号比较的地方会静默错位。
 *
 * <p><b>没实现</b>：无。
 */
public enum TargetType {

    CLASS,

    FIELD,

    METHOD
}
