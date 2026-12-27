package net.minecraftforge.srgutils;


/**
 * <p>upstream: net.minecraftforge:srgutils:0.5.6（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import net.minecraftforge.srgutils.IMappingFile;
import net.minecraftforge.srgutils.InternalUtils;

public interface INamedMappingFile {
    public static INamedMappingFile load(File path) throws IOException {
        try (FileInputStream in = new FileInputStream(path);){
            INamedMappingFile iNamedMappingFile = INamedMappingFile.load(in);
            return iNamedMappingFile;
        }
    }

    public static INamedMappingFile load(InputStream in) throws IOException {
        return InternalUtils.loadNamed(in);
    }

    public List<String> getNames();

    public IMappingFile getMap(String var1, String var2);

    default public void write(Path path, IMappingFile.Format format) throws IOException {
        this.write(path, format, this.getNames().toArray(new String[this.getNames().size()]));
    }

    public void write(Path var1, IMappingFile.Format var2, String ... var3) throws IOException;
}

