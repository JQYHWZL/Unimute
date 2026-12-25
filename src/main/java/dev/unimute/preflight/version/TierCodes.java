package dev.unimute.preflight.version;

import dev.unimute.failure.CodeLabels.Owner;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * 转换层四档的码表——<b>本判定自己的码家族，不进拒绝码表</b>。
 *
 * <p>与 {@link XVersionCodes} 分开的理由是同一件事的两面：那两个家族各自回答不同的问题
 * （「制品碰了什么」与「这条符号该走哪一档」），而按码聚合的报表只该看到一个答案。
 * 把两族并进一张表，就会出现「四档计数里混着拒绝」——本仓在 {@code EventCodes} 与
 * {@code HostCodes} 上各踩过一次同款的坑。
 *
 * <p>三条硬规矩，与 {@link XVersionCodes} 一致：
 *
 * <ol>
 *   <li><b>产出点只引用这里的常量</b>，不许在判定代码里写字面量；</li>
 *   <li><b>登记一个码就必须有产出点</b>。{@link #all()} 与 {@code ConversionTierJudgeTest#everyRegisteredTierCodeHasAProducer}
 *       对账：少一个产出点，那条用例就红并点名是哪个码；</li>
 *   <li><b>归属逐码写明</b>：四档本身是<b>观察</b>（{@link Owner#OBSERVATION}）；输入不合格与账本坏了是<b>我们自己的缺陷</b>
 *       （{@link Owner#LOADER_DEFECT}），不许记到模组头上。
 * </ol>
 */
public final class TierCodes {

    // ---------------------------------------------------------------- 四档（每条 demand 的结论）

    /** 同名同形：目标版本里有，且声明处没变——不需要任何改写。它不算四档之一，是默认结局。 */
    public static final String CARRY = "XV_TIER_CARRY";

    /** 增量：目标版本里同签名唯一改名候选（kind 与 descriptor 逐字节相同）。 */
    public static final String INCREMENT = "XV_TIER_INCREMENT";

    /** 半增量（机械可推）：声明处移动 / static 位翻转——语义还在，形态变，适配器可自动生成。 */
    public static final String SEMI_INCREMENT_MECHANICAL = "XV_TIER_SEMI_INCREMENT_MECHANICAL";

    /** 可映射到对应原版更改：目标版本里没有，但原版改动账对上了一条替代目标。 */
    public static final String VANILLA_CHANGE = "XV_TIER_VANILLA_CHANGE";

    /** 不可映射：目标侧给不出唯一且被证据支撑的落点。**不是谁的错**（NO_SOLUTION）。 */
    public static final String UNMAPPABLE = "XV_TIER_UNMAPPABLE";

    /** 源版本里根本不存在：模组在它自己声明的版本里就写了个不存在的东西（MOD_DEFECT）。 */
    public static final String MOD_DEFECT = "XV_TIER_MOD_DEFECT";

    /** 判不了：源侧或目标侧这一格核不到（缺表 / 前缀未覆盖 / 只收类名）。**不是通过**。 */
    public static final String UNPROVEN = "XV_TIER_UNPROVEN";

    // ---------------------------------------------------------------- 不可映射的子成因

    /** 目标类里同签名有 ≥2 个候选名：挑一个就是把错误钉进读数。 */
    public static final String NOT_UNIQUE = "XV_TIER_NOT_UNIQUE";

    /** 目标版本里没有，且原版改动账里也没有这一条。 */
    public static final String NO_VANILLA_ROW = "XV_TIER_NO_VANILLA_ROW";

    /** 同名但描述符变了，而需要一条 typed signed 行才许适配；没有就落不可映射。 */
    public static final String UNSIGNED = "XV_TIER_UNSIGNED";

    // ---------------------------------------------------------------- 输入白名单的执行器

    /** 判据收到了白名单外的输入（语料引用面、通过率、从语料反推的阈值…）：拒，不静默放行。 */
    public static final String INPUT_NOT_WHITELISTED = "XV_TIER_INPUT_NOT_WHITELISTED";

    /** 输入不全：缺源表或目标表。缺一侧就谈不上「跨版本」，不许猜。 */
    public static final String INPUT_INCOMPLETE = "XV_TIER_INPUT_INCOMPLETE";

    /** 源侧或目标侧这一格核不到（缺表 / 前缀未覆盖 / 只收类名）。 */
    public static final String SOURCE_UNCOVERED = "XV_TIER_SOURCE_UNCOVERED";

    /** 目标侧这一格核不到。 */
    public static final String TARGET_UNCOVERED = "XV_TIER_TARGET_UNCOVERED";

    /** 原版改动账行不成形（列数不对、缺指纹）：整份拒，不跳过坏行。 */
    public static final String LEDGER_REJECTED = "XV_TIER_LEDGER_REJECTED";

    /** 账本行引用的证据文件与它自述的 sha256 不符：拿着过期/被换掉的证据在作答，拒。 */
    public static final String LEDGER_STALE = "XV_TIER_LEDGER_STALE";

    /** 同一个源符号在账本里出现两条不同目标：不挑一条，拒。 */
    public static final String ROW_CONFLICT = "XV_TIER_ROW_CONFLICT";

    private static final Map<String, Owner> OWNERS = owners();
    private static final Map<String, String> LABELS = labels();

    private TierCodes() {}

    /** 四档的名字（顺序固定：报表按这个顺序印，读的人不必比两次）。 */
    public static java.util.List<String> tiers() {
        return java.util.List.of(INCREMENT, SEMI_INCREMENT_MECHANICAL, VANILLA_CHANGE, UNMAPPABLE);
    }

    public static Owner ownerOf(String code) {
        Owner owner = OWNERS.get(code);
        if (owner == null) {
            throw new IllegalArgumentException("未登记的档位码：" + code);
        }
        return owner;
    }

    public static String label(String code) {
        String label = LABELS.get(code);
        if (label == null) {
            throw new IllegalArgumentException("未登记的档位码：" + code);
        }
        return label;
    }

    /** 全部码，按名字排序；{@code ConversionTierJudgeTest} 用它做「登记了就有产出点」的核对。 */
    public static java.util.Set<String> all() {
        return Collections.unmodifiableSet(new TreeSet<>(OWNERS.keySet()));
    }

    private static Map<String, Owner> owners() {
        Map<String, Owner> map = new LinkedHashMap<>();
        map.put(CARRY, Owner.OBSERVATION);
        map.put(INCREMENT, Owner.OBSERVATION);
        map.put(SEMI_INCREMENT_MECHANICAL, Owner.OBSERVATION);
        map.put(VANILLA_CHANGE, Owner.OBSERVATION);
        map.put(UNMAPPABLE, Owner.OBSERVATION);
        map.put(MOD_DEFECT, Owner.OBSERVATION);
        map.put(UNPROVEN, Owner.OBSERVATION);
        map.put(NOT_UNIQUE, Owner.OBSERVATION);
        map.put(NO_VANILLA_ROW, Owner.OBSERVATION);
        map.put(UNSIGNED, Owner.OBSERVATION);
        map.put(SOURCE_UNCOVERED, Owner.OBSERVATION);
        map.put(TARGET_UNCOVERED, Owner.OBSERVATION);
        map.put(INPUT_NOT_WHITELISTED, Owner.LOADER_DEFECT);
        map.put(INPUT_INCOMPLETE, Owner.LOADER_DEFECT);
        map.put(LEDGER_REJECTED, Owner.LOADER_DEFECT);
        map.put(LEDGER_STALE, Owner.LOADER_DEFECT);
        map.put(ROW_CONFLICT, Owner.LOADER_DEFECT);
        return Map.copyOf(map);
    }

    private static Map<String, String> labels() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(CARRY, "这个名字在这个版本里还是它，不用改");
        map.put(INCREMENT, "它换了名字，形状没变：按改名处理");
        map.put(SEMI_INCREMENT_MECHANICAL, "它换了地方或换了调用方式：需要一层适配，且适配后要在运行期验过");
        map.put(VANILLA_CHANGE, "这个版本里它没了，但游戏本身的某次改动能对上：指向那次改动");
        map.put(UNMAPPABLE, "它在这个版本里没有对应，这件事没有解决方案");
        map.put(MOD_DEFECT, "它在模组自己声明的版本里就不存在：这是模组的问题");
        map.put(UNPROVEN, "这一格加载器没核到，不能下结论");
        map.put(NOT_UNIQUE, "它有不止一个可能的对应，挑一个就是猜");
        map.put(NO_VANILLA_ROW, "它没了，而加载器手上没有对应的原版改动记录");
        map.put(UNSIGNED, "它的写法变了，需要一条人工签字的映射才许改");
        map.put(SOURCE_UNCOVERED, "它那个版本的符号表加载器没核全");
        map.put(TARGET_UNCOVERED, "目标版本这一格加载器没核全");
        map.put(INPUT_NOT_WHITELISTED, "判据收到了不该当证据的输入，已拒绝");
        map.put(INPUT_INCOMPLETE, "跨版本判据缺一侧的表，已中止");
        map.put(LEDGER_REJECTED, "原版改动账读不动，已中止");
        map.put(LEDGER_STALE, "原版改动账与它引用的证据对不上，已中止");
        map.put(ROW_CONFLICT, "同一个符号在账本里有两个不同目标，已中止");
        return Map.copyOf(map);
    }
}
