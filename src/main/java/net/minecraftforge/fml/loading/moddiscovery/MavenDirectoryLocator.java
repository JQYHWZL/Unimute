package net.minecraftforge.fml.loading.moddiscovery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.MavenCoordinateResolver;

/**
 * {@code mavenRoots}/{@code mods} 参数指定的 Maven 库定位器（对标
 * {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public class MavenDirectoryLocator extends AbstractJarFileModLocator {
    private List<Path> modCoords;

    @Override
    public Stream scanCandidates() {
        return this.modCoords.stream();
    }

    public String name() {
        return "maven libs";
    }

    public String toString() {
        return "{Maven Directory locator for mods " + this.modCoords + "}";
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void initArguments(Map arguments) {
        List mavenRoots = (List) arguments.get("mavenRoots");
        List<Path> mavenRootPaths = (List<Path>) mavenRoots.stream()
                .map(n -> FMLPaths.GAMEDIR.get().resolve((String) n))
                .collect(Collectors.toList());
        List mods = (List) arguments.get("mods");
        List listedMods = ModListHandler.processModLists((List) arguments.get("modLists"), mavenRootPaths);
        List localModCoords = (List) Stream.concat(mods.stream(), listedMods.stream())
                .map(o -> MavenCoordinateResolver.get((String) o))
                .collect(Collectors.toList());
        this.modCoords = (List<Path>) localModCoords.stream()
                .map(mc -> mavenRootPaths.stream()
                        .map(root -> root.resolve((Path) mc))
                        .filter(Files::exists)
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Failed to locate requested mod coordinate " + mc)))
                .collect(Collectors.toList());
    }
}
