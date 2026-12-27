/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading.moddiscovery;

import cpw.mods.modlauncher.api.LamdbaExceptionUtils;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.zip.ZipFile;
import net.minecraftforge.fml.loading.StringUtils;

/**
 * 上游 fmlloader 47.4.28 的 {@code InvalidModIdentifier}：按 jar 里出现过的文件判定
 * 「这不是一个 Forge 模组」（旧 Forge 的 mcmod.info、Fabric 的 fabric.mod.json、LiteLoader、
 * OptiFine、Bukkit 的 plugin.yml）或「这不是个有效 zip」。
 */
public enum InvalidModIdentifier {
    OLDFORGE(filePresent("mcmod.info")),
    FABRIC(filePresent("fabric.mod.json")),
    LITELOADER(filePresent("litemod.json")),
    OPTIFINE(filePresent("optifine/Installer.class")),
    BUKKIT(filePresent("plugin.yml")),
    INVALIDZIP((f, zf) -> !zf.isPresent());

    private final BiPredicate<Path, Optional<ZipFile>> ident;

    InvalidModIdentifier(BiPredicate<Path, Optional<ZipFile>> identifier) {
        this.ident = identifier;
    }

    private String getReason() {
        return "fml.modloading.brokenfile." + StringUtils.toLowerCase(this.name());
    }

    public static Optional<String> identifyJarProblem(Path path) {
        Optional<ZipFile> zfo = optionalFromException(() -> new ZipFile(path.toFile()));
        Optional<String> result = Arrays.stream(values())
                .filter(i -> i.ident.test(path, zfo))
                .map(InvalidModIdentifier::getReason)
                .findAny();
        zfo.ifPresent(LamdbaExceptionUtils.rethrowConsumer(ZipFile::close));
        return result;
    }

    private static BiPredicate<Path, Optional<ZipFile>> filePresent(String filename) {
        return (f, zfo) -> zfo.map(zf -> zf.getEntry(filename) != null).orElse(false);
    }

    private static <T> Optional<T> optionalFromException(
            LamdbaExceptionUtils.Supplier_WithExceptions<T, ? extends Exception> supp) {
        try {
            return Optional.of(supp.get());
        } catch (Exception e) {
            return Optional.empty();
        }
    }
}
