package net.fabricmc.loader.util;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.util.UrlConversionException}：
 * URL 转 Path 失败时抛出的受检异常。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——父类 {@code java.lang.Exception}，
 * 四个公开构造器（无参 / 消息 / 原因 / 消息+原因），无其它成员。
 *
 * <p>实现情况：四个构造器全部转发 {@code Exception} 的对应重载。
 */
@Deprecated
public class UrlConversionException extends Exception {

    private static final long serialVersionUID = 1L;

    public UrlConversionException() {
        super();
    }

    public UrlConversionException(String message) {
        super(message);
    }

    public UrlConversionException(Throwable cause) {
        super(cause);
    }

    public UrlConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
