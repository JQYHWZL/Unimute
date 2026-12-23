// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.cl;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:securejarhandler:2.1.10（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class ProtectionDomainHelper {
    public ProtectionDomainHelper() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ProtectionDomainHelper#<init>()V");
    }

    /**
     * 上游公开静态成员：按 URL 与签名者造一个 {@code CodeSource}。
     *
     * <p>upstream: cpw.mods.cl.ProtectionDomainHelper#createCodeSource(Ljava/net/URL;[Ljava/security/CodeSigner;)Ljava/security/CodeSource;
     *
     * <p>已实现：{@code new CodeSource(url, signers)}——上游字节码就是这个构造调用。
     */
    public static java.security.CodeSource createCodeSource(java.net.URL url, java.security.CodeSigner[] signers) {
        return new java.security.CodeSource(url, signers);
    }

    /**
     * 上游公开静态成员：造一个带给定 {@code CodeSource} 与类加载器的保护域。
     *
     * <p>upstream: cpw.mods.cl.ProtectionDomainHelper#createProtectionDomain(Ljava/security/CodeSource;Ljava/lang/ClassLoader;)Ljava/security/ProtectionDomain;
     *
     * <p>已实现：{@code new ProtectionDomain(source, null, loader, null)}——上游字节码就是这四个实参。
     */
    public static java.security.ProtectionDomain createProtectionDomain(java.security.CodeSource source,
            java.lang.ClassLoader loader) {
        return new java.security.ProtectionDomain(source, null, loader, null);
    }
}
