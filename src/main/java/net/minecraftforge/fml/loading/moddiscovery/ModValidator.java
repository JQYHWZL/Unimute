package net.minecraftforge.fml.loading.moddiscovery;

import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.jarhandling.SecureJar;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.fml.loading.EarlyLoadingException;
import net.minecraftforge.fml.loading.LoadingModList;

/**
 * 上游 fmlloader 47.4.28 的 {@code ModValidator}：两阶段校验（文件有效性 + 语言/排序）。
 *
 * <p>构造器与资源视图按上游实现；{@code stage1Validation} / {@code stage2Validation} 依赖
 * {@code ModFile#getProvider()#isValid}、{@code ModSorter}、{@code LoadingModList} 的装配链，
 * 本宿主没有那几条链，按口径带码拒绝。
 */
public class ModValidator {

    private final Map<IModFile.Type, List<ModFile>> modFiles;
    private final List<ModFile> candidatePlugins;
    private final List<ModFile> candidateMods;
    private final List<ModFile> gameLibraries;
    private LoadingModList loadingModList;
    private final List<IModFile> brokenFiles;
    private final List<EarlyLoadingException.ExceptionData> discoveryErrorData;

    public ModValidator(Map<IModFile.Type, List<ModFile>> modFiles, List<IModFileInfo> brokenFiles,
            List<EarlyLoadingException.ExceptionData> discoveryErrorData) {
        this.modFiles = modFiles;
        this.candidateMods = lst(modFiles.get(IModFile.Type.MOD));
        this.candidateMods.addAll(lst(modFiles.get(IModFile.Type.GAMELIBRARY)));
        this.gameLibraries = lst(modFiles.get(IModFile.Type.GAMELIBRARY));
        this.candidateMods.addAll(this.gameLibraries);
        this.candidatePlugins = lst(modFiles.get(IModFile.Type.LANGPROVIDER));
        this.candidatePlugins.addAll(lst(modFiles.get(IModFile.Type.LIBRARY)));
        this.discoveryErrorData = discoveryErrorData;
        this.brokenFiles = new ArrayList<>();
        for (IModFileInfo info : brokenFiles) {
            this.brokenFiles.add(info.getFile());
        }
    }

    private static List<ModFile> lst(List<ModFile> files) {
        return files == null ? new ArrayList<>() : new ArrayList<>(files);
    }

    public void stage1Validation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModValidator.stage1Validation：依赖 ModFile#getProvider()#isValid 与 identifyMods，本宿主没有那条链");
    }

    public ITransformationService.Resource getPluginResources() {
        return new ITransformationService.Resource(IModuleLayerManager.Layer.PLUGIN,
                candidatePlugins.stream().map(IModFile::getSecureJar).toList());
    }

    public ITransformationService.Resource getModResources() {
        ArrayList<SecureJar> mods = new ArrayList<>();
        if (loadingModList != null) {
            for (ModFileInfo info : loadingModList.getModFiles()) {
                mods.add(info.getFile().getSecureJar());
            }
        }
        for (ModFile lib : gameLibraries) {
            SecureJar jar = lib.getSecureJar();
            if (mods.contains(jar)) {
                continue;
            }
            mods.add(jar);
        }
        return new ITransformationService.Resource(IModuleLayerManager.Layer.GAME, mods);
    }

    public BackgroundScanHandler stage2Validation() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " ModValidator.stage2Validation：本宿主没有 ModSorter/LoadingModList 装配链");
    }
    // region forge1211gen2 net/minecraftforge/fml/loading/moddiscovery/ModValidator
    public ModValidator(java.util.Map a0, java.util.List a1, java.util.List a2, java.util.List a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModValidator#<init>(Ljava/util/Map;Ljava/util/List;Ljava/util/List;Ljava/util/List;)V");
    }
    // endregion forge1211gen2
}
