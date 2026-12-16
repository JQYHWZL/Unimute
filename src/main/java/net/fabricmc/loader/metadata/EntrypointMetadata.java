package net.fabricmc.loader.metadata;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.metadata.EntrypointMetadata}
 * （根包旧 API，上游标了 {@code @Deprecated}「内部 API，勿用」）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/metadata/EntrypointMetadata.java
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照——纯接口，两个成员
 * {@link #getAdapter()}、{@link #getValue()}，无默认实现、无常量。
 *
 * <p><b>为什么要有这个类型</b>：{@link LoaderModMetadata#getEntrypoints(String)} 的返回值是
 * {@code List<? extends EntrypointMetadata>}，没有它那条签名就编译不过；而 {@link net.fabricmc.loader.ModContainer}
 * 的 {@code getInfo()} 又要 {@link LoaderModMetadata}。少一个类型，整条根包旧链就断。
 *
 * <p>已实现：两个成员的<b>声明</b>。未实现成员：无「值」可言——这两个成员由制品自己的
 * {@code fabric.mod.json} 决定，宿主目前没有把旧元数据对象暴露出去的路径，所以没有实现类。
 */
@Deprecated
public interface EntrypointMetadata {

    String getAdapter();

    String getValue();
}
