package org.spongepowered.asm.mixin.injection.code;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.code.MethodSlice} 的**类型身份**：
 * 一段 {@code @Slice}（{@code from}/{@code to} 两个注入点圈出来的指令区间）。
 *
 * <h2>为什么只给类型</h2>
 *
 * <p>它是 {@link ISliceContext#getSlice(String)} 的返回类型——模组拿到 {@code ISliceContext} 之后要
 * 接着调用它，描述符里写的就是这个名字。没有这个类型，上一步的强转就没有下一步可用。
 *
 * <p>上游这个类的实质工作是「在 {@code MethodNode} 上按 {@code from}/{@code to} 找边界并截出
 * {@link InsnListReadOnly}」；那件事在我们的注入引擎（{@code dev.unimute.inject/**}）里有一份用 IR
 * 做的实现，垫片里再造一份会静默分叉。所以 {@link #getSlice(MethodNode)} 与两个 {@code parse}
 * 带码抛，而不是编一个空区间——空区间会让模组以为「切片里没有指令」，那是假事实。
 *
 * <p>本类没有可达实例（构造器私有、{@code parse} 抛），实例方法在运行期不可达；它们仍然声明，
 * 是因为模组字节码里的描述符要能解析。
 */
public final class MethodSlice {

    private final String id;

    private MethodSlice(String id) {
        this.id = id;
    }

    /** 上游原样：这一段的名字（{@code @Slice(id=…)} 那一份）。 */
    public String getId() {
        return this.id;
    }

    /** 上游原样：截出这一段指令。未实现，见类注释。 */
    public InsnListReadOnly getSlice(MethodNode into) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " unimute 垫片未实现 MethodSlice#getSlice(MethodNode)：切片边界解析在注入引擎（dev.unimute.inject/**），"
                + "垫片不造第二份；返回空区间会让模组把「我们没算」读成「这一段没有指令」");
    }

    /** 上游原样：从 {@code @Slice} 注解解析出一段。未实现，见类注释。 */
    public static MethodSlice parse(ISliceContext owner, Slice slice) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " unimute 垫片未实现 MethodSlice.parse(ISliceContext, Slice)：见类注释");
    }

    /** 上游原样：从注解节点解析出一段（{@code @Slice}/{@code @Slices} 那一支）。未实现，见类注释。 */
    public static MethodSlice parse(ISliceContext owner, AnnotationNode node) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " unimute 垫片未实现 MethodSlice.parse(ISliceContext, AnnotationNode)：见类注释");
    }

    @Override
    public String toString() {
        return "MethodSlice{id=" + this.id + "}";
    }
    public static class InsnListSlice extends org.spongepowered.asm.mixin.injection.code.InsnListReadOnly {

        InsnListSlice(org.objectweb.asm.tree.InsnList a0, int a1, int a2) {
            super((org.objectweb.asm.tree.InsnList) null);
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=<init>(Lorg/objectweb/asm/tree/InsnList;II)V capability=needs_human");
        }

        public java.util.ListIterator iterator() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=iterator()Ljava/util/ListIterator; capability=generable_with_stub");
        }

        public java.util.ListIterator iterator(int a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=iterator(I)Ljava/util/ListIterator; capability=generable_with_stub");
        }

        public org.objectweb.asm.tree.AbstractInsnNode[] toArray() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=toArray()[Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
        }

        public int size() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=size()I capability=generable_with_stub");
        }

        public org.objectweb.asm.tree.AbstractInsnNode getFirst() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=getFirst()Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
        }

        public org.objectweb.asm.tree.AbstractInsnNode getLast() {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=getLast()Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
        }

        public org.objectweb.asm.tree.AbstractInsnNode get(int a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=get(I)Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
        }

        public boolean contains(org.objectweb.asm.tree.AbstractInsnNode a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=contains(Lorg/objectweb/asm/tree/AbstractInsnNode;)Z capability=generable_with_stub");
        }

        public int indexOf(org.objectweb.asm.tree.AbstractInsnNode a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=indexOf(Lorg/objectweb/asm/tree/AbstractInsnNode;)I capability=generable_with_stub");
        }

        public int realIndexOf(org.objectweb.asm.tree.AbstractInsnNode a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice member=realIndexOf(Lorg/objectweb/asm/tree/AbstractInsnNode;)I capability=generable_with_stub");
        }
            public static class SliceIterator implements java.util.ListIterator<org.objectweb.asm.tree.AbstractInsnNode> {

            SliceIterator(java.util.ListIterator a0, int a1, int a2, int a3) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=<init>(Ljava/util/ListIterator;III)V capability=needs_human");
            }

            public boolean hasNext() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=hasNext()Z capability=generable_with_stub");
            }

            public org.objectweb.asm.tree.AbstractInsnNode next() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=next()Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
            }

            public boolean hasPrevious() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=hasPrevious()Z capability=generable_with_stub");
            }

            public org.objectweb.asm.tree.AbstractInsnNode previous() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=previous()Lorg/objectweb/asm/tree/AbstractInsnNode; capability=generable_with_stub");
            }

            public int nextIndex() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=nextIndex()I capability=generable_with_stub");
            }

            public int previousIndex() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=previousIndex()I capability=generable_with_stub");
            }

            public void remove() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=remove()V capability=generable_with_stub");
            }

            public void set(org.objectweb.asm.tree.AbstractInsnNode a0) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=set(Lorg/objectweb/asm/tree/AbstractInsnNode;)V capability=generable_with_stub");
            }

            public void add(org.objectweb.asm.tree.AbstractInsnNode a0) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.code.MethodSlice$InsnListSlice$SliceIterator member=add(Lorg/objectweb/asm/tree/AbstractInsnNode;)V capability=generable_with_stub");
            }
        }
}
}
