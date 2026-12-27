package net.fabricmc.loader.util;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.util.UrlUtil}：URL → Path。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p -c}——一个私有构造器与静态
 * {@code asPath(URL)}。上游实现是「{@code Paths.get(url.toURI())}，{@code URISyntaxException}
 * 包成内部 {@code WrappedException}，再由公开的 {@code asPath} 折成 {@link UrlConversionException}」；
 * 这里的字节行为等价于同一条：语法坏就带因抛 {@link UrlConversionException}，不返回替代路径。
 *
 * <p>实现情况：{@code asPath} 已实现；无未实现成员。
 */
@Deprecated
public final class UrlUtil {

    private UrlUtil() {
    }

    public static Path asPath(URL url) throws UrlConversionException {
        try {
            return Paths.get(url.toURI());
        } catch (URISyntaxException e) {
            throw new UrlConversionException(e);
        }
    }
}
