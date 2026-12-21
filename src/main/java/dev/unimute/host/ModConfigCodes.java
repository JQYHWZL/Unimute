package dev.unimute.host;

/**
 * 配置加载这一条线上的四个码（{@code MOD_CONFIG_*} / {@code CONFIG_*}）。
 *
 * <p><b>四个码按「会不会单独出现在判决行上」分成两族</b>（这是本仓判归族的唯一判据）：
 * <ul>
 *   <li>{@link #MOD_CONFIG_PARSE_BROKEN} / {@link #MOD_CONFIG_LOAD_FAILED}：产出点是
 *       {@code REFUSED <码> file=… mod=…} 这一行 ⇒ **拒绝码**，登记在
 *       {@code dev.unimute.failure.Refusals}（含 {@code CodeLabels} 与导出表）；</li>
 *   <li>{@link #CONFIG_LOADED} / {@link #CONFIG_FILE_ABSENT}：产出点是普通日志行，不是判决
 *       ⇒ **观测码**，登记在 {@code dev.unimute.failure.HostCodes}。</li>
 * </ul>
 * 把四个码都塞进一张表会让拒绝码在报表聚合里消失（那张表按诊断聚合，不按判决聚合），
 * 反过来把观测码塞进拒绝码表则会让「读到了」被算成一次判决。
 *
 * <p><b>本类只做引用</b>：四个常量的值全部指回各自那一族的 L1 常量，**这里不持有任何字面量**——
 * 两处各写一份字面值，正是 {@code SC009} 与核对器一直在抓的那类漂移。
 */
public final class ModConfigCodes {

    /** 配置读进来并挂上了：模组此后读到的值是文件里的。值指回 {@code HostCodes}（观测码那一族）。 */
    public static final String CONFIG_LOADED = dev.unimute.failure.HostCodes.CONFIG_LOADED;

    /** 配置文件不存在：按声明里的默认值运行，{@code isLoaded()} 保持假（观测，不是拒绝）。值指回 {@code HostCodes}。 */
    public static final String CONFIG_FILE_ABSENT = dev.unimute.failure.HostCodes.CONFIG_FILE_ABSENT;

    /** 配置文件语法坏掉：带行号与原文拒绝，不回落到默认值。值指回 {@code Refusals}（拒绝码那一族）。 */
    public static final String MOD_CONFIG_PARSE_BROKEN = dev.unimute.failure.Refusals.MOD_CONFIG_PARSE_BROKEN;

    /** 配置文件读不动（权限、编码、监听挂不上）：带原始异常拒绝。值指回 {@code Refusals}（拒绝码那一族）。 */
    public static final String MOD_CONFIG_LOAD_FAILED = dev.unimute.failure.Refusals.MOD_CONFIG_LOAD_FAILED;

    private ModConfigCodes() {}
}
