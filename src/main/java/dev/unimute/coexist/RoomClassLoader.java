package dev.unimute.coexist;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 一间房的共享类加载器：持有全房间共享的 API 索引。
 *
 * <p>同一间房只有一个本类实例（{@link CoexistRoom#roomLoader()}）。每个加载器变体各有一个
 * {@link VariantClassLoader}（父加载器就是本类）：
 *
 * <ol>
 *   <li>宿主 API 由父加载器解析；</li>
 *   <li>任何变体导出为 API 的类进本类的共享索引，**全部变体看到同一个 Class 对象**（变体之间可经 API 互通）；</li>
 *   <li>没导出为 API 的私有类只在各自 {@link VariantClassLoader} 里定义，互不覆盖。</li>
 * </ol>
 *
 * <p>同一 API 类名被多个变体提供时，按 variantId 字典序取一个规范提供方，并用
 * {@link #providerOf(String)} 记下来（可查，不是静默）。
 */
public final class RoomClassLoader extends ClassLoader {

    private final Map<String, byte[]> sharedApi;

    private final Map<String, String> apiProviders;

    RoomClassLoader(ClassLoader parent, List<CoexistVariant> variants) {
        super("coexist-room", parent);
        Map<String, byte[]> api = new TreeMap<>();
        Map<String, String> providers = new TreeMap<>();
        List<CoexistVariant> sorted = new ArrayList<>(variants);
        sorted.sort(Comparator.comparing(CoexistVariant::variantId));
        for (CoexistVariant variant : sorted) {
            Map<String, byte[]> classes = variant.normalizedClasses();
            for (String apiClass : new TreeSet<>(variant.normalizedApiClasses())) {
                byte[] bytes = classes.get(apiClass);
                if (bytes == null) {
                    throw new IllegalArgumentException("变体 " + variant.variantId() + " 把 " + apiClass
                            + " 声明为 API 类，但它的 classes 里没有这个类的字节");
                }
                if (!api.containsKey(apiClass)) {
                    api.put(apiClass, bytes);
                    providers.put(apiClass, variant.variantId());
                }
            }
        }
        this.sharedApi = Collections.unmodifiableMap(api);
        this.apiProviders = Collections.unmodifiableMap(providers);
    }

    public boolean hasSharedApi(String internalName) {
        return sharedApi.containsKey(CoexistKeys.normalizeClass(internalName));
    }

    /** 某个共享 API 类的规范提供方变体（字典序最小的那个提供者）。 */
    public Optional<String> providerOf(String internalName) {
        return Optional.ofNullable(apiProviders.get(CoexistKeys.normalizeClass(internalName)));
    }

    public byte[] sharedApiBytes(String internalName) {
        byte[] bytes = sharedApi.get(CoexistKeys.normalizeClass(internalName));
        if (bytes == null) {
            throw new IllegalArgumentException("房间共享 API 索引里没有这个类：" + internalName);
        }
        return bytes;
    }

    /** 在房间共享加载器里定义（或取回已定义）一个共享 API 类：全部变体看到同一个 Class 对象。 */
    public Class<?> loadSharedApi(String internalName) {
        String normalized = CoexistKeys.normalizeClass(internalName);
        String binaryName = normalized.replace('/', '.');
        Class<?> loaded = findLoadedClass(binaryName);
        if (loaded != null) {
            return loaded;
        }
        byte[] bytes = sharedApi.get(normalized);
        if (bytes == null) {
            throw new NoClassDefFoundError(normalized);
        }
        return defineClass(binaryName, bytes, 0, bytes.length);
    }
}
