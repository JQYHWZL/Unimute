package cpw.mods.jarhandling.impl;

/**
 * 上游 {@code cpw.mods:securejarhandler:2.1.10}（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）里的公开类。
 *
 * <p>upstream: cpw.mods.jarhandling.impl.ModuleJarMetadata（securejarhandler 2.1.10）——用 ASM 读 jar 内的
 * {@code module-info}，把导出/提供/需求折进 {@link java.lang.module.ModuleDescriptor.Builder}。
 *
 * <p>本类<b>手写</b>，因为生成器给两个内部类写的是无参 {@code super()}，而 {@code ModuleVisitor}/{@code ClassVisitor}
 * 都只有带 ASM 版本（上游实参 589824）的构造器。
 *
 * <p>已实现：两个内部类的构造器（{@code super(589824)}，{@code ModFileVisitor} 照上游用
 * {@code ModuleDescriptor.newOpenModule(name)} 起头并按需写版本）。
 * 未实现：{@code ModuleJarMetadata(URI, Set)} 与三个公开访问器，以及两个 visitor 的全部 {@code visit*} ——
 * 抛 {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。不返回假值：
 * 一个"看起来像读到了 module-info 其实没读"的 {@code ModuleDescriptor} 会让模组按错的模块边界分支。
 */
public class ModuleJarMetadata implements cpw.mods.jarhandling.JarMetadata {
    private static final int ASM_API = 589824;

    private java.lang.module.ModuleDescriptor descriptor;

    public ModuleJarMetadata(java.net.URI uri, java.util.Set<java.lang.String> packages) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata#<init>(Ljava/net/URI;Ljava/util/Set;)V");
    }

    @Override
    public java.lang.String name() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata#name()Ljava/lang/String;");
    }

    @Override
    public java.lang.String version() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata#version()Ljava/lang/String;");
    }

    @Override
    public java.lang.module.ModuleDescriptor descriptor() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata#descriptor()Ljava/lang/module/ModuleDescriptor;");
    }

    public class ModFileVisitor extends org.objectweb.asm.ModuleVisitor {
        private final java.lang.module.ModuleDescriptor.Builder builder;
        private final java.util.Set<java.lang.String> packages = new java.util.HashSet<>();

        public ModFileVisitor(java.lang.String a0, int a1, java.lang.String a2) {
            super(ASM_API);
            this.builder = java.lang.module.ModuleDescriptor.newOpenModule(a0);
            if (a2 != null) {
                this.builder.version(a2);
            }
        }

        public java.util.Set packages() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata.ModFileVisitor#packages()Ljava/util/Set;");
        }

        public void visitExport(java.lang.String a0, int a1, java.lang.String[] a2) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitExport(Ljava/lang/String;I[Ljava/lang/String;)V");
        }

        public void visitMainClass(java.lang.String a0) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitMainClass(Ljava/lang/String;)V");
        }

        public void visitOpen(java.lang.String a0, int a1, java.lang.String[] a2) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitOpen(Ljava/lang/String;I[Ljava/lang/String;)V");
        }

        public void visitPackage(java.lang.String a0) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitPackage(Ljava/lang/String;)V");
        }

        public void visitProvide(java.lang.String a0, java.lang.String[] a1) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitProvide(Ljava/lang/String;[Ljava/lang/String;)V");
        }

        public void visitRequire(java.lang.String a0, int a1, java.lang.String a2) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitRequire(Ljava/lang/String;ILjava/lang/String;)V");
        }

        public void visitUse(java.lang.String a0) {
            throw unimplemented("ModuleJarMetadata.ModFileVisitor#visitUse(Ljava/lang/String;)V");
        }
    }

    public class ModuleClassVisitor extends org.objectweb.asm.ClassVisitor {
        private ModFileVisitor mfv;

        public ModuleClassVisitor() {
            super(ASM_API);
        }

        public ModFileVisitor mfv() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.jarhandling.impl.ModuleJarMetadata.ModuleClassVisitor#mfv()Lcpw/mods/jarhandling/impl/ModuleJarMetadata$ModFileVisitor;");
        }

        public org.objectweb.asm.ModuleVisitor visitModule(java.lang.String a0, int a1, java.lang.String a2) {
            throw unimplemented("ModuleJarMetadata.ModuleClassVisitor#visitModule(Ljava/lang/String;ILjava/lang/String;)Lorg/objectweb/asm/ModuleVisitor;");
        }
    }

    private static UnsupportedOperationException unimplemented(String member) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl." + member);
    }
}
