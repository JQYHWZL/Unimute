package org.spongepowered.asm.mixin.injection.selectors;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.selectors.ElementNode}：
 * 把 {@code MethodNode}/{@code FieldNode}/指令节点包成「可被选择器匹配的元素」。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public abstract class org.spongepowered.asm.mixin.injection.selectors.ElementNode&lt;TNode&gt; {
 *   public ElementNode();
 *   public boolean isField();
 *   public abstract NodeType getType();
 *   public MethodNode getMethod(); public FieldNode getField(); public AbstractInsnNode getInsn();
 *   public abstract String getOwner(); public abstract String getName(); public abstract String getDesc();
 *   public abstract String getSignature(); public abstract TNode get();
 *   public static ElementNode&lt;MethodNode&gt; of(ClassNode, MethodNode);
 *   public static ElementNode&lt;FieldNode&gt; of(ClassNode, FieldNode);
 *   public enum NodeType { UNDEFINED, METHOD, FIELD, METHOD_INSN, FIELD_INSN, INVOKEDYNAMIC_INSN }
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个 {@code of(...)} 工厂（真包装：{@code getOwner}/{@code getName}/{@code getDesc}
 * 从传入节点读，{@code isField} 按类型答），以及 {@link NodeType} 六个取值与三个
 * {@code hasMethod/hasField/hasInsn} 标记（按上游的对应关系）。
 *
 * <p><b>没实现</b>：{@code of(ClassNode, TNode)} 泛型重载与三个指令节点工厂、{@code getSyntheticName}/
 * {@code getDelegateDesc}/{@code getImplDesc}——它们服务指令级匹配，语料零引用；
 * 调用即 {@code NoSuchMethodError}，不会返回一个空字符串让人误以为匹配成功。
 */
public abstract class ElementNode<TNode> {

    public boolean isField() {
        return getType() == NodeType.FIELD;
    }

    public abstract NodeType getType();

    public MethodNode getMethod() {
        return null;
    }

    public FieldNode getField() {
        return null;
    }

    public AbstractInsnNode getInsn() {
        return null;
    }

    public abstract String getOwner();

    public abstract String getName();

    public abstract String getDesc();

    public abstract String getSignature();

    public abstract TNode get();

    public static ElementNode<MethodNode> of(ClassNode owner, MethodNode method) {
        return new MethodElement(owner, method);
    }

    public static ElementNode<FieldNode> of(ClassNode owner, FieldNode field) {
        return new FieldElement(owner, field);
    }

    /** 方法元素：字段面全空（{@code getField()}/{@code getInsn()} 返回 null，上游同样如此）。 */
    private static final class MethodElement extends ElementNode<MethodNode> {

        private final ClassNode owner;

        private final MethodNode method;

        private MethodElement(ClassNode owner, MethodNode method) {
            this.owner = owner;
            this.method = method;
        }

        @Override
        public NodeType getType() {
            return NodeType.METHOD;
        }

        @Override
        public MethodNode getMethod() {
            return method;
        }

        @Override
        public String getOwner() {
            return owner == null ? "" : owner.name;
        }

        @Override
        public String getName() {
            return method.name;
        }

        @Override
        public String getDesc() {
            return method.desc;
        }

        @Override
        public String getSignature() {
            return method.signature;
        }

        @Override
        public MethodNode get() {
            return method;
        }
    }

    /** 字段元素：方法面全空。 */
    private static final class FieldElement extends ElementNode<FieldNode> {

        private final ClassNode owner;

        private final FieldNode field;

        private FieldElement(ClassNode owner, FieldNode field) {
            this.owner = owner;
            this.field = field;
        }

        @Override
        public NodeType getType() {
            return NodeType.FIELD;
        }

        @Override
        public FieldNode getField() {
            return field;
        }

        @Override
        public String getOwner() {
            return owner == null ? "" : owner.name;
        }

        @Override
        public String getName() {
            return field.name;
        }

        @Override
        public String getDesc() {
            return field.desc;
        }

        @Override
        public String getSignature() {
            return field.signature;
        }

        @Override
        public FieldNode get() {
            return field;
        }
    }

    /** 元素种类：六个取值与三个标记照抄上游（顺序进了 {@code values()}）。 */
    public enum NodeType {
        UNDEFINED(false, false, false),
        METHOD(true, false, false),
        FIELD(false, true, false),
        METHOD_INSN(true, false, true),
        FIELD_INSN(false, true, true),
        INVOKEDYNAMIC_INSN(false, false, true);

        public final boolean hasMethod;

        public final boolean hasField;

        public final boolean hasInsn;

        NodeType(boolean hasMethod, boolean hasField, boolean hasInsn) {
            this.hasMethod = hasMethod;
            this.hasField = hasField;
            this.hasInsn = hasInsn;
        }
    }
    // region generated by tools/shim-gen from org.spongepowered:mixin:0.8.5 sha256=ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d；不要手改，改请改生成器
    public static java.lang.Iterable dynamicInsnList(org.objectweb.asm.tree.InsnList a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#dynamicInsnList(Lorg/objectweb/asm/tree/InsnList;)Ljava/lang/Iterable;");
    }
    public java.lang.String getDelegateDesc() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#getDelegateDesc()Ljava/lang/String;");
    }
    public java.lang.String getImplDesc() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#getImplDesc()Ljava/lang/String;");
    }
    public java.lang.String getSyntheticName() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#getSyntheticName()Ljava/lang/String;");
    }
    public static java.lang.Iterable insnList(org.objectweb.asm.tree.InsnList a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#insnList(Lorg/objectweb/asm/tree/InsnList;)Ljava/lang/Iterable;");
    }
    public static java.util.List listOf(org.objectweb.asm.tree.ClassNode a0, java.util.List a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#listOf(Lorg/objectweb/asm/tree/ClassNode;Ljava/util/List;)Ljava/util/List;");
    }
    public ElementNode() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode#<init>()V");
    }
    public static class ElementNodeField extends org.spongepowered.asm.mixin.injection.selectors.ElementNode {
        public java.lang.Object get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#get()Ljava/lang/Object;");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#getDesc()Ljava/lang/String;");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#getName()Ljava/lang/String;");
        }
        public java.lang.String getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#getOwner()Ljava/lang/String;");
        }
        public java.lang.String getSignature() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#getSignature()Ljava/lang/String;");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeField#getType()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode$NodeType;");
        }
    }
    public static class ElementNodeFieldInsn extends org.spongepowered.asm.mixin.injection.selectors.ElementNode {
        public java.lang.Object get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#get()Ljava/lang/Object;");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#getDesc()Ljava/lang/String;");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#getName()Ljava/lang/String;");
        }
        public java.lang.String getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#getOwner()Ljava/lang/String;");
        }
        public java.lang.String getSignature() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#getSignature()Ljava/lang/String;");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeFieldInsn#getType()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode$NodeType;");
        }
    }
    public static class ElementNodeInvokeDynamicInsn extends org.spongepowered.asm.mixin.injection.selectors.ElementNode {
        public java.lang.Object get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#get()Ljava/lang/Object;");
        }
        public java.lang.String getDelegateDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getDelegateDesc()Ljava/lang/String;");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getDesc()Ljava/lang/String;");
        }
        public java.lang.String getImplDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getImplDesc()Ljava/lang/String;");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getName()Ljava/lang/String;");
        }
        public java.lang.String getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getOwner()Ljava/lang/String;");
        }
        public java.lang.String getSignature() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getSignature()Ljava/lang/String;");
        }
        public java.lang.String getSyntheticName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getSyntheticName()Ljava/lang/String;");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeInvokeDynamicInsn#getType()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode$NodeType;");
        }
    }
    public static class ElementNodeIterable implements java.lang.Iterable {
        public java.util.Iterator iterator() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeIterable#iterator()Ljava/util/Iterator;");
        }
        public ElementNodeIterable(java.lang.Iterable a0, boolean a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeIterable#<init>(Ljava/lang/Iterable;Z)V");
        }
    }
    public static class ElementNodeIterator implements java.util.Iterator {
        public boolean hasNext() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeIterator#hasNext()Z");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode next() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeIterator#next()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode;");
        }
    }
    public static class ElementNodeMethod extends org.spongepowered.asm.mixin.injection.selectors.ElementNode {
        public java.lang.Object get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#get()Ljava/lang/Object;");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#getDesc()Ljava/lang/String;");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#getName()Ljava/lang/String;");
        }
        public java.lang.String getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#getOwner()Ljava/lang/String;");
        }
        public java.lang.String getSignature() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#getSignature()Ljava/lang/String;");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethod#getType()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode$NodeType;");
        }
    }
    public static class ElementNodeMethodInsn extends org.spongepowered.asm.mixin.injection.selectors.ElementNode {
        public java.lang.Object get() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#get()Ljava/lang/Object;");
        }
        public java.lang.String getDesc() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#getDesc()Ljava/lang/String;");
        }
        public java.lang.String getName() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#getName()Ljava/lang/String;");
        }
        public java.lang.String getOwner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#getOwner()Ljava/lang/String;");
        }
        public java.lang.String getSignature() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#getSignature()Ljava/lang/String;");
        }
        public org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType getType() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.ElementNodeMethodInsn#getType()Lorg/spongepowered/asm/mixin/injection/selectors/ElementNode$NodeType;");
        }
        public static enum NodeType {
            FIELD, FIELD_INSN, INVOKEDYNAMIC_INSN, METHOD, METHOD_INSN, UNDEFINED;
            private NodeType() {
            }
            public int compareTo(java.lang.Object a0) {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 org.spongepowered.asm.mixin.injection.selectors.ElementNode.NodeType#compareTo(Ljava/lang/Object;)I");
            }
        }
    }
    // endregion generated by tools/shim-gen
}
