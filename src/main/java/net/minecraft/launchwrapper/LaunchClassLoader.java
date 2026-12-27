package net.minecraft.launchwrapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.security.SecureClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Manifest;

/**
 * launchwrapper 的类加载器：在 {@link URLClassLoader} 之上挂一条字节码变换链。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}。模组侧对它的引用面（按上游 0.8.5 的
 * {@code MixinServiceLaunchWrapper} / {@code MixinPlatformAgentFMLLegacy} 的实际调用点取的）是：
 * {@code registerTransformer}、{@code addClassLoaderExclusion}、{@code addTransformerExclusion}、
 * {@code getClassBytes}、{@code findClass}、{@code getResourceAsStream}、{@code getSources}、
 * {@code getTransformers}，外加静态字段 {@code Launch.classLoader} 的类型依赖。
 *
 * <h2>已实现（行为是真实语义，不是桩）</h2>
 * <ul>
 *   <li>变换链：{@link #registerTransformer(String)} 实例化并按注册顺序执行
 *       {@link IClassTransformer#transform}，返回 {@code null} 的变换器不改字节（与上游一致）；</li>
 *   <li>排除集：{@link #addClassLoaderExclusion} / {@link #addTransformerExclusion} 按前缀生效，
 *       命中前缀的类既不进变换链、也不被本加载器定义（与上游一致）；</li>
 *   <li>{@link #getClassBytes(String)}：从 {@code sources} 读字节，读不到返回 {@code null}
 *       （上游用它区分「类不在磁盘上」与「类坏了」）；</li>
 *   <li>{@link #findClass(String)}：先取字节、再过变换链、再 {@code defineClass}；</li>
 *   <li>{@link #getSources()} / {@link #getTransformers()}：返回只读视图。</li>
 * </ul>
 *
 * <h2>未实现（上游有、我们没有，调用即错，不返回假值）</h2>
 * <ul>
 *   <li>签名校验与包 {@code Manifest} 缓存（{@code packageManifests} / {@code verifySignatures}）：
 *       上游用它们给 {@code Package} 挂元数据。我们不做签名校验，故不声明也不静默当作「已校验」；</li>
 *   <li>{@code clearNegativeCacheFor(Set)}、{@code isClassLoaded}：上游内部记账用，
 *       当前没有模组引用点，声明成拒绝桩而不是给一个「总是 false」的假答案。</li>
 * </ul>
 *
 * <p><b>为什么这些必须是真的而不是桩：</b>{@code LaunchClassLoader} 是模组实例化变换器的入口。
 * 一个「能加载但不变换」的假类加载器会让所有 mixin 静默失效——玩家看到功能缺失却没有任何报错，
 * 这比直接抛异常难查得多。
 */
public class LaunchClassLoader extends URLClassLoader {

    /** 上游同名常量：读类字节时的缓冲区大小。 */
    public static final int BUFFER_SIZE = 1 << 12;

    private final List<URL> sources = new ArrayList<>();
    private final List<IClassTransformer> transformers = new ArrayList<>();
    private final Set<String> classLoaderExclusions = new HashSet<>();
    private final Set<String> transformerExclusions = new HashSet<>();
    private final Set<String> invalidClasses = new HashSet<>();
    private final Map<String, Class<?>> cachedClasses = new HashMap<>();

    /**
     * @param sources 搜索路径；上游允许空数组（此时只能读父加载器的资源）
     */
    public LaunchClassLoader(URL[] sources) {
        super(sources, LaunchClassLoader.class.getClassLoader());
        Collections.addAll(this.sources, sources);
    }

    /** 上游 {@code addURL} 除了加路径还要记账，否则 {@link #getSources()} 与 {@link #getClassBytes} 会看不见它。 */
    @Override
    public void addURL(URL url) {
        super.addURL(url);
        this.sources.add(url);
    }

    /** 上游 {@code getSources()}：返回只读视图，调用方改不动我们的搜索路径。 */
    public List<URL> getSources() {
        return Collections.unmodifiableList(this.sources);
    }

    /** 上游 {@code getTransformers()}：返回**可变**列表——上游允许外部直接往里塞变换器实例。 */
    public List<IClassTransformer> getTransformers() {
        return this.transformers;
    }

