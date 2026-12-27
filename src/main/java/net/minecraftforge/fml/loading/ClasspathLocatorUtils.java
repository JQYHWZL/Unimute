package net.minecraftforge.fml.loading;

import com.mojang.logging.LogUtils;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.slf4j.Logger;

/**
 * 从 {@link URL} 反推所在 jar 路径（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，
 * 逐行按反编译源对齐）。
 *
 * <p>两种 URL 形态：{@code jar:<file>!/<entry>} 取最后一个 {@code !/} 之前的 URI；
 * 否则按 {@code file://} 拼出去掉尾部资源名的路径。取不到时记日志并抛
 * {@link RuntimeException}（上游同样如此，不静默返回 null）。
 */
public class ClasspathLocatorUtils {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static Path findJarPathFor(String resourceName, String jarName, URL resource) {
        try {
            Path path;
            URI uri = resource.toURI();
            if (uri.getScheme().equals("jar") && uri.getRawSchemeSpecificPart().contains("!/")) {
                int lastExcl = uri.getRawSchemeSpecificPart().lastIndexOf("!/");
                path = Paths.get(new URI(uri.getRawSchemeSpecificPart().substring(0, lastExcl)));
            } else {
                path = Paths.get(new URI("file://" + uri.getRawSchemeSpecificPart()
                        .substring(0, uri.getRawSchemeSpecificPart().length() - resourceName.length())));
            }
            return path;
        } catch (NullPointerException | URISyntaxException e) {
            LOGGER.error("Failed to find JAR for class {} - {}", resourceName, jarName);
            throw new RuntimeException("Unable to locate " + resourceName + " - " + jarName, e);
        }
    }
}
