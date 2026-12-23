package cpw.mods.modlauncher.api;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）的公开接口。
 *
 * <p>upstream: cpw.mods.modlauncher.api.ITransformer&lt;T&gt;（modlauncher 10.0.9）——泛型参数就是被变换的节点类型
 * （{@code ClassNode} / {@code MethodNode} / {@code FieldNode}）；{@code DEFAULT_LABEL} 的静态初值是
 * {@code new String[]{"default"}}（上游 {@code <clinit>} 原文）。
 *
 * <p>本类<b>手写</b>：生成器漏掉了 {@code castVote}（返回类型 {@code TransformerVoteResult} 当时缺失）、
 * 泛型形参与 {@code DEFAULT_LABEL} 字段。
 *
 * <p>已实现：{@code DEFAULT_LABEL}、{@code labels()} 的默认体（返回 {@code DEFAULT_LABEL}，与上游一致）、
 * {@link Target} 的四个静态工厂与四个取值器、{@link TargetType} 四个常量。
 * 未实现：无（{@code transform}/{@code castVote}/{@code targets} 是抽象成员，由模组的实现类提供）。
 */
public interface ITransformer<T> {

    String[] DEFAULT_LABEL = {"default"};

    default String[] labels() {
        return DEFAULT_LABEL;
    }

    java.util.Set<Target> targets();

    T transform(T a0, ITransformerVotingContext a1);

    TransformerVoteResult castVote(ITransformerVotingContext a0);

    /** 上游 {@code TargetType}：{@code Target} 指向的元素种类。 */
    enum TargetType {
        CLASS,
        METHOD,
        FIELD,
        PRE_CLASS
    }

    /** 上游 {@code ITransformer$Target}：一条"我要改这个类的这个元素"的声明。 */
    final class Target {
        private final String className;
        private final String elementName;
        private final String elementDescriptor;
        private final TargetType targetType;

        Target(String className, String elementName, String elementDescriptor, TargetType targetType) {
            this.className = className;
            this.elementName = elementName;
            this.elementDescriptor = elementDescriptor;
            this.targetType = targetType;
        }

        public static Target targetClass(String className) {
            return new Target(className, null, null, TargetType.CLASS);
        }

        public static Target targetPreClass(String className) {
            return new Target(className, null, null, TargetType.PRE_CLASS);
        }

        public static Target targetMethod(String className, String methodName, String methodDescriptor) {
            return new Target(className, methodName, methodDescriptor, TargetType.METHOD);
        }

        public static Target targetField(String className, String fieldName) {
            return new Target(className, fieldName, null, TargetType.FIELD);
        }

        public String getClassName() {
            return className;
        }

        public String getElementName() {
            return elementName;
        }

        public String getElementDescriptor() {
            return elementDescriptor;
        }

        public TargetType getTargetType() {
            return targetType;
        }
    }
}
