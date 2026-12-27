package net.minecraftforge.srgutils;


/**
 * <p>upstream: net.minecraftforge:srgutils:0.5.6（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import net.minecraftforge.srgutils.IMappingFile;

public interface IRenamer {
    default public String rename(IMappingFile.IPackage value) {
        return value.getMapped();
    }

    default public String rename(IMappingFile.IClass value) {
        return value.getMapped();
    }

    default public String rename(IMappingFile.IField value) {
        return value.getMapped();
    }

    default public String rename(IMappingFile.IMethod value) {
        return value.getMapped();
    }

    default public String rename(IMappingFile.IParameter value) {
        return value.getMapped();
    }
}

