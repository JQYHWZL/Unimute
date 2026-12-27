// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-loader:0.20.1 sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad；不要手改，改请改生成器
package net.fabricmc.loader.impl.lib.classtweaker.impl;

/**
 * 上游 net.fabricmc:fabric-loader:0.20.1（sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public final class AccessWidenerImpl implements net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener, net.fabricmc.loader.impl.lib.classtweaker.api.visitor.AccessWidenerVisitor {
    public AccessWidenerImpl(java.lang.String a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#<init>(Ljava/lang/String;)V");
    }
    public net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getCanonicalConstructorAccess() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#getCanonicalConstructorAccess()Lnet/fabricmc/loader/impl/lib/classtweaker/api/AccessWidener$Access;");
    }
    public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess getClassAccess() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#getClassAccess()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
    }
    public net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getFieldAccess(net.fabricmc.loader.impl.lib.classtweaker.utils.EntryTriple a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#getFieldAccess(Lnet/fabricmc/loader/impl/lib/classtweaker/utils/EntryTriple;)Lnet/fabricmc/loader/impl/lib/classtweaker/api/AccessWidener$Access;");
    }
    public net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getMethodAccess(net.fabricmc.loader.impl.lib.classtweaker.utils.EntryTriple a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#getMethodAccess(Lnet/fabricmc/loader/impl/lib/classtweaker/utils/EntryTriple;)Lnet/fabricmc/loader/impl/lib/classtweaker/api/AccessWidener$Access;");
    }
    public void visitClass(net.fabricmc.loader.impl.lib.classtweaker.api.visitor.AccessWidenerVisitor.AccessType a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#visitClass(Lnet/fabricmc/loader/impl/lib/classtweaker/api/visitor/AccessWidenerVisitor$AccessType;Z)V");
    }
    public void visitField(java.lang.String a0, java.lang.String a1, net.fabricmc.loader.impl.lib.classtweaker.api.visitor.AccessWidenerVisitor.AccessType a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#visitField(Ljava/lang/String;Ljava/lang/String;Lnet/fabricmc/loader/impl/lib/classtweaker/api/visitor/AccessWidenerVisitor$AccessType;Z)V");
    }
    public void visitMethod(java.lang.String a0, java.lang.String a1, net.fabricmc.loader.impl.lib.classtweaker.api.visitor.AccessWidenerVisitor.AccessType a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl#visitMethod(Ljava/lang/String;Ljava/lang/String;Lnet/fabricmc/loader/impl/lib/classtweaker/api/visitor/AccessWidenerVisitor$AccessType;Z)V");
    }
    public interface AccessOperator {
        int apply(int a0, java.lang.String a1, int a2);
    }
    public enum ClassAccess implements net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess {
        DEFAULT, ACCESSIBLE, EXTENDABLE, ACCESSIBLE_EXTENDABLE;
        private ClassAccess() {
        }
        public int apply(int a0, java.lang.String a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#apply(ILjava/lang/String;I)I");
        }
        public boolean isAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#isAccessible()Z");
        }
        public boolean isExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#isExtendable()Z");
        }
        public boolean isMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#isMutable()Z");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#makeAccessible()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#makeExtendable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.ClassAccess#makeMutable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
    }
    public enum FieldAccess implements net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess {
        DEFAULT, ACCESSIBLE, MUTABLE, ACCESSIBLE_MUTABLE;
        private FieldAccess() {
        }
        public int apply(int a0, java.lang.String a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#apply(ILjava/lang/String;I)I");
        }
        public boolean isAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#isAccessible()Z");
        }
        public boolean isExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#isExtendable()Z");
        }
        public boolean isMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#isMutable()Z");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#makeAccessible()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#makeExtendable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.FieldAccess#makeMutable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
    }
    public enum MethodAccess implements net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess {
        DEFAULT, ACCESSIBLE, EXTENDABLE, ACCESSIBLE_EXTENDABLE;
        private MethodAccess() {
        }
        public int apply(int a0, java.lang.String a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#apply(ILjava/lang/String;I)I");
        }
        public boolean isAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#isAccessible()Z");
        }
        public boolean isExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#isExtendable()Z");
        }
        public boolean isMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#isMutable()Z");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeAccessible() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#makeAccessible()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeExtendable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#makeExtendable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
        public net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeMutable() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MethodAccess#makeMutable()Lnet/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess;");
        }
    }
    interface MutableAccess extends net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access {
        public static final net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access DEFAULT = dev.unimute.host.ShimSurface.unsupported("net/fabricmc/loader/impl/lib/classtweaker/impl/AccessWidenerImpl$MutableAccess#DEFAULT");
        net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeAccessible();
        net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeExtendable();
        net.fabricmc.loader.impl.lib.classtweaker.impl.AccessWidenerImpl.MutableAccess makeMutable();
    }
}
