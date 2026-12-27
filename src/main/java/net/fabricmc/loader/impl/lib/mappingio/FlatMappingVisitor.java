// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-loader:0.20.1 sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad；不要手改，改请改生成器
package net.fabricmc.loader.impl.lib.mappingio;

/**
 * 上游 net.fabricmc:fabric-loader:0.20.1（sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface FlatMappingVisitor {
    default java.util.Set getFlags() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#getFlags()Ljava/util/Set;");
    }
    default void reset() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#reset()V");
    }
    boolean visitClass(java.lang.String a0, java.lang.String[] a1);
    void visitClassComment(java.lang.String a0, java.lang.String[] a1, java.lang.String a2);
    default boolean visitContent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#visitContent()Z");
    }
    default boolean visitEnd() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#visitEnd()Z");
    }
    boolean visitField(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String[] a3, java.lang.String[] a4, java.lang.String[] a5);
    void visitFieldComment(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String[] a3, java.lang.String[] a4, java.lang.String[] a5, java.lang.String a6);
    default boolean visitHeader() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#visitHeader()Z");
    }
    default void visitMetadata(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.FlatMappingVisitor#visitMetadata(Ljava/lang/String;Ljava/lang/String;)V");
    }
    boolean visitMethod(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String[] a3, java.lang.String[] a4, java.lang.String[] a5);
    boolean visitMethodArg(java.lang.String a0, java.lang.String a1, java.lang.String a2, int a3, int a4, java.lang.String a5, java.lang.String[] a6, java.lang.String[] a7, java.lang.String[] a8, java.lang.String[] a9);
    void visitMethodArgComment(java.lang.String a0, java.lang.String a1, java.lang.String a2, int a3, int a4, java.lang.String a5, java.lang.String[] a6, java.lang.String[] a7, java.lang.String[] a8, java.lang.String[] a9, java.lang.String a10);
    void visitMethodComment(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String[] a3, java.lang.String[] a4, java.lang.String[] a5, java.lang.String a6);
    boolean visitMethodVar(java.lang.String a0, java.lang.String a1, java.lang.String a2, int a3, int a4, int a5, int a6, java.lang.String a7, java.lang.String[] a8, java.lang.String[] a9, java.lang.String[] a10, java.lang.String[] a11);
    void visitMethodVarComment(java.lang.String a0, java.lang.String a1, java.lang.String a2, int a3, int a4, int a5, int a6, java.lang.String a7, java.lang.String[] a8, java.lang.String[] a9, java.lang.String[] a10, java.lang.String[] a11, java.lang.String a12);
    void visitNamespaces(java.lang.String a0, java.util.List a1);
}
