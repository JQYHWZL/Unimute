package net.minecraftforge.fml.loading.moddiscovery;

/**
 * ASM 方法访问器（上游 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>手写而不是生成的理由同 {@link ModFieldVisitor}：上游构造器第一句是
 * {@code MethodVisitor.<init>(I)}（{@code javap -c} 原文：{@code ldc 589824} = {@code Opcodes.ASM9}），
 * 生成器只会写 {@code super()}，而 {@code org.objectweb.asm.MethodVisitor} 没有无参构造器。
 *
 * <p><b>已声明</b>（与上游同名同描述符）：{@code ModMethodVisitor(String, String, LinkedList<ModAnnotation>)}、
 * {@code visitAnnotation(String, boolean)}。
 *
 * <p><b>未实现</b>：上游这两条会记住 {@code methodName}/{@code methodDescriptor} 并把注解挂进私有链表；
 * 这套 ASM 注解收集链我们还没承载，构造器<b>抛</b>（码 {@code SHIM_MEMBER_UNIMPLEMENTED}），
 * 不产出「半接上」的对象。{@code super(Opcodes.ASM9)} 只为满足 javac 的父类构造器检查。
 */
public class ModMethodVisitor extends org.objectweb.asm.MethodVisitor {

    public ModMethodVisitor(java.lang.String methodName, java.lang.String methodDescriptor,
                            java.util.LinkedList<ModAnnotation> annotations) {
        super(org.objectweb.asm.Opcodes.ASM9);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModMethodVisitor#<init>(Ljava/lang/String;Ljava/lang/String;Ljava/util/LinkedList;)V");
    }

    public org.objectweb.asm.AnnotationVisitor visitAnnotation(java.lang.String a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModMethodVisitor#visitAnnotation(Ljava/lang/String;Z)Lorg/objectweb/asm/AnnotationVisitor;");
    }
}
