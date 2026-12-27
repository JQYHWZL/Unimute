package net.minecraftforge.fml.loading;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;

/**
 * 库目录与 Maven 路径定位（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>库根目录来自系统属性 {@code libraryDirectory}（上游默认值同样是那句 nonsense 字符串，
 * 缺属性时以 {@link IllegalStateException} 拒绝）。
 */
public class LibraryFinder {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static Path libsPath;

    static Path findLibsPath() {
        if (libsPath == null
                && !Files.isDirectory(libsPath = Path.of(
                        System.getProperty("libraryDirectory", "crazysnowmannonsense/cheezwhizz")))) {
            throw new IllegalStateException("Missing libraryDirectory system property, cannot continue");
        }
        return libsPath;
    }

    static Path getForgeLibraryPath(String mcVersion, String forgeVersion, String forgeGroup) {
        Path forgePath = findLibsPath().resolve(MavenCoordinateResolver.get(
                forgeGroup, "forge", "", "universal", mcVersion + "-" + forgeVersion));
        LOGGER.debug("Found forge path {} is {}", forgePath, pathStatus(forgePath));
        return forgePath;
    }

    static String pathStatus(Path path) {
        return Files.exists(path) ? "present" : "missing";
    }

    static Path[] getMCPaths(String mcVersion, String mcpVersion, String forgeVersion, String forgeGroup,
            String type) {
        Path srgMcPath = findLibsPath().resolve(MavenCoordinateResolver.get(
                "net.minecraft", type, "", "srg", mcVersion + "-" + mcpVersion));
        Path mcExtrasPath = findLibsPath().resolve(MavenCoordinateResolver.get(
                "net.minecraft", type, "", "extra", mcVersion + "-" + mcpVersion));
        Path patchedBinariesPath = findLibsPath().resolve(MavenCoordinateResolver.get(
                forgeGroup, "forge", "", type, mcVersion + "-" + forgeVersion));
        LOGGER.debug("SRG MC at {} is {}", srgMcPath.toString(), pathStatus(srgMcPath));
        LOGGER.debug("MC Extras at {} is {}", mcExtrasPath.toString(), pathStatus(mcExtrasPath));
        LOGGER.debug("Forge patches at {} is {}", patchedBinariesPath.toString(), pathStatus(patchedBinariesPath));
        return new Path[] {patchedBinariesPath, mcExtrasPath, srgMcPath};
    }

    public static Path findPathForMaven(String group, String artifact, String extension, String classifier,
            String version) {
        return findLibsPath().resolve(MavenCoordinateResolver.get(group, artifact, extension, classifier, version));
    }

    public static Path findPathForMaven(String maven) {
        return findLibsPath().resolve(MavenCoordinateResolver.get(maven));
    }
}
