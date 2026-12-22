package dev.unimute.failure;

/**
 * 显式的「拒绝证据对象」标记：纯判据点（解析、参数检查等）可以在 {@code catch} 里返回一个实现本接口的
 * 记录，而不在判据点当场打印或退出；真正定码、判决行与退出码由调用方的唯一裁决点完成。
 *
 * <p>为什么需要类型标记：{@code SC002} 原来只认 {@code throw} 与方法名（{@code refuse*} / {@code recordGap} 等），
 * 于是「返回 {@code Result.Unparsable}」这种类型上已经表达失败的方式会被误报，逼得作者把构造方法改回一个
 * 叫 {@code refuse…} 的谎名。实现本接口后，规则按类型判定，判据点仍然只构造证据、不做裁决。
 *
 * <p>边界：本接口只表示「这是一份已经归入失败/拒绝类别、必须交给裁决点消费的数据」，不允许把它当成
 * 降级继续执行的凭据。裁决点漏消费该变体时，{@code SC007}（sealed 失败分支未消费）仍应能拦下。
 */
public interface RefusalEvidence {
}
