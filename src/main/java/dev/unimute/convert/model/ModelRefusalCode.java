package dev.unimute.convert.model;

/**
 * 几何解析的拒绝码：**一条 element 为什么没被翻成 {@link UnbakedModel.Element}**。
 *
 * <p>粒度按「修复动作」切：作者写错坐标 / 角度 / 面键要改模型文件；我们不认识的字段不在这里
 * （那些进 {@link UnbakedModel#unsupported()}，是「我们没解释」而不是「模组写坏了」）。
 *
 * <p><b>这些码是泳道内码</b>（与 {@code inject/arg/ArgRefusalCode} 同一形态）：本阶段只做转换侧的
 * 解析与拒绝，进拒绝码表要由 `主` 在冻结批次里登记；在登记之前，报表按码聚合时它们会出现在
 * 「未登记码」那一栏——这是有意的可见性，不是遗漏。
 */
public enum ModelRefusalCode {

    /** {@code elements} 不是数组，或某个元素不是对象：形态不成立，整段几何不可读。 */
    MODEL_ELEMENTS_MALFORMED,

    /** {@code from} / {@code to} 缺失、不是 3 个数、或超出原版允许的 {@code -16..32}。 */
    MODEL_BOUNDS_INVALID,

    /** 某条边长度不为正（{@code from == to} 或 {@code from > to}）：这块几何不存在。 */
    MODEL_ELEMENT_DEGENERATE,

    /** 面的键不是六个方向之一（{@code north/south/east/west/up/down}）。 */
    MODEL_FACE_KEY_UNKNOWN,

    /** 面缺少 {@code texture}，或纹理引用不是 {@code #slot} / {@code ns:path}。 */
    MODEL_FACE_TEXTURE_INVALID,

    /** {@code uv} 不是 4 个数，或不在 {@code 0..16} 内。 */
    MODEL_UV_INVALID,

    /** 面的 {@code rotation} 不是 0/90/180/270。 */
    MODEL_FACE_ROTATION_INVALID,

    /** 元素 {@code rotation.angle} 不是 22.5° 的整数倍，或落在 {@code -45..45} 之外。 */
    MODEL_ELEMENT_ROTATION_INVALID,

    /** {@code rescale} 只对 {@code rotation.angle != 0} 有意义；没有旋转却写 {@code rescale=true}。 */
    MODEL_RESCALE_WITHOUT_ROTATION
}
