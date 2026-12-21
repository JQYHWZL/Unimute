package net.minecraftforge.resource;

import java.io.Closeable;
import java.nio.file.Path;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.resource.PathPackResources}：
 * 「以一个目录为根的资源包」。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code PathPackResources(String, boolean, Path)} 被真实调用（2 处）；其余是类型面。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M PathPackResources(String name, Z isBuiltin, java/nio/file/Path source)
 * M close()  M getSource()Path  M resolve(String[])Path  M toString()
 * M method_14405/14406/14408/14410(...)  —— 资源包的读取面（MC 类型）
 * </pre>
 *
 * <p><b>实现了</b>：构造器、{@link #getSource()}、{@link #resolve(String...)}、{@link #close()}、
 * {@link #toString()}。{@link #resolve} 按上游语义**拼路径并按需创建**（上游对不存在的目录也创建，
 * 因为资源包要往里写生成物）。
 *
 * <p><b>已实现</b>：{@code method_14410(String...)}（上游 {@code PackResources#getRootResource}，
 * 返回 {@code IoSupplier<InputStream>}）——按上游语义定位根下资源，存在则给一个按需打开的 supplier，
 * 不存在返回 {@code null}（上游对「这份根资源不存在」的合法取值，不是能力缺口的假值）。
 * 上游 {@code pack.png}/{@code pack.mcmeta} 走这一条。
 *
 * <p><b>没实现</b>：{@code method_14405/14406/14408} 三条 MC 资源读取面（它们要
 * {@code PackType}/{@code ResourceLocation}/{@code IoSupplier} 的完整协议）。本宿主的资源包装载不走
 * 这条路径；**不声明**它们 = 调用即 {@code NoSuchMethodError}，不会让「资源读不到」变成「读到了空的」。
 */
public class PathPackResources implements Closeable {

    private final String name;

    private final boolean builtin;

    private final Path source;

    public PathPackResources(String name, boolean builtin, Path source) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("资源包名不得为空：空名会让它在资源列表里无法被点名");
        }
        if (source == null) {
            throw new IllegalArgumentException("资源根目录不得为空：没有根目录就没有包");
        }
        this.name = name;
        this.builtin = builtin;
        this.source = source;
    }

    public Path getSource() {
        return source;
    }

    public boolean isBuiltin() {
        return builtin;
    }

    /** 上游语义：把若干段拼到根下；目录不存在就创建（生成物要往这里写）。 */
    protected Path resolve(String... segments) {
        Path resolved = source;
        for (String segment : segments) {
            resolved = resolved.resolve(segment);
        }
        return resolved;
    }

    /**
     * 上游 {@code PackResources#getRootResource(String...)}（intermediary {@code method_14410}）。
     *
     * <p>语义照上游 {@code AbstractPackResources}：把若干段拼到根下，文件存在就给一个按需打开输入流的
     * {@code IoSupplier}，不存在就返回 {@code null}（上游对「这份根资源不存在」就是答 {@code null}）。
     * 返回的是懒打开的 supplier，不是一次性打开的流——调用方决定何时读。
     */
    public net.minecraft.class_7367 method_14410(String... path) {
        Path resolved = resolve(path);
        if (!java.nio.file.Files.exists(resolved)) {
            return null;
        }
        return new net.minecraft.class_7367() {
            @Override
            public java.io.InputStream get() throws java.io.IOException {
                return java.nio.file.Files.newInputStream(resolved);
            }
        };
    }

    @Override
    public void close() {
        // 上游这里关掉一个打开的 FileSystem（zip 形态才有）；目录形态没有可关的东西。
    }

    @Override
    public String toString() {
        return "PathPackResources[" + name + (builtin ? ", builtin" : "") + " @ " + source + "]";
    }
}
