package cpw.mods.modlauncher.api;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）的公开枚举。
 *
 * <p>upstream: cpw.mods.modlauncher.api.TransformerVoteResult（modlauncher 10.0.9）——四个常量
 * {@code YES} / {@code DEFER} / {@code NO} / {@code REJECT}，无构造实参。
 *
 * <p>本类<b>手写</b>：生成器把枚举的 {@code values()}/{@code valueOf()} 判成"编译器隐式成员"不声明，
 * 于是整个枚举类型缺失，而 {@code ITransformer#castVote} 的返回类型就是它——缺了整包编不过。
 *
 * <p>已实现：全部（就是一个声明，没有方法体可写；{@code values()}/{@code valueOf()} 由 javac 生成，与上游一致）。
 */
public enum TransformerVoteResult {
    YES,
    DEFER,
    NO,
    REJECT
}
