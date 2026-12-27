package net.minecraftforge.fml.loading.moddiscovery;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.forgespi.coremod.ICoreModFile;

/**
 * 一个 coremod（{@code coremods/} 下的脚本文件）的视图（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28}
 * 里同名类，按反编译源对齐）。
 */
public class CoreModFile implements ICoreModFile {
    private final Path internalPath;
    private final ModFile file;
    private final String name;

    CoreModFile(String name, Path path, ModFile file) {
        this.name = name;
        this.internalPath = path;
        this.file = file;
    }

    public Reader readCoreMod() throws IOException {
        return Files.newBufferedReader(this.internalPath);
    }

    public Path getPath() {
        return this.internalPath;
    }

    public Reader getAdditionalFile(String fileName) throws IOException {
        return Files.newBufferedReader(this.file.findResource(fileName));
    }

    public String getOwnerId() {
        return this.file.getModInfos().get(0).getModId();
    }

    public String toString() {
        return "{Name: " + this.name + ", Owner: " + this.getOwnerId() + " @ " + this.getPath() + "}";
    }
}
