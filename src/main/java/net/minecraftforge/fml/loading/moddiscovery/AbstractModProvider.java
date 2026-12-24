package net.minecraftforge.fml.loading.moddiscovery;

/**
 * 上游 net.minecraftforge:fmlloader:1.20.1-47.4.28（sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public abstract class AbstractModProvider implements net.minecraftforge.forgespi.locating.IModProvider {
    protected static final java.lang.String MANIFEST = "META-INF/MANIFEST.MF";
    protected static final java.lang.String MODS_TOML = "META-INF/mods.toml";
    protected java.lang.String getDefaultJarModType() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#getDefaultJarModType()Ljava/lang/String;");
    }
    public boolean isValid(net.minecraftforge.forgespi.locating.IModFile a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#isValid(Lnet/minecraftforge/forgespi/locating/IModFile;)Z");
    }
    protected net.minecraftforge.forgespi.language.IModFileInfo manifestParser(net.minecraftforge.forgespi.locating.IModFile a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#manifestParser(Lnet/minecraftforge/forgespi/locating/IModFile;)Lnet/minecraftforge/forgespi/language/IModFileInfo;");
    }
    public AbstractModProvider() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#<init>()V");
    }

    /**
     * 上游包内 record {@code AbstractModProvider.DefaultModFileInfo}：一个模组文件的默认元数据视图
     * （{@code mod} + {@code license} + {@code configurable}）。所有方法按上游字节码逐条实现（多为常量/透传）。
     */
    record DefaultModFileInfo(net.minecraftforge.forgespi.locating.IModFile mod, String license,
            net.minecraftforge.forgespi.language.IConfigurable configurable)
            implements net.minecraftforge.forgespi.language.IModFileInfo, net.minecraftforge.forgespi.language.IConfigurable {

        @Override
        public java.util.Optional<Object> getConfigElement(String... path) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.List<Object> getConfigList(String... path) {
            return null;
        }

        @Override
        public java.util.List<net.minecraftforge.forgespi.language.IModInfo> getMods() {
            return java.util.Collections.emptyList();
        }

        @Override
        public java.util.List<net.minecraftforge.forgespi.language.IModFileInfo.LanguageSpec> requiredLanguageLoaders() {
            return java.util.Collections.emptyList();
        }

        @Override
        public boolean showAsResourcePack() {
            return false;
        }

        @Override
        public java.util.Map<String, Object> getFileProperties() {
            return java.util.Collections.emptyMap();
        }

        @Override
        public String getLicense() {
            return license;
        }

        @Override
        public net.minecraftforge.forgespi.locating.IModFile getFile() {
            return mod;
        }

        @Override
        public net.minecraftforge.forgespi.language.IConfigurable getConfig() {
            return configurable;
        }

        @Override
        public String moduleName() {
            return mod.getSecureJar().name();
        }

        @Override
        public String versionString() {
            return null;
        }

        @Override
        public java.util.List<String> usesServices() {
            return null;
        }

        @Override
        public String toString() {
            return "Mod File: " + mod.getFilePath();
        }
    }
}
