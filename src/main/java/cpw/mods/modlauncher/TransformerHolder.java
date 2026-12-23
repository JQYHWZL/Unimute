package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的公开类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformerHolder&lt;T&gt;（modlauncher 10.0.9）——把一个变换器与它的
 * 归属服务绑在一起（上游就是为了在审计里追"这条变换属于谁"，才包了这一层）。
 *
 * <p>本类<b>手写</b>：{@code castVote} 的返回类型 {@code TransformerVoteResult} 当时不存在，
 * 生成器把整类判成不可生成。
 *
 * <p>已实现：全部五个成员——{@code transform}/{@code castVote}/{@code targets}/{@code labels} 都是对
 * 被包裹变换器的直接委派，{@code owner()} 返回构造时给的服务。上游就是这么写的（字节码是
 * {@code aload_0; getfield wrapped; invokeinterface ...}）。
 * 未实现：无。
 */
public class TransformerHolder<T> implements cpw.mods.modlauncher.api.ITransformer<T> {

    private final cpw.mods.modlauncher.api.ITransformer<T> wrapped;
    private final cpw.mods.modlauncher.api.ITransformationService owner;

    public TransformerHolder(cpw.mods.modlauncher.api.ITransformer<T> wrapped,
            cpw.mods.modlauncher.api.ITransformationService owner) {
        this.wrapped = wrapped;
        this.owner = owner;
    }

    @Override
    public T transform(T node, cpw.mods.modlauncher.api.ITransformerVotingContext context) {
        return wrapped.transform(node, context);
    }

    @Override
    public cpw.mods.modlauncher.api.TransformerVoteResult castVote(
            cpw.mods.modlauncher.api.ITransformerVotingContext context) {
        return wrapped.castVote(context);
    }

    @Override
    public java.util.Set<cpw.mods.modlauncher.api.ITransformer.Target> targets() {
        return wrapped.targets();
    }

    @Override
    public String[] labels() {
        return wrapped.labels();
    }

    public cpw.mods.modlauncher.api.ITransformationService owner() {
        return owner;
    }
}
