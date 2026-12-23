package dev.unimute.failure;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 「未知面」观察码表——<b>第四族</b>：既不是拒绝码（{@link Refusals}），也不是能力缺口码
 * （{@link CapabilityGapCodes}），也不是注入记录码（{@link LedgerCodes}）。
 *
 * <h2>为什么必须是第四族</h2>
 *
 * <ul>
 *   <li>拒绝码进 {@code RefusalTally}，而通过率的分母就是那些桶——观察绝不能进；</li>
 *   <li>缺口码是「我们欠的东西」，会把制品推成 {@code PARTIALLY_EFFECTIVE}；观察的语义正相反：</li>
 *   <li>记录码是「一条注入计划没按原样执行」，它进「本次放弃了什么」；观察也没放弃任何东西。</li>
 * </ul>
 *
 * <p>所以这一族的定义是：<b>「我们撞见了一个不认识/没实现/没见过的东西，按判据带码继续」</b>。
 * 它逐条进日志、按条数进报告的 {@code soft_probe=} 列与 {@code unknown-face} 汇总行，
 * <b>不参与判决</b>。
 *
 * <h2>三条硬规矩（与本仓既有码表同一条）</h2>
 *
 * <ol>
 *   <li>产出侧引用这里的常量，<b>不许写裸字符串</b>；</li>
 *   <li>登记一个码就要有一个产出点（{@link UnknownContainment#defaultCode} 或它点名的消费点）；</li>
 *   <li>比对侧（报表列、摘要行）只认这里的集合，别在别处再抄一份名单。</li>
 * </ol>
 */
public final class ObservationCodes {

    /** 软依赖探测（U1 带 catch 的反射、U2 可选 mixin）：模组自己声明了可以缺。 */
    public static final String SOFT_PROBE = "SOFT_PROBE";

    /** 反射调用落在 catch 区间内：无论目标在不在，模组自己兜得住。 */
    public static final String REFLECTION_GUARDED = "REFLECTION_GUARDED";

    /** 反射调用**没有** catch：我们会让它在运行期炸——这一条按缺口记（唯一允许进 gaps 的观察面）。 */
    public static final String REFLECTION_UNGUARDED = "REFLECTION_UNGUARDED";

    /** 注解读到了我们不解释的 {@code @At} 种类：那一条注入不落地，带码说出来。 */
    public static final String UNKNOWN_AT_KIND = "UNKNOWN_AT_KIND";

    /** 注解读到了我们不解释的注解/元素（{@code @Coerce}、未知参数）：同上。 */
    public static final String UNKNOWN_ANNOTATION_ELEMENT = "UNKNOWN_ANNOTATION_ELEMENT";

    /** 成员形状对不上（同名多候选/描述符漂移）：走半增量适配层，带码说明改成了哪个签名。 */
    public static final String MEMBER_SHAPE_HALF_INCREMENTAL = "MEMBER_SHAPE_HALF_INCREMENTAL";

    /** 模组注册了我们没建模的 registry key：照收，留观察。 */
    public static final String UNKNOWN_REGISTRY_KEY = "UNKNOWN_REGISTRY_KEY";

    /** 模组订阅了我们没建模的事件类型：照登记，留观察（能派发时再派）。 */
    public static final String UNKNOWN_EVENT_TYPE = "UNKNOWN_EVENT_TYPE";

    /** 依赖区间语法是我们没实现的写法（不是模组写坏了）：放行 + 观察，{@code --strict} 才中止。 */
    public static final String DEPENDENCY_RANGE_UNPARSED = "DEPENDENCY_RANGE_UNPARSED";

    /** 元数据里我们不认识的键：忽略 + 观察（{@code parent} 一类曾经因此把 20 个模块判死）。 */
    public static final String UNKNOWN_METADATA_KEY = "UNKNOWN_METADATA_KEY";

    /** 类文件读不出来（截断 / 非常量池形态）：按条目记，不当「这个类不存在」。 */
    public static final String UNREADABLE_CLASS_BYTES = "UNREADABLE_CLASS_BYTES";

    /** 未知 payload（运行期通道）：继续，留观察。 */
    public static final String UNKNOWN_PAYLOAD = "UNKNOWN_PAYLOAD";

    /** 判不了该不该升级（上游证据拿不到）：观察，且**不许**折成「没有」或「有」。 */
    public static final String UNKNOWN_FACE_UNPROVEN = "UNKNOWN_FACE_UNPROVEN";

    /** 模组的静态初始化器抛错：停那一件、带码，不连累整批。 */
    public static final String MOD_CLASS_INIT_FAILED = Refusals.MOD_CLASS_INIT_FAILED;

    private static final Set<String> ALL = Collections.unmodifiableSet(new LinkedHashSet<>(List.of(
            SOFT_PROBE, REFLECTION_GUARDED, REFLECTION_UNGUARDED, UNKNOWN_AT_KIND, UNKNOWN_ANNOTATION_ELEMENT,
            MEMBER_SHAPE_HALF_INCREMENTAL, UNKNOWN_REGISTRY_KEY, UNKNOWN_EVENT_TYPE, DEPENDENCY_RANGE_UNPARSED,
            UNKNOWN_METADATA_KEY, UNREADABLE_CLASS_BYTES, UNKNOWN_PAYLOAD, UNKNOWN_FACE_UNPROVEN)));

    private ObservationCodes() {}

    /** 已登记的观察码（冻结集合）。{@link #MOD_CLASS_INIT_FAILED} 是拒绝码，不在这张表里。 */
    public static Set<String> all() {
        return ALL;
    }

    public static boolean isObservation(String code) {
        return code != null && ALL.contains(code);
    }
}
