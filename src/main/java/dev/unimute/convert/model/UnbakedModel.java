package dev.unimute.convert.model;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 一个带几何的模型：{@code assets/<ns>/models/<path>.json} 里 {@code elements} 的最小正确集。
 *
 * <p><b>为什么要有这一层</b>：原版把 {@code elements} 解析成 {@code class_1100}（{@code UnbakedModel}）
 * 这一步在运行时由原版自己完成，而我们只负责把<b>来源格式</b>的声明翻译成一份能对照的中间描述——
 * 字段集与 {@code class_1100} 的语义一一对应，但类型是我们的（原版类只重映射，不实现）。
 *
 * <p><b>哪些字段在最小正确集里</b>（对应 {@link Element} 与 {@link Face}）：
 * {@code from} / {@code to} / {@code rotation}（含 22.5° 步进与 {@code rescale}）/ {@code shade} /
 * {@code faces}（{@code uv} / {@code texture} / {@code rotation} / {@code cullface}）。
 * 其余字段（{@code tintindex}、{@code display}、{@code overrides}、{@code loaders}/{@code loader}）
 * <b>不解释但必须留痕</b>：逐项进 {@link #unsupported()}，一步都不许静默丢。
 *
 * @param identifier 规范化的模型标识符（{@code ns:path}）
 * @param parent 父模型（缺省为空：只有几何的模型本来就不带父模型）
 * @param textures 纹理槽位 → 引用；{@code #ref} 原样保留
 * @param elements 通过校验的元素，按出现顺序（顺序是原版语义的一部分：同一面后者覆盖前者）
 * @param unsupported 未解释的字段，一行一条（形如 {@code elements[2].faces.up.tintindex}）
 */
public record UnbakedModel(
        String identifier,
        java.util.Optional<String> parent,
        Map<String, String> textures,
        List<Element> elements,
        List<String> unsupported) {

    public UnbakedModel {
        requireText(identifier, "model.identifier");
        Objects.requireNonNull(parent, "model.parent 槽位不得为空；没有父模型用 Optional.empty()");
        textures = Collections.unmodifiableMap(new TreeMap<>(Objects.requireNonNull(textures, "model.textures")));
        elements = List.copyOf(Objects.requireNonNull(elements, "model.elements"));
        unsupported = List.copyOf(Objects.requireNonNull(unsupported, "model.unsupported"));
    }

    /** 一个元素：立方体 + 它的旋转与六个面的朝向。坐标是模型空间（原版 {@code -16..32}）。 */
    public record Element(
            double[] from,
            double[] to,
            java.util.Optional<Rotation> rotation,
            boolean shade,
            Map<String, Face> faces) {

        public Element {
            requireTripod(from, "element.from");
            requireTripod(to, "element.to");
            Objects.requireNonNull(rotation, "element.rotation 槽位不得为空；没有旋转用 Optional.empty()");
            faces = Collections.unmodifiableMap(new TreeMap<>(Objects.requireNonNull(faces, "element.faces")));
        }

        /** 每条边的长度都要为正：{@code from > to} 或等号在原版里会被判成畸形几何。 */
        public boolean hasNegativeSize() {
            for (int axis = 0; axis < 3; axis++) {
                if (to[axis] - from[axis] <= 0) {
                    return true;
                }
            }
            return false;
        }
    }

    /** 元素旋转：角度必须是 22.5° 的整数倍且落在 {@code -45..45}；{@code rescale} 只影响面的缩放。 */
    public record Rotation(String axis, double angle, boolean rescale, double[] origin) {
        public Rotation {
            requireText(axis, "rotation.axis");
            requireTripod(origin, "rotation.origin");
        }
    }

    /** 一个面：纹理槽位 + 可选的 uv / 自身旋转 / 剔除面。 */
    public record Face(
            String texture,
            java.util.Optional<double[]> uv,
            int rotation,
            java.util.Optional<String> cullface) {
        public Face {
            requireText(texture, "face.texture");
            uv.ifPresent(value -> {
                if (value.length != 4) {
                    throw new IllegalArgumentException("face.uv 必须是 4 个数的数组");
                }
            });
            Objects.requireNonNull(cullface, "face.cullface 槽位不得为空；没有剔除面用 Optional.empty()");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("字段不得为空: " + field);
        }
    }

    private static void requireTripod(double[] value, String field) {
        Objects.requireNonNull(value, field + " 不得为 null");
        if (value.length != 3) {
            throw new IllegalArgumentException(field + " 必须是 3 个数的数组，实际 " + value.length);
        }
    }
}
