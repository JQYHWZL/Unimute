// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-loader:0.20.1 sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad；不要手改，改请改生成器
package net.fabricmc.loader.impl.lib.classtweaker.api;

/**
 * 上游 net.fabricmc:fabric-loader:0.20.1（sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface AccessWidener {
    net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getCanonicalConstructorAccess();
    net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getClassAccess();
    net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getFieldAccess(net.fabricmc.loader.impl.lib.classtweaker.utils.EntryTriple a0);
    net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access getMethodAccess(net.fabricmc.loader.impl.lib.classtweaker.utils.EntryTriple a0);
    public interface Access {
        int apply(int a0, java.lang.String a1, int a2);
        boolean isAccessible();
        default boolean isChanged() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.classtweaker.api.AccessWidener.Access#isChanged()Z");
        }
        boolean isExtendable();
        boolean isMutable();
    }
}
