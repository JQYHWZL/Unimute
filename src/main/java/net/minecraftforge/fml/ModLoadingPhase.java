package net.minecraftforge.fml;

/**
 * 加载状态所处的阶段（对标 Forge 1.20.1 / 47.4.28 的 {@code net.minecraftforge.fml.ModLoadingPhase}）。
 *
 * <p>上游枚举的五个常量，顺序逐条对齐 {@code javap -p -c} 的 {@code $VALUES}：
 * {@code ERROR}、{@code GATHER}、{@code LOAD}、{@code COMPLETE}、{@code DONE}。
 * {@code values()}/{@code valueOf(String)} 由 javac 自带，不手写。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public enum ModLoadingPhase {
    ERROR,
    GATHER,
    LOAD,
    COMPLETE,
    DONE
}