    /**
     * 按类名实例化一个变换器并注册。
     *
     * <p>上游对「不是 {@link IClassTransformer}」这件事抛 {@code ClassCastException}；我们对同一种错误
     * 抛 {@link IllegalArgumentException} 并带上类名——两者的共同点是都**不静默忽略**，
     * 因为被忽略的变换器等于半个模组没生效。
     *
     * @param transformerClassName 变换器类名（点分形态）
     */
    public void registerTransformer(String transformerClassName) {
        try {
            Class<?> type = Class.forName(transformerClassName, true, this);
            if (!IClassTransformer.class.isAssignableFrom(type)) {
                throw new IllegalArgumentException(
                        "launchwrapper transformer " + transformerClassName + " 不实现 "
                                + IClassTransformer.class.getName());
            }
            this.transformers.add((IClassTransformer) type.getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(
                    "launchwrapper 无法实例化变换器 " + transformerClassName + "：" + error, error);
        }
    }

    /** 上游 {@code addClassLoaderExclusion}：命中前缀的类交给父加载器，本加载器既不读也不变换。 */
    public void addClassLoaderExclusion(String toExclude) {
        this.classLoaderExclusions.add(toExclude);
    }

    /** 上游 {@code addTransformerExclusion}：命中前缀的类照常由本加载器定义，但不进变换链。 */
    public void addTransformerExclusion(String toExclude) {
        this.transformerExclusions.add(toExclude);
    }

    /**
     * 上游 {@code getClassBytes}：只读字节，不过变换链。
     *
     * @return 读不到返回 {@code null}（上游用 {@code null} 表示「这个类不在源上」，不是错误）
     * @throws IOException 源存在但读失败——这种情况必须抛，否则会把「我们读坏了」当成「类不存在」
     */
    public byte[] getClassBytes(String name) throws IOException {
        return readClassBytes(name).orElse(null);
    }

    /**
     * 「有没有这个类」与「读得出来吗」两件事分开：前者答 {@code Optional.empty()}（上游用 {@code null}
     * 表示「源上没有这个类」，那是合法答案），后者直接抛 {@link IOException}（源在、但读坏了——这种
     * 绝不能折成「类不存在」，否则我们读坏的账会记到模组头上）。
     */
    private Optional<byte[]> readClassBytes(String name) throws IOException {
        String resource = name.replace('.', '/') + ".class";
        try (InputStream stream = super.getResourceAsStream(resource)) {
            return stream == null ? Optional.empty() : Optional.of(readFully(stream));
        }
    }

    /** 把一条流读干；读失败抛 {@link IOException}（由调用方那一层区分「没有」与「读坏了」）。 */
    private static byte[] readFully(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int read = stream.read(buffer);
        while (read != -1) {
            out.write(buffer, 0, read);
            read = stream.read(buffer);
        }
        return out.toByteArray();
    }

    /** 上游 {@code getClassBytes(name, false)} 的等价物在 {@link #getClassBytes(String)}；这里是过链版本。 */
    public byte[] getClassBytes(String name, boolean runTransformers) throws IOException {
        byte[] bytes = getClassBytes(name);
        if (!runTransformers || bytes == null) {
            return bytes;
        }
        return applyTransformers(name.replace('.', '/'), name.replace('.', '/'), bytes);
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        if (isExcluded(this.classLoaderExclusions, name)) {
            throw new ClassNotFoundException(name + "（命中 classLoaderExclusion，交父加载器）");
        }
        byte[] bytes;
        try {
            bytes = getClassBytes(name);
        } catch (IOException error) {
            throw new ClassNotFoundException(name + "（读字节失败）", error);
        }
        if (bytes == null) {
            this.invalidClasses.add(name);
            throw new ClassNotFoundException(name + "（源里没有这个类）");
        }
        byte[] transformed = isExcluded(this.transformerExclusions, name)
                ? bytes
                : applyTransformers(name.replace('.', '/'), name.replace('.', '/'), bytes);
        Class<?> defined = defineClass(name, transformed, 0, transformed.length);
        this.cachedClasses.put(name, defined);
        return defined;
    }

    /** 上游唯一的重载入口：{@link SecureClassLoader} 允许在这里保护包。我们按 {@code definePackage} 的默认路径走。 */
    @Override
    protected Package definePackage(String name, Manifest manifest, URL url) {
        return super.definePackage(name, manifest, url);
    }

    /**
     * 过变换链。上游按注册顺序逐个调用，返回 {@code null} 视为「不改」，非 {@code null} 则替换。
     *
     * @return 变换后的字节；没有任何变换器改动时返回入参本身
     */
    public byte[] applyTransformers(String name, String transformedName, byte[] basicClass) {
        byte[] current = basicClass;
        for (IClassTransformer transformer : this.transformers) {
            byte[] result = transformer.transform(name, transformedName, current);
            if (result != null) {
                current = result;
            }
        }
        return current;
    }

    private static boolean isExcluded(Set<String> exclusions, String name) {
        for (String prefix : exclusions) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 上游 {@code clearNegativeCacheFor}：清掉「这个类不存在」的记账。
     *
     * <p>上游用它在运行期补上新路径后重试；我们没有负缓存参与判定，所以这里如实抛拒绝，
     * 而不是给一个「清了个寂寞」的静默成功——静默成功会让调用方以为重试有效。
     *
     * @throws UnsupportedOperationException 恒抛（本实现没有负缓存）
     */
    public void clearNegativeCacheFor(Set<String> classNames) {
        throw new UnsupportedOperationException(
                "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraft.launchwrapper.LaunchClassLoader"
                        + " member=clearNegativeCacheFor(Ljava/util/Set;)V capability=no-negative-cache");
    }

    /**
     * 上游 {@code isClassLoaded}：判定这个类是否已经由本加载器定义过。
     *
     * @throws UnsupportedOperationException 恒抛——我们不维护这份账，给 false 就是假值
     */
    public boolean isClassLoaded(String name) {
        throw new UnsupportedOperationException(
                "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraft.launchwrapper.LaunchClassLoader"
                        + " member=isClassLoaded(Ljava/lang/String;)Z capability=no-loaded-index");
    }
    /**
     * 上游 {@code clearNegativeEntries}：把一批类名从「确认不存在」记账里移除，使它们下次可重新加载。
     */
    public void clearNegativeEntries(Set<String> classNames) {
        this.invalidClasses.removeAll(classNames);
    }
}
