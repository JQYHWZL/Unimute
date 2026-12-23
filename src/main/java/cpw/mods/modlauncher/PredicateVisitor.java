package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.PredicateVisitor（modlauncher 10.0.9）——构造器取 {@code ClassVisitor(int)} 的
 * ASM 版本 589824（ASM9），三个 {@code visit*} 命中断言时把 {@code result} 置真。
 *
 * <p>本类<b>手写</b>，因为上游构造器是包内可见、且父类 {@code org.objectweb.asm.ClassVisitor} 的构造器要 ASM 版本实参，
 * 生成器只会写无参 {@code super()}。
 *
 * <p>已实现：三个构造器（按上游分别保存 class/field/method 断言，{@code super(589824)}）。
 * 未实现：{@code visit}、{@code visitField}、{@code visitMethod}、{@code getResult} —— 上游语义是
 * "命中断言就把结果置真并记录"，我们没有上游断言实现的其余部分，因此一律抛
 * {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}），不返回假值。
 */
public class PredicateVisitor extends org.objectweb.asm.ClassVisitor {
    private static final int ASM_API = 589824;

    private cpw.mods.modlauncher.api.ITransformerVotingContext.MethodPredicate methodPredicate;
    private cpw.mods.modlauncher.api.ITransformerVotingContext.FieldPredicate fieldPredicate;
    private cpw.mods.modlauncher.api.ITransformerVotingContext.ClassPredicate classPredicate;
    private boolean result;

    PredicateVisitor(cpw.mods.modlauncher.api.ITransformerVotingContext.FieldPredicate fieldPredicate) {
        super(ASM_API);
        this.fieldPredicate = fieldPredicate;
    }

    PredicateVisitor(cpw.mods.modlauncher.api.ITransformerVotingContext.MethodPredicate methodPredicate) {
        super(ASM_API);
        this.methodPredicate = methodPredicate;
    }

    PredicateVisitor(cpw.mods.modlauncher.api.ITransformerVotingContext.ClassPredicate classPredicate) {
        super(ASM_API);
        this.classPredicate = classPredicate;
    }

    boolean getResult() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.PredicateVisitor#getResult()Z");
    }

    public void visit(int a0, int a1, java.lang.String a2, java.lang.String a3, java.lang.String a4, java.lang.String[] a5) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.PredicateVisitor#visit(IILjava/lang/String;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;)V");
    }

    public org.objectweb.asm.FieldVisitor visitField(int a0, java.lang.String a1, java.lang.String a2, java.lang.String a3, java.lang.Object a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.PredicateVisitor#visitField(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)Lorg/objectweb/asm/FieldVisitor;");
    }

    public org.objectweb.asm.MethodVisitor visitMethod(int a0, java.lang.String a1, java.lang.String a2, java.lang.String a3, java.lang.String[] a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.PredicateVisitor#visitMethod(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;)Lorg/objectweb/asm/MethodVisitor;");
    }
}
