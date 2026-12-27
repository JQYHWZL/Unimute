package net.fabricmc.loader.impl.lib.tinyremapper.extension.mixin.soft.annotation;

public abstract class MixinAnnotationVisitor {
    public abstract class MixinSecondPassAnnotationVisitor {
        public org.objectweb.asm.AnnotationVisitor visitArray(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/soft/annotation/MixinAnnotationVisitor$MixinSecondPassAnnotationVisitor#visitArray(Ljava/lang/String;)Lorg/objectweb/asm/AnnotationVisitor;");
        }
    }
    public void visitEnd() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/lib/tinyremapper/extension/mixin/soft/annotation/MixinAnnotationVisitor#visitEnd()V");
    }
}
