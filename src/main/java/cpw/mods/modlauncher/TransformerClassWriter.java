package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformerClassWriter（modlauncher 10.0.9）——父类型是
 * {@code org.objectweb.asm.ClassWriter(int)}，上游构造器私有、只由 {@code createClassWriter} 造出来。
 * 上游只有包内可见成员与私有成员，公开面为静态工厂 {@code createClassWriter(int, ClassTransformer, ClassNode)}。
 *
 * <p>本类<b>手写</b>，因为生成器只会给父类型写无参 {@code super()}，而 {@code ClassWriter} 只有带 {@code flags} 的构造器。
 *
 * <p>已实现：{@code createClassWriter} 与私有构造器（{@code super(flags)} 起头，语义同上游）、
 * 内部类 {@code SuperCollectingVisitor} 的构造器（{@code super(589824)}）。
 * 未实现：{@code getCommonSuperClass}（上游按 {@code CLASS_PARENTS}/{@code CLASS_HIERARCHIES} 两级缓存算公共父类，
 * 我们这里没有那份层级表，算出来会是假的最近公共父类，所以抛 {@code UnsupportedOperationException}）与
 * {@code SuperCollectingVisitor.visit}（同上，抛并以码 {@code SHIM_MEMBER_UNIMPLEMENTED} 记账）。
 */
public class TransformerClassWriter extends org.objectweb.asm.ClassWriter {
    private static final int ASM_API = 589824;

    private ClassTransformer classTransformer;
    private org.objectweb.asm.tree.ClassNode clazzAccessor;
    private boolean computedThis;

    private TransformerClassWriter(int flags, ClassTransformer classTransformer,
            org.objectweb.asm.tree.ClassNode clazzAccessor) {
        super(flags);
        this.classTransformer = classTransformer;
        this.clazzAccessor = clazzAccessor;
    }

    public static org.objectweb.asm.ClassWriter createClassWriter(int flags, ClassTransformer classTransformer,
            org.objectweb.asm.tree.ClassNode clazzAccessor) {
        return new TransformerClassWriter(flags, classTransformer, clazzAccessor);
    }

    protected java.lang.String getCommonSuperClass(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformerClassWriter#getCommonSuperClass(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
    }

    public class SuperCollectingVisitor extends org.objectweb.asm.ClassVisitor {
        public SuperCollectingVisitor() {
            super(ASM_API);
        }

        public void visit(int a0, int a1, java.lang.String a2, java.lang.String a3, java.lang.String a4, java.lang.String[] a5) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.modlauncher.TransformerClassWriter.SuperCollectingVisitor#visit(IILjava/lang/String;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/String;)V");
        }
    }
}
