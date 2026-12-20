package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.INameHandler}：
 * 「把 AT 文件里的名字翻成运行期名字」的钩子。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本接口是**类型引用**（{@code AccessTransformerEngine#acceptNaming} 的参数）；逐条证据在
 * {@code handoffs/UNIM-279/gap-ledger.tsv} 的 forge 段。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M translateClassName(String)  M translateFieldName(String)  M translateMethodName(String)
 * </pre>
 *
 * <p><b>实现了</b>：三条声明（接口，无默认体）。<b>没实现</b>：无。
 */
public interface INameHandler {

    String translateClassName(String name);

    String translateFieldName(String name);

    String translateMethodName(String name);
}
