package net.fabricmc.loader.api;

/**
 * 上游 {@code fabric-loader 0.15.11 / 0.20.1} 的版本解析异常（类型由我们提供，签名与上游一致）。
 *
 * <p>父类是 {@code net.fabricmc.loader.util.version.VersionParsingException}，与上游一致
 * （{@code javap}: {@code extends net.fabricmc.loader.util.version.VersionParsingException}）。
 * 上游把这条继承关系摆在两处，是为了让模组既能按 {@code api} 那一档 catch（顺手写法），
 * 也能按 {@code util} 那一档 catch（上游自己内部用的名字）。我们照抄：两档都抓得到。
 *
 * <p>四条构造与上游同形：模组侧可能只看类型，也可能读 message；两者都在。
 */
public class VersionParsingException extends net.fabricmc.loader.util.version.VersionParsingException {

    private static final long serialVersionUID = 1L;

    public VersionParsingException() {
        super();
    }

    public VersionParsingException(Throwable cause) {
        super(cause);
    }

    public VersionParsingException(String message) {
        super(message);
    }

    public VersionParsingException(String message, Throwable cause) {
        super(message, cause);
    }
}
