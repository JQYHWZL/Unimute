package net.fabricmc.loader;

import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.metadata.LoaderModMetadata;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.ModContainer}（根包旧 API，
 * 上游标了 {@code @Deprecated}「用 {@code api.ModContainer} 代替」）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/ModContainer.java（根包旧 API）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照 + {@code javap -p} 成员表：
 * 抽象类，继承 {@link net.fabricmc.loader.api.ModContainer}；成员为 {@link #getInfo()}（public abstract）、
 * {@link #getCodeSourcePaths()}（protected abstract）、{@link #getOriginUrl()}（public，唯一有实现的）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #getOriginUrl()}：<b>实现</b>，语义与上游一致——取 {@code getCodeSourcePaths()} 的第一条
 *       转成 URL。上游走 {@code net.fabricmc.loader.impl.util.UrlUtil.asUrl(Path)}，那个工具类的实现就是
 *       {@code path.toUri().toURL()}（源码 {@code UrlUtil.java:64-66}），这里直接写同一行，不为它再造一个
 *       {@code impl.util} 类。空列表与 {@code MalformedURLException} 的处置也照上游：
 *       前者抛 {@code IndexOutOfBoundsException}（上游同样没做空检查），后者包成 {@link RuntimeException}。</li>
 *   <li>{@link #getInfo()}：<b>只有声明</b>（上游也是 abstract）。返回值类型 {@link LoaderModMetadata}
 *       已按上游形状提供，但没有实现类——宿主用 {@code api.metadata.ModMetadata} 那一套，
 *       造第二份旧元数据模型就是两套判据。</li>
 *   <li>{@link #getCodeSourcePaths()}：<b>只有声明</b>（上游 protected abstract）。</li>
 * </ul>
 */
@Deprecated
public abstract class ModContainer implements net.fabricmc.loader.api.ModContainer {

    public abstract LoaderModMetadata getInfo();

    protected abstract List<Path> getCodeSourcePaths();

    public URL getOriginUrl() {
        try {
            return getCodeSourcePaths().get(0).toUri().toURL();
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }
    }
}
