package net.minecraftforge.fml.loading;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.slf4j.Logger;

/**
 * 模组文件去重与重名检测（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>同一个 modId 出现多份时按版本取最新的一份；同一 id 的重复声明 / 重复库报
 * {@link EarlyLoadingException}（与上游同样的 i18n 键与错误数据）。
 */
public class UniqueModListBuilder {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final List<ModFile> modFiles;

    public UniqueModListBuilder(List<ModFile> modFiles) {
        this.modFiles = modFiles;
    }

    public UniqueModListData buildUniqueList() {
        Map<String, List<ModFile>> modFilesByFirstId = this.modFiles.stream()
                .filter(mf -> mf.getModFileInfo() != null)
                .collect(Collectors.groupingBy(UniqueModListBuilder::getModId));
        Map<String, List<ModFile>> libFilesWithVersionByModuleName = this.modFiles.stream()
                .filter(mf -> mf.getModFileInfo() == null)
                .collect(Collectors.groupingBy(UniqueModListBuilder::getModId));
        List<ModFile> uniqueModList = modFilesByFirstId.entrySet().stream()
                .map(this::selectNewestModInfo).collect(Collectors.toList());
        List<ModFile> uniqueLibListWithVersion = libFilesWithVersionByModuleName.entrySet().stream()
                .map(this::selectNewestModInfo).collect(Collectors.toList());
        Map<String, List<IModInfo>> modIds = uniqueModList.stream()
                .filter(mf -> mf.getModFileInfo() != null)
                .map(ModFile::getModInfos)
                .flatMap(Collection::stream)
                .collect(Collectors.groupingBy(IModInfo::getModId));
        Map<String, List<ModFile>> versionedLibIds = uniqueLibListWithVersion.stream()
                .map(UniqueModListBuilder::getModId)
                .collect(Collectors.toMap(Function.identity(), libFilesWithVersionByModuleName::get));
        List<String> dupedModErrors = modIds.values().stream()
                .filter(modInfos -> modInfos.size() > 1)
                .map(mods -> String.format("\tMod ID: '%s' from mod files: %s",
                        mods.get(0).getModId(),
                        mods.stream().map(modInfo -> modInfo.getOwningFile().getFile().getFileName())
                                .collect(Collectors.joining(", "))))
                .collect(Collectors.toList());
        if (!dupedModErrors.isEmpty()) {
            LOGGER.error("Found duplicate mods:\n{}", String.join("\n", dupedModErrors));
            throw new EarlyLoadingException("Duplicate mods found", null,
                    dupedModErrors.stream().map(s -> new EarlyLoadingException.ExceptionData(s)).collect(Collectors.toList()));
        }
        List<String> dupedLibErrors = versionedLibIds.values().stream()
                .filter(modFiles -> modFiles.size() > 1)
                .map(mods -> String.format("\tLibrary: '%s' from files: %s",
                        UniqueModListBuilder.getModId(mods.get(0)),
                        mods.stream().map(ModFile::getFileName).collect(Collectors.joining(", "))))
                .collect(Collectors.toList());
        if (!dupedLibErrors.isEmpty()) {
            LOGGER.error("Found duplicate plugins or libraries:\n{}", String.join("\n", dupedLibErrors));
            throw new EarlyLoadingException("Duplicate plugins or libraries found", null,
                    dupedLibErrors.stream().map(s -> new EarlyLoadingException.ExceptionData(s)).collect(Collectors.toList()));
        }
        Map<String, List<ModFile>> uniqueModFilesByFirstId = uniqueModList.stream()
                .collect(Collectors.groupingBy(UniqueModListBuilder::getModId));
        ArrayList<ModFile> loadedList = new ArrayList<>();
        loadedList.addAll(uniqueModList);
        loadedList.addAll(uniqueLibListWithVersion);
        return new UniqueModListData(loadedList, uniqueModFilesByFirstId);
    }

    private ModFile selectNewestModInfo(Map.Entry<String, List<ModFile>> fullList) {
        List<ModFile> modInfoList = fullList.getValue();
        if (modInfoList.size() > 1) {
            LOGGER.debug("Found {} mods for first modid {}, selecting most recent based on version data",
                    modInfoList.size(), fullList.getKey());
            modInfoList.sort(Comparator.comparing(this::getVersion).reversed());
            LOGGER.debug("Selected file {} for modid {} with version {}",
                    modInfoList.get(0).getFileName(), fullList.getKey(), this.getVersion(modInfoList.get(0)));
        }
        return modInfoList.get(0);
    }

    private ArtifactVersion getVersion(ModFile mf) {
        if (mf.getModFileInfo() == null || mf.getModInfos() == null || mf.getModInfos().isEmpty()) {
            return mf.getJarVersion();
        }
        return mf.getModInfos().get(0).getVersion();
    }

    private static String getModId(ModFile modFile) {
        IModFileInfo fileInfo = modFile.getModFileInfo();
        if (fileInfo == null || fileInfo.getMods().isEmpty()) {
            return modFile.getSecureJar().name();
        }
        return fileInfo.moduleName();
    }

    /**
     * 上游 {@code UniqueModListBuilder.UniqueModListData}（record）：去重后的模组文件表 +
     * 「按第一个 modId 分组」的索引表。纯数据。
     */
    public record UniqueModListData(java.util.List<ModFile> modFiles,
            java.util.Map<String, java.util.List<ModFile>> modFilesByFirstId) {
    }
}
