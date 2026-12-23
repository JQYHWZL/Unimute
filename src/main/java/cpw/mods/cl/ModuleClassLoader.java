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
public class ModuleClassLoader extends java.lang.ClassLoader {
    protected java.lang.String classNameToModuleName(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#classNameToModuleName(Ljava/lang/String;)Ljava/lang/String;");
    }
    protected java.lang.Class findClass(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#findClass(Ljava/lang/String;)Ljava/lang/Class;");
    }
    protected java.lang.Class findClass(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#findClass(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Class;");
    }
    protected java.net.URL findResource(java.lang.String a0, java.lang.String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#findResource(Ljava/lang/String;Ljava/lang/String;)Ljava/net/URL;");
    }
    protected java.util.Enumeration findResources(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#findResources(Ljava/lang/String;)Ljava/util/Enumeration;");
    }
    protected byte[] getClassBytes(java.lang.module.ModuleReader a0, java.lang.module.ModuleReference a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#getClassBytes(Ljava/lang/module/ModuleReader;Ljava/lang/module/ModuleReference;Ljava/lang/String;)[B");
    }
    public java.net.URL getResource(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#getResource(Ljava/lang/String;)Ljava/net/URL;");
    }
    public java.util.Enumeration getResources(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#getResources(Ljava/lang/String;)Ljava/util/Enumeration;");
    }
    protected java.lang.Class loadClass(java.lang.String a0, boolean a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#loadClass(Ljava/lang/String;Z)Ljava/lang/Class;");
    }
    protected java.lang.Object loadFromModule(java.lang.String a0, java.util.function.BiFunction a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#loadFromModule(Ljava/lang/String;Ljava/util/function/BiFunction;)Ljava/lang/Object;");
    }
    protected byte[] maybeTransformClassBytes(byte[] a0, java.lang.String a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#maybeTransformClassBytes([BLjava/lang/String;Ljava/lang/String;)[B");
    }
    public void setFallbackClassLoader(java.lang.ClassLoader a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.cl.ModuleClassLoader#setFallbackClassLoader(Ljava/lang/ClassLoader;)V");
    }

    /**
     * 上游构造器：{@code (名字, 模块配置, 父层列表)}。
     *
     * <p>upstream: cpw.mods.cl.ModuleClassLoader#&lt;init&gt;(Ljava/lang/String;Ljava/lang/module/Configuration;Ljava/util/List;)V
     *
     * <p>未实现：抛 {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
     */
    public ModuleClassLoader(java.lang.String name, java.lang.module.Configuration configuration,
            java.util.List<java.lang.ModuleLayer> parentLayers) {
        super(name, java.lang.ClassLoader.getPlatformClassLoader());
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.cl.ModuleClassLoader#<init>(Ljava/lang/String;Ljava/lang/module/Configuration;Ljava/util/List;)V");
    }

    /**
     * 上游公开成员：取"可能已被变换过"的类字节。
     *
     * <p>upstream: cpw.mods.cl.ModuleClassLoader#getMaybeTransformedClassBytes(Ljava/lang/String;Ljava/lang/String;)[B
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。返回原始字节会被读成"没有变换器改过它"。
     */
    public byte[] getMaybeTransformedClassBytes(java.lang.String className, java.lang.String reason) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.cl.ModuleClassLoader#getMaybeTransformedClassBytes(Ljava/lang/String;Ljava/lang/String;)[B");
    }
}
