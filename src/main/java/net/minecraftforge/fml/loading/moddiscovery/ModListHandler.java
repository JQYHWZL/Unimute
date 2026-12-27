/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading.moddiscovery;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.FileUtils;
import net.minecraftforge.fml.loading.MavenCoordinateResolver;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;

/**
 * 从 {@code *.list} 文本里读 Maven 坐标（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28}
 * 里同名类，按反编译源对齐）：逐行一条，按房间根目录查存在性，只留找到的。
 */
public class ModListHandler {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static List<String> processModLists(List<String> modListPaths, List<Path> mavenRootPaths) {
        List<String> modCoordinates = modListPaths.stream()
                .map(ModListHandler::transformPathToList)
                .flatMap(Collection::stream)
                .collect(Collectors.toList());
        List<Pair<Path, String>> localModCoords = modCoordinates.stream()
                .map(mc -> Pair.of(MavenCoordinateResolver.get(mc), mc))
                .collect(Collectors.toList());
        List<Pair<Path, String>> foundCoordinates = localModCoords.stream()
                .map(mc -> mavenRootPaths.stream()
                        .map(root -> Pair.of(root.resolve(mc.getLeft()), mc.getRight()))
                        .filter(path -> Files.exists(path.getLeft()))
                        .findFirst()
                        .orElseGet(() -> {
                            LOGGER.warn("Failed to find coordinate {}", mc);
                            return null;
                        }))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        List<String> found = foundCoordinates.stream().map(Pair::getRight).collect(Collectors.toList());
        LOGGER.debug("Found mod coordinates from lists: {}", found);
        return found;
    }

    private static List<String> transformPathToList(String path) {
        LOGGER.debug("Reading mod list {}", path);
        Path filePath = FMLPaths.GAMEDIR.get().resolve(path);
        if (!Files.exists(filePath)) {
            LOGGER.warn("Failed to find modlist file at {}", filePath);
            return Collections.emptyList();
        }
        String extension = FileUtils.fileExtension(filePath);
        if (Objects.equals("list", extension)) {
            return readListFile(filePath).stream().filter(s -> !s.isEmpty()).collect(Collectors.toList());
        }
        LOGGER.warn("Failed to read unknown file list type {} for file {}", extension, filePath);
        return Collections.emptyList();
    }

    private static List<String> readListFile(Path filePath) {
        try {
            return Files.readAllLines(filePath);
        } catch (IOException e) {
            LOGGER.warn("Failed to read file list {}", filePath, e);
            return Collections.emptyList();
        }
    }
}
