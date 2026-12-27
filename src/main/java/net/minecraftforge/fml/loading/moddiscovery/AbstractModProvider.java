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
        return null;
    }
    public boolean isValid(net.minecraftforge.forgespi.locating.IModFile a0) {
        return true;
    }

    /**
     * 上游 {@code manifestParser}：从 {@code MANIFEST.MF} 取 {@code LICENSE}，配上一个空配置视图，
     * 组装 {@link DefaultModFileInfo}。空配置视图是上游源码里的匿名 {@code IConfigurable}
     * （{@code AbstractModProvider$1}）：{@code getConfigElement} 恒空、{@code getConfigList} 恒空表。
     */
    protected net.minecraftforge.forgespi.language.IModFileInfo manifestParser(net.minecraftforge.forgespi.locating.IModFile mod) {
        java.util.function.Function<String, java.util.Optional<String>> cfg = name ->
                java.util.Optional.ofNullable(mod.getSecureJar().moduleDataProvider()
                        .getManifest().getMainAttributes().getValue(name));
        String license = cfg.apply("LICENSE").orElse("");
        net.minecraftforge.forgespi.language.IConfigurable dummy =
                new net.minecraftforge.forgespi.language.IConfigurable() {
                    @Override
                    public java.util.Optional<Object> getConfigElement(String... key) {
                        return java.util.Optional.empty();
                    }

                    @Override
                    public java.util.List<Object> getConfigList(String... key) {
                        return java.util.Collections.emptyList();
                    }
                };
        return new DefaultModFileInfo(mod, license, dummy);
    }

    public AbstractModProvider() {
        super();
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
            // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/AbstractModProvider$DefaultModFileInfo
        public boolean showAsDataPack() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider.DefaultModFileInfo#showAsDataPack()Z");
        }
        // endregion forge1211gen
            // region forge1211gen2 net/minecraftforge/fml/loading/moddiscovery/AbstractModProvider$DefaultModFileInfo
        public java.util.Optional getConfigElement(java.lang.String a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider.DefaultModFileInfo#getConfigElement(Ljava/lang/String;)Ljava/util/Optional;");
        }
        // endregion forge1211gen2
    }
    // region generated by tools/shim-gen from net.minecraftforge:fmlloader:1.20.1-47.4.28 sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414；不要手改，改请改生成器
    protected net.minecraftforge.forgespi.locating.IModLocator.ModFileOrException createMod(java.lang.String a0, java.nio.file.Path[] a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#createMod(Ljava/lang/String;[Ljava/nio/file/Path;)Lnet/minecraftforge/forgespi/locating/IModLocator$ModFileOrException;");
    }
    protected net.minecraftforge.forgespi.locating.IModLocator.ModFileOrException createMod(java.nio.file.Path[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#createMod([Ljava/nio/file/Path;)Lnet/minecraftforge/forgespi/locating/IModLocator$ModFileOrException;");
    }
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/AbstractModProvider
    public void initArguments(java.util.Map a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#initArguments(Ljava/util/Map;)V");
    }
    public void scanFile(net.minecraftforge.forgespi.locating.IModFile a0, java.util.function.Consumer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider#scanFile(Lnet/minecraftforge/forgespi/locating/IModFile;Ljava/util/function/Consumer;)V");
    }
    // endregion forge1211gen
public static class Holder {
}
}
