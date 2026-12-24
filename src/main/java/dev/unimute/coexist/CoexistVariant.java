package dev.unimute.coexist;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 同一间房里的一个加载器变体：它带的类、它导出为 API 的类、它产出的输出。
 *
 * @param variantId   变体标识（同一间房内唯一；输出与见证里点名用）
 * @param loaderFlavor 来源格式（{@code fabric} / {@code forge} / {@code neoforge} 等，只做记录）
 * @param artifact    制品文件名
 * @param classes     该变体的类字节：内部名或点分名 → 字节
 * @param apiClasses  该变体导出的 API 类（其他变体可经房间共享 API 索引解析）
 * @param outputs     该变体产出的输出（进同一张表、同一个闸门）
 */
public record CoexistVariant(
        String variantId,
        String loaderFlavor,
        String artifact,
        Map<String, byte[]> classes,
        Set<String> apiClasses,
        List<OutputClaim> outputs) {

    public CoexistVariant {
        variantId = CoexistKeys.requireText(variantId, "variant.variantId");
        loaderFlavor = CoexistKeys.requireText(loaderFlavor, "variant.loaderFlavor");
        artifact = CoexistKeys.requireText(artifact, "variant.artifact");
        classes = Map.copyOf(classes);
        apiClasses = Set.copyOf(apiClasses);
        outputs = List.copyOf(outputs);
    }

    /** 规范化后的 API 类名集合（内部名）。 */
    public Set<String> normalizedApiClasses() {
        Set<String> normalized = new TreeSet<>();
        for (String apiClass : apiClasses) {
            normalized.add(CoexistKeys.normalizeClass(apiClass));
        }
        return Set.copyOf(normalized);
    }

    /** 规范化后的类表（内部名 → 字节）：点分名与内部名归一成同一个键。 */
    public Map<String, byte[]> normalizedClasses() {
        Map<String, byte[]> normalized = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
            normalized.put(CoexistKeys.normalizeClass(entry.getKey()), entry.getValue());
        }
        return Map.copyOf(normalized);
    }
}
