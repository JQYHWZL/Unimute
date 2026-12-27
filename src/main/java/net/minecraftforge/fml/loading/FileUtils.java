package net.minecraftforge.fml.loading;

import java.io.File;
import java.nio.file.Path;

/**
 * 文件名小工具（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，逐方法按反编译源对齐）。
 *
 * <p>{@link #fileExtension(Path)}：取最后一段文件名的最后一个 {@code '.'} 之后的内容，没有点返回空串。
 * {@link #matchFileName(String, String...)}：先取最后一个路径分隔符之后的文件名，任一子串命中即真。
 */
public class FileUtils {

    public static String fileExtension(Path path) {
        String fileName = path.getFileName().toString();
        int idx = fileName.lastIndexOf('.');
        if (idx > -1) {
            return fileName.substring(idx + 1);
        }
        return "";
    }

    public static boolean matchFileName(String path, String... matches) {
        String name = path.substring(Math.min(path.lastIndexOf(File.separatorChar) + 1, path.length()));
        for (String match : matches) {
            if (!name.contains(match)) {
                continue;
            }
            return true;
        }
        return false;
    }
}
