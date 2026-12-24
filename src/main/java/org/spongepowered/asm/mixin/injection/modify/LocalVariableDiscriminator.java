package org.spongepowered.asm.mixin.injection.modify;

import java.util.Set;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.mixin.injection.struct.Target;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator}：
 * 「这个 {@code @ModifyVariable} 说的是哪个局部变量」的判定条件（序号/名字/只看参数）。
 *
 * <h2>对齐情况（{@code javap} 原文，0.8.5，我们声明的那一段）</h2>
 *
 * <pre>
 * public class LocalVariableDiscriminator {
 *   public LocalVariableDiscriminator(boolean argsOnly, int ordinal, int index, Set&lt;String&gt; names,
 *       boolean printLVT);
 *   public boolean isArgsOnly(); public int getOrdinal(); public int getIndex();
 *   public java.util.Set&lt;java.lang.String&gt; getNames(); public boolean hasNames(); public boolean printLVT();
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);  *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);     public static class Local {

 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);         Local(org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator.Context a0, java.lang.String a1, org.objectweb.asm.Type a2) {
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator$Context$Local member=<init>(Lorg/spongepowered/asm/mixin/injection/modify/LocalVariableDiscriminator$Context;Ljava/lang/String;Lorg/objectweb/asm/Type;)V capability=needs_human");
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);         }

 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);         public java.lang.String toString() {
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);             throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator$Context$Local member=toString()Ljava/lang/String; capability=upstream_member");
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);         }
 *   public static class Context { public Context(InjectionInfo, Type, boolean, Target, AbstractInsnNode);     }
}
 * }
 * </pre>
 *
 * <p><b>实现了</b>：六个取值访问器与 {@link Context} 的构造器（**纯数据**：条件本身是什么可读可传）。
 *
 * <p><b>没实现</b>：{@code find(...)}（「在这个目标方法里按条件找出那个局部变量」）与
 * {@code Context#find(int)}——那是局部变量表匹配，属注入层的活（我们自己的 {@code LocalsCapture}）。
 * 不声明它们：返回一个猜出来的槽号，比 {@code NoSuchMethodError} 危险得多。
 */
public class LocalVariableDiscriminator {

    private final boolean argsOnly;

    private final int ordinal;

    private final int index;

    private final Set<String> names;

    private final boolean printLocalVariableTable;

    public LocalVariableDiscriminator(boolean argsOnly, int ordinal, int index, Set<String> names,
            boolean printLocalVariableTable) {
        this.argsOnly = argsOnly;
        this.ordinal = ordinal;
        this.index = index;
        this.names = names == null ? Set.of() : Set.copyOf(names);
        this.printLocalVariableTable = printLocalVariableTable;
    }

    public boolean isArgsOnly() {
        return argsOnly;
    }

    public int getOrdinal() {
        return ordinal;
    }

    public int getIndex() {
        return index;
    }

    public Set<String> getNames() {
        return names;
    }

    public boolean hasNames() {
        return !names.isEmpty();
    }

    public boolean printLVT() {
        return printLocalVariableTable;
    }

    /**
     * 上游的判定上下文：把「哪条注入、哪个目标方法、哪条指令」捆在一起交给匹配器。
     *
     * <p>上游 {@code javap} 原文：{@code public class Context implements
     * org.spongepowered.asm.util.PrettyPrinter$IPrettyPrintable}。我们漏了那条接口关系——模组或上游调试代码
     * 把它丢进 {@code PrettyPrinter.add(IPrettyPrintable)} 判型/强转时会在链接期落空。
     */
    public static class Context implements org.spongepowered.asm.util.PrettyPrinter.IPrettyPrintable {

        private final InjectionInfo info;

        private final Type returnType;

        private final boolean isStatic;

        private final Target target;

        private final AbstractInsnNode node;

        public Context(InjectionInfo info, Type returnType, boolean isStatic, Target target, AbstractInsnNode node) {
            this.info = info;
            this.returnType = returnType;
            this.isStatic = isStatic;
            this.target = target;
            this.node = node;
        }

        public InjectionInfo getInfo() {
            return info;
        }

        public Type getReturnType() {
            return returnType;
        }

        public boolean isStatic() {
            return isStatic;
        }

        public Target getTarget() {
            return target;
        }

        public AbstractInsnNode getNode() {
            return node;
        }

        /** 上游语义：把这条判定上下文打成几行键值给自己看。 */
        @Override
        public void print(org.spongepowered.asm.util.PrettyPrinter printer) {
            printer.kv("target", target)
                    .kv("static", isStatic)
                    .kv("returnType", returnType)
                    .kv("node", node);
        }
    }
}
