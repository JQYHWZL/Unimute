package net.fabricmc.loader.metadata;

import java.util.Collection;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.metadata.ModMetadata;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.metadata.LoaderModMetadata}
 * （根包旧 API，上游标了 {@code @Deprecated}「用 {@code api.metadata.ModMetadata} 代替」）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/metadata/LoaderModMetadata.java
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 同名文件逐行对照——继承
 * {@link ModMetadata}，另加三个成员：{@link #loadsInEnvironment(EnvType)}、
 * {@link #getEntrypoints(String)}、{@link #getEntrypointKeys()}。
 *
 * <p>已实现：三个成员的声明 + 继承来的全部 {@link ModMetadata} 面。未实现成员：无实现类——
 * 旧元数据对象（{@code LoaderModMetadata}）在我们的宿主里没有对应物：宿主用的是
 * {@link ModMetadata} 那一套（{@code dev.unimute.host.FabricModIndex}），再造一份旧模型就是两套元数据判据。
 * 模组若真按旧接口取值，会在拿到实例的那一步就失败（{@link net.fabricmc.loader.ModContainer#getInfo()}
 * 的提供方不存在），而不是拿到一个空集合。
 */
@Deprecated
public interface LoaderModMetadata extends ModMetadata {

    boolean loadsInEnvironment(EnvType type);

    List<? extends EntrypointMetadata> getEntrypoints(String type);

    Collection<String> getEntrypointKeys();
}
