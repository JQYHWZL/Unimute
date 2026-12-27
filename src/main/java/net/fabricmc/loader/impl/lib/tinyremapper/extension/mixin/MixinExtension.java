package net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin;

public abstract class MixinExtension extends java.lang.Object implements net.fabricmc.loader.impl.lib.tinyremapper.TinyRemapper.Extension {
    public abstract class AnalyzeVisitorProvider extends java.lang.Object implements net.fabricmc.loader.impl.lib.tinyremapper.TinyRemapper.AnalyzeVisitorProvider {
        public org.objectweb.asm.ClassVisitor insertAnalyzeVisitor(int a0, java.lang.String a1, org.objectweb.asm.ClassVisitor a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension$AnalyzeVisitorProvider#insertAnalyzeVisitor(ILjava/lang/String;Lorg/objectweb/asm/ClassVisitor;)Lorg/objectweb/asm/ClassVisitor;");
        }
        public org.objectweb.asm.ClassVisitor insertAnalyzeVisitor(int a0, java.lang.String a1, org.objectweb.asm.ClassVisitor a2, net.fabricmc.loader.impl.lib.tinyremapper.InputTag[] a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension$AnalyzeVisitorProvider#insertAnalyzeVisitor(ILjava/lang/String;Lorg/objectweb/asm/ClassVisitor;[Lnet/fabricmc/loader/impl/lib/tinyremapper/InputTag;)Lorg/objectweb/asm/ClassVisitor;");
        }
        public org.objectweb.asm.ClassVisitor insertAnalyzeVisitor(boolean a0, int a1, java.lang.String a2, org.objectweb.asm.ClassVisitor a3, net.fabricmc.loader.impl.lib.tinyremapper.InputTag[] a4) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension$AnalyzeVisitorProvider#insertAnalyzeVisitor(ZILjava/lang/String;Lorg/objectweb/asm/ClassVisitor;[Lnet/fabricmc/loader/impl/lib/tinyremapper/InputTag;)Lorg/objectweb/asm/ClassVisitor;");
        }
    }
    public enum AnnotationTarget {        ;
        public static final net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.MixinExtension.AnnotationTarget HARD = null;
        public static final net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.MixinExtension.AnnotationTarget SOFT = null;
}
    public abstract class PreApplyVisitorProvider extends java.lang.Object implements net.fabricmc.loader.impl.lib.tinyremapper.TinyRemapper.ApplyVisitorProvider {
        public org.objectweb.asm.ClassVisitor insertApplyVisitor(net.fabricmc.loader.impl.lib.tinyremapper.api.TrClass a0, org.objectweb.asm.ClassVisitor a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension$PreApplyVisitorProvider#insertApplyVisitor(Lnet/fabricmc/loader/impl/lib/tinyremapper/api/TrClass;Lorg/objectweb/asm/ClassVisitor;)Lorg/objectweb/asm/ClassVisitor;");
        }
        public org.objectweb.asm.ClassVisitor insertApplyVisitor(net.fabricmc.loader.impl.lib.tinyremapper.api.TrClass a0, org.objectweb.asm.ClassVisitor a1, net.fabricmc.loader.impl.lib.tinyremapper.InputTag[] a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension$PreApplyVisitorProvider#insertApplyVisitor(Lnet/fabricmc/loader/impl/lib/tinyremapper/api/TrClass;Lorg/objectweb/asm/ClassVisitor;[Lnet/fabricmc/loader/impl/lib/tinyremapper/InputTag;)Lorg/objectweb/asm/ClassVisitor;");
        }
    }
    public void attach(net.fabricmc.loader.impl.lib.tinyremapper.TinyRemapper.Builder a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#attach(Lnet/fabricmc/loader/impl/lib/tinyremapper/TinyRemapper$Builder;)V");
    }
    public MixinExtension(java.util.Set a0, net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.common.Logger.Level a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#<init>(Ljava/util/Set;Lnet/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/common/Logger$Level;)V");
    }
    public MixinExtension(java.util.Set a0, net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.common.Logger.Level a1, java.util.function.Predicate a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#<init>(Ljava/util/Set;Lnet/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/common/Logger$Level;Ljava/util/function/Predicate;)V");
    }
    public MixinExtension(java.util.function.Predicate a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#<init>(Ljava/util/function/Predicate;)V");
    }
    public MixinExtension(net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.common.Logger.Level a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#<init>(Lnet/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/common/Logger$Level;)V");
    }
    public MixinExtension() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/MixinExtension#<init>()V");
    }
        public MixinExtension(java.util.Set a0) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.MixinExtension#<init>(Ljava/util/Set;)V");
        }
        public MixinExtension(java.util.Set a0, java.util.function.Predicate a1) {
            super();
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.MixinExtension#<init>(Ljava/util/Set;Ljava/util/function/Predicate;)V");
        }
}
