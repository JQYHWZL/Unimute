package org.spongepowered.asm.util.asm;

import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.asm.MethodNodeEx}：带「属主 mixin」的方法节点。
 *
 * <h2>语料证据</h2>
 *
 * <p>语料里读的是 {@code MethodNodeEx.name} 这个字段（{@code Fieldref} 命中 1 处）。它能成立正是因为
 * 本类**继承 ASM 的 {@code MethodNode}**——{@code name} 是父类的公开字段。父类换掉，那条字段引用就断。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class MethodNodeEx extends org.objectweb.asm.tree.MethodNode {
 *   public MethodNodeEx(int, String, String, String, String[], IMixinInfo);
 *   public String toString(); public String getQualifiedName(); public String getOriginalName();
 *   public IMixinInfo getOwner();
 *   public static String getName(MethodNode);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。{@link #getName(MethodNode)} 按上游语义：{@code MethodNodeEx} 返回带属主前缀的
 * 限定名，普通 {@code MethodNode} 返回它自己的名字。
 *
 * <p><b>没实现</b>：无。
 */
public class MethodNodeEx extends MethodNode {

    private final IMixinInfo owner;

    public MethodNodeEx(int access, String name, String descriptor, String signature, String[] exceptions,
            IMixinInfo owner) {
        super(access, name, descriptor, signature, exceptions);
        this.owner = owner;
    }

    public IMixinInfo getOwner() {
        return owner;
    }

    /** 上游：{@code 属主类名/方法名}；没有属主时退回普通名字。 */
    public String getQualifiedName() {
        return owner == null ? name : owner.getClassName() + "/" + name;
    }

    /** 上游：未改名之前的方法名（我们不改名，所以与 {@code name} 同值）。 */
    public String getOriginalName() {
        return name;
    }

    @Override
    public String toString() {
        return getQualifiedName() + desc;
    }

    /** 上游的静态入口：{@code MethodNodeEx} 给限定名，普通 {@code MethodNode} 给原名。 */
    public static String getName(MethodNode method) {
        return method instanceof MethodNodeEx extended ? extended.getQualifiedName() : method.name;
    }
}
