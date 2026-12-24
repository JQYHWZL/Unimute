package dev.unimute.coexist;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * 一个加载器变体在房间里的类加载器：父加载器是房间共享的 {@link RoomClassLoader}。
 *
 * <p>解析顺序：宿主（父加载器）→ 房间共享 API 索引（变体之间互通）→ 本变体的私有类。
 * 私有类只定义在本加载器里，所以两个变体各自的私有同名类互不覆盖。
 */
public final class VariantClassLoader extends ClassLoader {

    private final CoexistVariant variant;

    private final RoomClassLoader room;

    private final Map<String, byte[]> local;

    VariantClassLoader(RoomClassLoader room, CoexistVariant variant) {
        super("coexist-variant:" + variant.variantId(), room);
        this.room = room;
        this.variant = variant;
        Map<String, byte[]> localMap = new TreeMap<>();
        Set<String> api = variant.normalizedApiClasses();
        for (Map.Entry<String, byte[]> entry : variant.normalizedClasses().entrySet()) {
            if (!api.contains(entry.getKey())) {
                localMap.put(entry.getKey(), entry.getValue());
            }
        }
        this.local = Collections.unmodifiableMap(localMap);
    }

    public String variantId() {
        return variant.variantId();
    }

    /** 这个变体经房间共享索引能否解析到某个 API 类；返回规范提供方变体标识。 */
    public Optional<String> resolveSharedApi(String internalName) {
        return room.providerOf(internalName);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String internal = CoexistKeys.normalizeClass(name);
        if (room.hasSharedApi(internal)) {
            return room.loadSharedApi(internal);
        }
        byte[] bytes = local.get(internal);
        if (bytes == null) {
            throw new ClassNotFoundException(name);
        }
        return defineClass(name, bytes, 0, bytes.length);
    }
}
