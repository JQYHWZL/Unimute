package net.fabricmc.loader;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.DependencyException}（根包旧 API，
 * 上游标了 {@code @Deprecated}「内部 API，勿用」）。
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照——父类 {@link RuntimeException}，
 * 五条构造：无参、{@code (String)}、{@code (String, Throwable)}、{@code (Throwable)}、
 * {@code (String, Throwable, boolean, boolean)}（最后一条上游转发给 {@code RuntimeException} 的四参构造，
 * 保留抑制开关与可写栈的语义）。
 *
 * <p>已实现：五条构造。未实现成员：无。
 *
 * <p>为什么它还在公开面上：上游把它放在<b>根包</b>（不是 {@code api} 包），旧模组按这个名字 {@code catch}；
 * 少一条构造就是运行期 {@code NoSuchMethodError}，而报错会指向模组。
 */
@Deprecated
@SuppressWarnings("serial")
public class DependencyException extends RuntimeException {

    public DependencyException() {
    }

    public DependencyException(String message) {
        super(message);
    }

    public DependencyException(String message, Throwable cause) {
        super(message, cause);
    }

    public DependencyException(Throwable cause) {
        super(cause);
    }

    public DependencyException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }
}
