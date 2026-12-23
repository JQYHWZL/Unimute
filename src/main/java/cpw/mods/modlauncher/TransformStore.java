package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的公开类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformStore（modlauncher 10.0.9）——按 {@code LabelType} 分组的四张
 * {@link TransformList}，加一张"哪些类需要变换"的名字表；公开面只有构造器。
 *
 * <p>本类<b>手写</b>：构造器要建四张 {@link TransformList} 与一个并发名字表，生成器写的是"构造后立刻抛"；
 * 而 {@code TransformerClassWriter}、{@code TransformingClassLoader} 的签名都带着本类型。
 *
 * <p>已实现：{@code TransformStore()} —— 建空表（上游构造器只做这件事，语义一致）。
 * 未实现：{@code addTransformer}/{@code getTransformersFor}/{@code needsTransforming} —— 抛
 * {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）：它们要按上游的
 * 标签推断与"类在不在变换集里"的判定工作，而我们没有 modlauncher 的登记流程。
 */
public class TransformStore {

    private final java.util.Set<String> classNeedsTransforming = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.EnumMap<TransformTargetLabel.LabelType, TransformList<?>> transformers =
            new java.util.EnumMap<>(TransformTargetLabel.LabelType.class);

    public TransformStore() {
    }

    java.util.List<cpw.mods.modlauncher.api.ITransformer<org.objectweb.asm.tree.FieldNode>> getTransformersFor(
            String className, org.objectweb.asm.tree.FieldNode fieldNode) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformStore#getTransformersFor(Ljava/lang/String;Lorg/objectweb/asm/tree/FieldNode;)Ljava/util/List;");
    }

    java.util.List<cpw.mods.modlauncher.api.ITransformer<org.objectweb.asm.tree.MethodNode>> getTransformersFor(
            String className, org.objectweb.asm.tree.MethodNode methodNode) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformStore#getTransformersFor(Ljava/lang/String;Lorg/objectweb/asm/tree/MethodNode;)Ljava/util/List;");
    }

    java.util.List<cpw.mods.modlauncher.api.ITransformer<org.objectweb.asm.tree.ClassNode>> getTransformersFor(
            String className, TransformTargetLabel.LabelType labelType) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformStore#getTransformersFor(Ljava/lang/String;Lcpw/mods/modlauncher/TransformTargetLabel$LabelType;)Ljava/util/List;");
    }

    <T> void addTransformer(TransformTargetLabel label, cpw.mods.modlauncher.api.ITransformer<T> transformer,
            cpw.mods.modlauncher.api.ITransformationService service) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformStore#addTransformer(Lcpw/mods/modlauncher/TransformTargetLabel;Lcpw/mods/modlauncher/api/ITransformer;Lcpw/mods/modlauncher/api/ITransformationService;)V");
    }

    boolean needsTransforming(String className) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformStore#needsTransforming(Ljava/lang/String;)Z"
                + "：登记流程不做，答 false 等于替调用方断言「这个类不需要变换」");
    }
}
