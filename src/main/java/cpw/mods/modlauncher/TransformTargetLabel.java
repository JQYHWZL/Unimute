package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的公开类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformTargetLabel（modlauncher 10.0.9）——一条"变换目标"的标签：
 * 类名、元素名、元素描述符、标签种类；嵌套枚举 {@code LabelType} 把标签映射到 ASM 节点类型。
 *
 * <p>本类<b>手写</b>：三个公开构造器都要从 {@code (类名, 元素名)} 推出 {@link LabelType}，而那个推断是上游
 * 用 {@code TYPE_LOOKUP} 表按 {@code java.lang.reflect.Type} 做的；生成器不还原构造实参，嵌套枚举的
 * {@code values()/valueOf()} 又被判成隐式成员。
 *
 * <p>已实现：无。
 * 未实现：三个公开构造器、两个取值器与 {@code LabelType} 的 {@code getTypeFor}/{@code getNodeType}/{@code getFromMap}
 * —— 全部抛 {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
 * 为什么连构造器也不写成"存三个字段"：上游的 {@code labelType} 由 {@code elementDescriptor} 的形态推出来，
 * 猜错会让 {@code TransformStore} 把变换器分到错的节点类型上，症状是"注入不生效"而不是异常。
 */
public final class TransformTargetLabel {

    public TransformTargetLabel(String className, String elementName) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel#<init>(Ljava/lang/String;Ljava/lang/String;)V");
    }

    public TransformTargetLabel(String className) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel#<init>(Ljava/lang/String;)V");
    }

    public TransformTargetLabel(String className, LabelType labelType) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel#<init>(Ljava/lang/String;Lcpw/mods/modlauncher/TransformTargetLabel$LabelType;)V");
    }

    public final String getElementName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel#getElementName()Ljava/lang/String;");
    }

    public final org.objectweb.asm.Type getElementDescriptor() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel#getElementDescriptor()Lorg/objectweb/asm/Type;");
    }

    /** 上游 {@code TransformTargetLabel$LabelType}：标签种类到 ASM 节点类型的映射。 */
    public enum LabelType {
        FIELD,
        METHOD,
        CLASS,
        PRE_CLASS;

        public static java.util.List<LabelType> getTypeFor(java.lang.reflect.Type type) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel.LabelType#getTypeFor(Ljava/lang/reflect/Type;)Ljava/util/List;");
        }

        public Class<?> getNodeType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel.LabelType#getNodeType()Ljava/lang/Class;");
        }

        public <V> TransformList<V> getFromMap(
                java.util.EnumMap<LabelType, TransformList<?>> map) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel.LabelType#getFromMap(Ljava/util/EnumMap;)Lcpw/mods/modlauncher/TransformList;");
        }

        public <T> java.util.function.Supplier<TransformList<T>> mapSupplier(
                java.util.EnumMap<LabelType, TransformList<?>> map) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformTargetLabel.LabelType#mapSupplier(Ljava/util/EnumMap;)Ljava/util/function/Supplier;");
        }
    }
}
