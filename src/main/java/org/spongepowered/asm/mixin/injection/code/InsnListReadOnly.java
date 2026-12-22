package org.spongepowered.asm.mixin.injection.code;

import java.util.ListIterator;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;

/**
 * 机械移植自 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.code.InsnListReadOnly}：
 * 一条**只读**的指令表（{@code MethodSlice#getSlice} 的返回类型）。
 *
 * <p>上游的做法是「继承 {@link InsnList}，读方法转发、写方法抛」——模组拿到的对象
 * 既是 {@code InsnList}（描述符能对上），又改不动注入点那一段指令（改动了上游会静默吞掉，
 * 因为写的是副本）。这里逐条照抄那个形状：读转发，写一律抛 {@code UnsupportedOperationException}。
 *
 * <p>没有未实现成员：转发与拒绝就是它的全部语义。
 */
public class InsnListReadOnly extends InsnList {

    private final InsnList delegate;

    public InsnListReadOnly(InsnList delegate) {
        this.delegate = delegate;
    }

    /** 上游原样：交还底层表（或丢弃），避免只读视图把底层表一直挂着。 */
    InsnList dispose() {
        return this.delegate;
    }

    // ---- 写：一律拒绝（上游同形） ----

    @Override
    public final void set(AbstractInsnNode location, AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void add(AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void add(InsnList insns) {
        throw readOnly();
    }

    @Override
    public final void insert(AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void insert(InsnList insns) {
        throw readOnly();
    }

    @Override
    public final void insert(AbstractInsnNode location, AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void insert(AbstractInsnNode location, InsnList insns) {
        throw readOnly();
    }

    @Override
    public final void insertBefore(AbstractInsnNode location, AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void insertBefore(AbstractInsnNode location, InsnList insns) {
        throw readOnly();
    }

    @Override
    public final void remove(AbstractInsnNode insn) {
        throw readOnly();
    }

    @Override
    public final void resetLabels() {
        throw readOnly();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException(
                "InsnListReadOnly：注入点那一段指令是只读视图，改动会被静默丢弃，所以这里直接拒绝（上游同形）");
    }

    // ---- 读：转发 ----

    @Override
    public AbstractInsnNode[] toArray() {
        return this.delegate.toArray();
    }

    @Override
    public int size() {
        return this.delegate.size();
    }

    @Override
    public AbstractInsnNode getFirst() {
        return this.delegate.getFirst();
    }

    @Override
    public AbstractInsnNode getLast() {
        return this.delegate.getLast();
    }

    @Override
    public AbstractInsnNode get(int index) {
        return this.delegate.get(index);
    }

    @Override
    public boolean contains(AbstractInsnNode insn) {
        return this.delegate.contains(insn);
    }

    @Override
    public int indexOf(AbstractInsnNode insn) {
        return this.delegate.indexOf(insn);
    }

    @Override
    public ListIterator<AbstractInsnNode> iterator() {
        return this.delegate.iterator();
    }

    @Override
    public ListIterator<AbstractInsnNode> iterator(int index) {
        return this.delegate.iterator(index);
    }
}
