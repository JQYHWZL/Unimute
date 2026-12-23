package net.minecraftforge.fml.loading.moddiscovery;

/**
 * ASM 注解访问器（上游 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>手写而不是生成的理由同 {@link ModFieldVisitor}：上游构造器第一句是
 * {@code AnnotationVisitor.<init>(I)}（{@code javap -c} 原文：{@code ldc 589824} = {@code Opcodes.ASM9}），
 * 生成器只会写 {@code super()}，而 {@code org.objectweb.asm.AnnotationVisitor} 没有无参构造器。
 *
 * <p><b>已声明</b>（与上游同名同描述符）：{@code ModAnnotationVisitor(LinkedList<ModAnnotation>, ModAnnotation)}、
 * {@code visit(String, Object)}、{@code visitAnnotation(String, String)}、{@code visitArray(String)}、
 * {@code visitEnum(String, String, String)}、{@code visitEnd()}。
 *
 * <p><b>未实现</b>：上游靠 {@code annotation}/{@code annotations}/{@code array}/{@code name}/
 * {@code isSubAnnotation} 五个私有字段把注解读成对象图，这套收集链我们还没承载。构造器<b>抛</b>
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}），不产出「部分接上」的访问器。
 * {@code super(Opcodes.ASM9)} 只为满足 javac 的父类构造器检查。
 */
public class ModAnnotationVisitor extends org.objectweb.asm.AnnotationVisitor {

    public ModAnnotationVisitor(java.util.LinkedList<ModAnnotation> annotations, ModAnnotation annotation) {
        super(org.objectweb.asm.Opcodes.ASM9);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#<init>(Ljava/util/LinkedList;Lnet/minecraftforge/fml/loading/moddiscovery/ModAnnotation;)V");
    }

    public void visit(java.lang.String a0, java.lang.Object a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#visit(Ljava/lang/String;Ljava/lang/Object;)V");
    }

    public org.objectweb.asm.AnnotationVisitor visitAnnotation(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#visitAnnotation(Ljava/lang/String;Ljava/lang/String;)Lorg/objectweb/asm/AnnotationVisitor;");
    }

    public org.objectweb.asm.AnnotationVisitor visitArray(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#visitArray(Ljava/lang/String;)Lorg/objectweb/asm/AnnotationVisitor;");
    }

    public void visitEnum(java.lang.String a0, java.lang.String a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#visitEnum(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void visitEnd() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModAnnotationVisitor#visitEnd()V");
    }
}
