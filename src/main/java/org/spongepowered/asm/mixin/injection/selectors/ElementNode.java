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
}
