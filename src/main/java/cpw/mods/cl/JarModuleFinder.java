package cpw.mods.cl;

/**
 * 上游 {@code cpw.mods:securejarhandler:2.1.10}（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）里的公开类。
 *
 * <p>upstream: cpw.mods.cl.JarModuleFinder（securejarhandler 2.1.10）——把一组 {@code SecureJar} 包成
 * {@code java.lang.module.ModuleFinder}；引用对象 {@code JarModuleReference} 用
 * {@code ModuleReference(descriptor, uri)} 起头，读取器把 {@code find}/{@code open} 直接委派给
 * {@code SecureJar.ModuleDataProvider}。
 *
 * <p>本类<b>手写</b>，因为生成器不会给 {@code ModuleReference} 的父类构造器补实参
 * （{@code ModuleReference} 没有无参构造器），而 {@code JarModuleReference} 的编译错误直接卡住整包。
 *
 * <p>已实现：{@code JarModuleReference} 的构造器与 {@code jar()}、{@code JarModuleReader} 的
 * {@code find}/{@code open}/{@code close}/{@code toString}（都是对 {@code ModuleDataProvider} 的直接委派）。
 * 未实现：{@code JarModuleFinder(SecureJar...)}、{@code of}、{@code find}、{@code findAll}、
 * {@code JarModuleReference.open()}、{@code JarModuleReader.list()} —— 抛
 * {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
 * 做成"空 finder"会让 {@code ModuleLayer} 建出一个没有模块的层，调用方看到的是"模组不存在"而不是"我们没实现"。
 */
public class JarModuleFinder implements java.lang.module.ModuleFinder {
    private final java.util.Map<String, java.lang.module.ModuleReference> moduleReferenceMap =
            new java.util.LinkedHashMap<>();

    JarModuleFinder(cpw.mods.jarhandling.SecureJar... jars) {
        throw unimplemented("JarModuleFinder#<init>([Lcpw/mods/jarhandling/SecureJar;)V");
    }

    public static JarModuleFinder of(cpw.mods.jarhandling.SecureJar... jars) {
        throw unimplemented("JarModuleFinder#of([Lcpw/mods/jarhandling/SecureJar;)Lcpw/mods/cl/JarModuleFinder;");
    }

    @Override
    public java.util.Optional<java.lang.module.ModuleReference> find(String name) {
        throw unimplemented("JarModuleFinder#find(Ljava/lang/String;)Ljava/util/Optional;");
    }

    @Override
    public java.util.Set<java.lang.module.ModuleReference> findAll() {
        throw unimplemented("JarModuleFinder#findAll()Ljava/util/Set;");
    }

    static final class JarModuleReference extends java.lang.module.ModuleReference {
        private final cpw.mods.jarhandling.SecureJar.ModuleDataProvider jar;

        JarModuleReference(cpw.mods.jarhandling.SecureJar.ModuleDataProvider jar) {
            super(jar.descriptor(), jar.uri());
            this.jar = jar;
        }

        @Override
        public java.lang.module.ModuleReader open() {
            throw unimplemented("JarModuleFinder.JarModuleReference#open()Ljava/lang/module/ModuleReader;");
        }

        public cpw.mods.jarhandling.SecureJar.ModuleDataProvider jar() {
            return jar;
        }
    }

    static final class JarModuleReader implements java.lang.module.ModuleReader {
        private final cpw.mods.jarhandling.SecureJar.ModuleDataProvider jar;

        JarModuleReader(cpw.mods.jarhandling.SecureJar.ModuleDataProvider jar) {
            this.jar = jar;
        }

        @Override
        public java.util.Optional<java.net.URI> find(String name) {
            return jar.findFile(name);
        }

        @Override
        public java.util.Optional<java.io.InputStream> open(String name) {
            return jar.open(name);
        }

        @Override
        public java.util.stream.Stream<String> list() {
            throw unimplemented("JarModuleFinder.JarModuleReader#list()Ljava/util/stream/Stream;");
        }

        @Override
        public void close() {
        }

        @Override
        public String toString() {
            return "JarModuleReader[" + jar + "]";
        }
    }

    private static UnsupportedOperationException unimplemented(String member) {
        return new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.cl." + member);
    }
}
