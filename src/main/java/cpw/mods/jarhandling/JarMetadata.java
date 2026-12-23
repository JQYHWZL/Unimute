// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.jarhandling;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:securejarhandler:2.1.10（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface JarMetadata {
    java.lang.module.ModuleDescriptor descriptor();
    java.lang.String name();
    java.lang.String version();

    /**
     * 上游静态工厂：从 {@code SecureJar} 造元数据。
     *
     * <p>upstream: cpw.mods.jarhandling.JarMetadata#from(Lcpw/mods/jarhandling/SecureJar;[Ljava/nio/file/Path;)Lcpw/mods/jarhandling/JarMetadata;
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）——要读 jar 里的 {@code module-info} 与清单。
     */
    static JarMetadata from(SecureJar jar, java.nio.file.Path... paths) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.JarMetadata#from(Lcpw/mods/jarhandling/SecureJar;[Ljava/nio/file/Path;)Lcpw/mods/jarhandling/JarMetadata;");
    }

    /**
     * 上游静态工厂：从文件名与已知包/服务清单造 {@code SimpleJarMetadata}。
     *
     * <p>upstream: cpw.mods.jarhandling.JarMetadata#fromFileName(Ljava/nio/file/Path;Ljava/util/Set;Ljava/util/List;)Lcpw/mods/jarhandling/impl/SimpleJarMetadata;
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）——上游要按文件名推模块名与版本（一串正则清洗），
     * 推错的模块名会让 {@code ModuleLayer} 建出名字不对的模块。
     */
    static cpw.mods.jarhandling.impl.SimpleJarMetadata fromFileName(java.nio.file.Path path,
            java.util.Set<String> packages, java.util.List<SecureJar.Provider> providers) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.JarMetadata#fromFileName(Ljava/nio/file/Path;Ljava/util/Set;Ljava/util/List;)Lcpw/mods/jarhandling/impl/SimpleJarMetadata;");
    }
}
