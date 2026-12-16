package net.fabricmc.loader.language;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.language.LanguageAdapterException}。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/language/LanguageAdapterException.java
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 里同名文件（jar sha256 见
 * {@code tools/classgate/upstream/manifest.tsv} 的 {@code fabric-loader-0.15.11} 行）。
 * 上游把它标了 {@code @Deprecated}——旧的 {@code net.fabricmc.loader.language} 一族已被
 * {@code net.fabricmc.loader.api.LanguageAdapter} 取代，但 {@code fabric-language-kotlin} 这类制品
 * 仍按老包名链接，所以类型必须存在。
 *
 * <p>已实现：两条构造。未实现成员：无。父类按上游是 {@link Exception}（受检），
 * 不是 {@code RuntimeException}——模组会写 {@code catch (LanguageAdapterException e)}，
 * 继承关系改了会让那段 {@code catch} 变成不可达代码而编译不过。
 */
@SuppressWarnings("serial")
@Deprecated
public class LanguageAdapterException extends Exception {

    public LanguageAdapterException(String s) {
        super(s);
    }

    public LanguageAdapterException(String s, Throwable t) {
        super(s, t);
    }
}
