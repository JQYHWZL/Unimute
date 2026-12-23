package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的公开类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformList&lt;T&gt;（modlauncher 10.0.9）——按
 * {@link TransformTargetLabel} 分组的变换器列表，分组表是 {@code Map<TransformTargetLabel, List<ITransformer<T>>>}。
 *
 * <p>本类<b>手写</b>：生成器把包内可见的 {@code addTransformer}/{@code getTransformersForLabel} 判成不可声明，
 * 而 {@code TransformTargetLabel$LabelType#getFromMap} 与 {@code TransformStore} 的签名都带着本类型。
 *
 * <p>已实现：分组表本身——{@code addTransformer} 追加、{@code getTransformersForLabel} 取（无则空表），
 * 语义与上游一致（上游就是 {@code computeIfAbsent(...).add(...)} 与 {@code getOrDefault(..., List.of())}）。
 * 未实现：无。
 */
public class TransformList<T> {

    private final java.util.Map<TransformTargetLabel, java.util.List<cpw.mods.modlauncher.api.ITransformer<T>>> transformers =
            new java.util.LinkedHashMap<>();
    private final Class<T> nodeType;

    TransformList(Class<T> nodeType) {
        this.nodeType = nodeType;
    }

    void addTransformer(TransformTargetLabel label, cpw.mods.modlauncher.api.ITransformer<T> transformer) {
        transformers.computeIfAbsent(label, ignored -> new java.util.ArrayList<>()).add(transformer);
    }

    java.util.List<cpw.mods.modlauncher.api.ITransformer<T>> getTransformersForLabel(TransformTargetLabel label) {
        java.util.List<cpw.mods.modlauncher.api.ITransformer<T>> found = transformers.get(label);
        return found == null ? java.util.List.of() : java.util.List.copyOf(found);
    }
}
