/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading;

import com.mojang.logging.LogUtils;
import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.util.ServiceLoaderUtils;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraftforge.fml.loading.moddiscovery.ExplodedDirectoryLocator;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;
import org.slf4j.Logger;

/**
 * 语言加载器（{@code javafml}/{@code kotlinfml} 这类）的发现与版本匹配（对标
 * {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public class LanguageLoadingProvider {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final List<IModLanguageProvider> languageProviders = new ArrayList<>();
    private final ServiceLoader<IModLanguageProvider> serviceLoader;
    private final Map<String, ModLanguageWrapper> languageProviderMap = new HashMap<>();
    private List<Path> languagePaths = new ArrayList<>();

    public void forEach(Consumer<IModLanguageProvider> consumer) {
        this.languageProviders.forEach(consumer);
    }

    public <T> Stream<T> applyForEach(Function<IModLanguageProvider, T> function) {
        return this.languageProviders.stream().map(function);
    }

    LanguageLoadingProvider() {
        ModuleLayer sl = Launcher.INSTANCE.environment().findModuleLayerManager()
                .flatMap(lm -> lm.getLayer(IModuleLayerManager.Layer.PLUGIN))
                .orElseThrow();
        this.serviceLoader = ServiceLoader.load(sl, IModLanguageProvider.class);
        this.loadLanguageProviders();
    }

    private void loadLanguageProviders() {
        LOGGER.debug("Found {} language providers",
                ServiceLoaderUtils.streamServiceLoader(() -> this.serviceLoader,
                        sce -> LOGGER.error("Problem with language loaders")).count());
        this.serviceLoader.forEach(this.languageProviders::add);
        ImmediateWindowHandler.updateProgress("Loading language providers");
        this.languageProviders.forEach(lp -> {
            Path lpPath;
            try {
                lpPath = Paths.get(lp.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
            } catch (URISyntaxException e) {
                throw new RuntimeException("Huh?", e);
            }
            Optional<String> implementationVersion =
                    JarVersionLookupHandler.getImplementationVersion(lp.getClass());
            String impl = implementationVersion.orElse(
                    Files.isDirectory(lpPath) ? FMLLoader.versionInfo().forgeVersion().split("\\.")[0] : null);
            if (impl == null) {
                LOGGER.error("Found unversioned language provider {}", lp.name());
                throw new RuntimeException(
                        "Failed to find implementation version for language provider " + lp.name());
            }
            LOGGER.debug("Found language provider {}, version {}", lp.name(), impl);
            ImmediateWindowHandler.updateProgress("Loaded language provider " + lp.name() + " " + impl);
            this.languageProviderMap.put(lp.name(),
                    new ModLanguageWrapper(lp, new DefaultArtifactVersion(impl)));
        });
    }

    void addForgeLanguage(Path forgePath) {
        if (!this.languageProviderMap.containsKey("javafml")) {
            LOGGER.debug("Adding forge as a language from {}", forgePath.toString());
            this.addLanguagePaths(Stream.of(forgePath));
            this.serviceLoader.reload();
            this.loadLanguageProviders();
        } else {
            LOGGER.debug("Skipping adding forge jar - javafml is already present");
        }
    }

    private void addLanguagePaths(Stream<Path> langPaths) {
        this.languageProviders.clear();
        this.languageProviderMap.clear();
    }

    public void addAdditionalLanguages(List<ModFile> modFiles) {
        if (modFiles == null) {
            return;
        }
        Stream<Path> langPaths = modFiles.stream().map(ModFile::getFilePath);
        this.addLanguagePaths(langPaths);
        this.serviceLoader.reload();
        this.loadLanguageProviders();
    }

    Stream<Path> getLibraries() {
        return this.languagePaths.stream();
    }

    public IModLanguageProvider findLanguage(ModFile mf, String modLoader, VersionRange modLoaderVersion) {
        String languageFileName =
                mf.getProvider() instanceof ExplodedDirectoryLocator ? "in-development" : mf.getFileName();
        ModLanguageWrapper mlw = this.languageProviderMap.get(modLoader);
        if (mlw == null) {
            LOGGER.error("Missing language {} version {} wanted by {}",
                    modLoader, modLoaderVersion, languageFileName);
            throw new EarlyLoadingException("Missing language " + modLoader, null,
                    Collections.singletonList(new EarlyLoadingException.ExceptionData(
                            "fml.language.missingversion", modLoader, modLoaderVersion, languageFileName, "null")));
        }
        if (!VersionSupportMatrix.testVersionSupportMatrix(modLoaderVersion, modLoader, "languageloader",
                (llid, range) -> range.containsVersion(mlw.getVersion()))) {
            LOGGER.error("Missing language {} version {} wanted by {}, found {}",
                    modLoader, modLoaderVersion, languageFileName, mlw.getVersion());
            throw new EarlyLoadingException(
                    "Missing language " + modLoader + " matching range " + modLoaderVersion
                            + " found " + mlw.getVersion(),
                    null,
                    Collections.singletonList(new EarlyLoadingException.ExceptionData(
                            "fml.language.missingversion", modLoader, modLoaderVersion, languageFileName,
                            mlw.getVersion())));
        }
        return mlw.getModLanguageProvider();
    }

    private static class ModLanguageWrapper {
        private final IModLanguageProvider modLanguageProvider;
        private final ArtifactVersion version;

        public ModLanguageWrapper(IModLanguageProvider modLanguageProvider, ArtifactVersion version) {
            this.modLanguageProvider = modLanguageProvider;
            this.version = version;
        }

        public ArtifactVersion getVersion() {
            return this.version;
        }

        public IModLanguageProvider getModLanguageProvider() {
            return this.modLanguageProvider;
        }
    }
public static class Wrapper {
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider.Wrapper#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider.Wrapper#hashCode()I");
    }
    public net.minecraftforge.forgespi.language.IModLanguageProvider service() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider.Wrapper#service()Lnet/minecraftforge/forgespi/language/IModLanguageProvider;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider.Wrapper#toString()Ljava/lang/String;");
    }
    public org.apache.maven.artifact.versioning.ArtifactVersion version() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider.Wrapper#version()Lorg/apache/maven/artifact/versioning/ArtifactVersion;");
    }
}
    // region forge1211gen2 net/minecraftforge/fml/loading/LanguageLoadingProvider
    public void reload() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LanguageLoadingProvider#reload()V");
    }
    // endregion forge1211gen2
}
