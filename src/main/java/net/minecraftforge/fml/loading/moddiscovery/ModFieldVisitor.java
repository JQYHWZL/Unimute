package net.minecraftforge.fml.loading.moddiscovery;

/**
 * ASM 字段访问器（上游 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>为什么这个类是手写的而不是生成器的：上游构造器第一句是
 * {@code FieldVisitor.<init>(I)}（{@code javap -c} 原文：{@code ldc 589824} = {@code Opcodes.ASM9}），
 * 而生成器只会写 {@code super()}——{@code org.objectweb.asm.FieldVisitor} 没有无参构造器，
 * 机器拼不出这一行，只能人写。
 *
 * <p><b>已声明</b>（与上游同名同描述符）：{@code ModFieldVisitor(String, LinkedList<ModAnnotation>)}、
 * {@code visitAnnotation(String, boolean)}。
 *
 * <p><b>未实现</b>：上游这两条都会把注解挂进私有的 {@code annotations} 链表并记住 {@code fieldName}；
 * 我们没有承载这套 ASM 注解收集链。构造器<b>抛</b>（码 {@code SHIM_MEMBER_UNIMPLEMENTED}），
 * 因此本类永远不会以「收集链没接上、但对象存在」的形态被使用——不返回假值。
 * 构造器里的 {@code super(Opcodes.ASM9)} 只为满足 javac 的父类构造器检查，是上游同一形制，不是语义。
 */
public class ModFieldVisitor extends org.objectweb.asm.FieldVisitor {

    public ModFieldVisitor(java.lang.String fieldName, java.util.LinkedList<ModAnnotation> annotations) {
        super(org.objectweb.asm.Opcodes.ASM9);
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModFieldVisitor#<init>(Ljava/lang/String;Ljava/util/LinkedList;)V");
    }

    public org.objectweb.asm.AnnotationVisitor visitAnnotation(java.lang.String a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现（手写垫片）"
                + " net.minecraftforge.fml.loading.moddiscovery.ModFieldVisitor#visitAnnotation(Ljava/lang/String;Z)Lorg/objectweb/asm/AnnotationVisitor;");
    }
}
