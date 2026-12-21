package net.fabricmc.loader.util.version;

/**
 * 上游 {@code fabric-loader 0.15.11 / 0.20.1} 的
 * {@code net.fabricmc.loader.util.version.VersionParsingException}：版本串解析失败。
 *
 * <h2>为什么这个类必须存在</h2>
 *
 * <p>上游 {@code net.fabricmc.loader.api.VersionParsingException} 的父类就是它（{@code javap}:
 * {@code public class net.fabricmc.loader.api.VersionParsingException extends
 * net.fabricmc.loader.util.version.VersionParsingException}）。模组按 {@code util} 那一档写
 * {@code catch (VersionParsingException)} 时，字节码里检查的是这个名字；我们没有这个类，
 * 那条 catch 在我们的运行期抓不到（异常会一路穿出去，症状是「模组崩了」而不是「模组读懂了版本不对」）。
 *
 * <p>四个构造器逐字对齐上游，没有未实现成员。
 */
public class VersionParsingException extends Exception {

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
