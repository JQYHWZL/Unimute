package dev.unimute.host;

/**
 * 配置加载这一条线上的四个码（{@code MOD_CONFIG_*} / {@code CONFIG_*}）。
 *
 * <p><b>为什么单独一个类，而不是直接写进 {@code dev.unimute.failure.HostCodes}</b>：那张表是契约层
 * （L1）的文件，本线只在宿主侧新增产出点。码要进 {@code HostCodes} 才有报表可聚合，
 * 这一步留给契约层在同一批里做；在那之前，字面值只在这里定义一份
 * （{@code SC009} 管的是「已登记码不许在别处再写一份字面值」，未登记码不在它的判据里）。
 *
 * <p>四个码分三档，不能合并：
 * <ul>
 *   <li>{@link #CONFIG_LOADED}：成功，值从文件来；</li>
 *   <li>{@link #CONFIG_FILE_ABSENT}：<b>不是拒绝</b>——文件不存在，模组按声明里的默认值跑；</li>
 *   <li>{@link #MOD_CONFIG_PARSE_BROKEN} / {@link #MOD_CONFIG_LOAD_FAILED}：<b>拒绝</b>，
 *       一份坏配置就是这件制品的问题，点名文件、行号与原文。</li>
 * </ul>
 * 把「按默认值跑」与「被拒绝」折成同一个词，日志里就再也分不出这轮到底有没有拒绝。
 */
public final class ModConfigCodes {

    /** 配置读进来并挂上了：模组此后读到的值是文件里的。 */
    public static final String CONFIG_LOADED = "CONFIG_LOADED";

    /** 配置文件不存在：按声明里的默认值运行，{@code isLoaded()} 保持假（观测，不是拒绝）。 */
    public static final String CONFIG_FILE_ABSENT = "CONFIG_FILE_ABSENT";

    /** 配置文件语法坏掉：带行号与原文拒绝，不回落到默认值。 */
    public static final String MOD_CONFIG_PARSE_BROKEN = "MOD_CONFIG_PARSE_BROKEN";

    /** 配置文件读不动（权限、编码、监听挂不上）：带原始异常拒绝。 */
    public static final String MOD_CONFIG_LOAD_FAILED = "MOD_CONFIG_LOAD_FAILED";

    private ModConfigCodes() {}
}
