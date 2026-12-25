package dev.unimute.preflight.version;

import dev.unimute.failure.CodeLabels.Owner;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 补丁成员档（{@code PATCH_MEMBER}）的码家族——与 {@link TierCodes} 分开。
 *
 * <p>分开的理由不是命名癖：{@link TierCodes#all()} 被冻结用例
 * {@code ConversionTierJudgeTest#everyRegisteredTierCodeHasAProducer} 逐条核对产出点，
 * 把补丁档混进去会改到旧的账；而补丁档是**第二类垫片**，它的输入面（补丁台账）与四档不同，
 * 应当有自己的码表与自证清单。
 *
 * <p>三条硬规矩与 {@link TierCodes} 一致：产出点只引用这里的常量；登记一个码就必须有产出点
 * （由 {@code PatchMemberTierTest#everyPatchCodeHasAProducer} 对账）；归属逐码写明——
 * 补丁台账坏了是我们自己的缺陷（LOADER_DEFECT），判不出落点是 NO_SOLUTION（OBSERVATION）。
 */
public final class PatchTierCodes {

    /** 目标补丁台账有同名同形的同类成员，直接沿用。 */
    public static final String PATCH_CARRY = "XV_PATCH_CARRY";

    /** 该补丁成员已被原版吸收：目标原版表里就有，不再需要装配。 */
    public static final String PATCH_NOW_VANILLA = "XV_PATCH_NOW_VANILLA";

    /** 目标侧有同 kind + descriptor 的唯一改名候选。 */
    public static final String PATCH_INCREMENT = "XV_PATCH_INCREMENT";

    /** 目标侧缺，但原版更改账对上一条。 */
    public static final String PATCH_VANILLA_CHANGE = "XV_PATCH_VANILLA_CHANGE";

    /** 目标原版表、目标补丁台账、原版账本都答不出唯一落点：NO_SOLUTION，不是模组缺陷。 */
    public static final String PATCH_UNMAPPABLE = "XV_PATCH_UNMAPPABLE";

    /** 源版本没有补丁台账：这一格核不到，不许因此把引用判成 MOD_DEFECT。 */
    public static final String PATCH_SOURCE_UNCOVERED = "XV_PATCH_SOURCE_UNCOVERED";

    /** 目标版本没有补丁台账：这一格核不到。 */
    public static final String PATCH_TARGET_UNCOVERED = "XV_PATCH_TARGET_UNCOVERED";

    /** 补丁台账读不动 / 行不成形：中止，不攒着。 */
    public static final String LEDGER_REJECTED = "XV_PATCH_LEDGER_REJECTED";

    private static final Map<String, Owner> OWNERS = owners();
    private static final Map<String, String> LABELS = labels();

    private PatchTierCodes() {}

    /** 补丁档的固定顺序：报表按它印，读的人不必比两次。 */
    public static List<String> tiers() {
        return List.of(
                PATCH_CARRY,
                PATCH_NOW_VANILLA,
                PATCH_INCREMENT,
                PATCH_VANILLA_CHANGE,
                PATCH_UNMAPPABLE,
                PATCH_SOURCE_UNCOVERED,
                PATCH_TARGET_UNCOVERED);
    }

    public static Owner ownerOf(String code) {
        Owner owner = OWNERS.get(code);
        if (owner == null) {
            throw new IllegalArgumentException("未登记的补丁档位码：" + code);
        }
        return owner;
    }

    public static String label(String code) {
        String label = LABELS.get(code);
        if (label == null) {
            throw new IllegalArgumentException("未登记的补丁档位码：" + code);
        }
        return label;
    }

    /** 全部码，按名字排序；{@code PatchMemberTierTest} 用它做「登记了就有产出点」的核对。 */
    public static Set<String> all() {
        return Collections.unmodifiableSet(new TreeSet<>(OWNERS.keySet()));
    }

    private static Map<String, Owner> owners() {
        Map<String, Owner> map = new LinkedHashMap<>();
        map.put(PATCH_CARRY, Owner.OBSERVATION);
        map.put(PATCH_NOW_VANILLA, Owner.OBSERVATION);
        map.put(PATCH_INCREMENT, Owner.OBSERVATION);
        map.put(PATCH_VANILLA_CHANGE, Owner.OBSERVATION);
        map.put(PATCH_UNMAPPABLE, Owner.OBSERVATION);
        map.put(PATCH_SOURCE_UNCOVERED, Owner.OBSERVATION);
        map.put(PATCH_TARGET_UNCOVERED, Owner.OBSERVATION);
        map.put(LEDGER_REJECTED, Owner.LOADER_DEFECT);
        return Map.copyOf(map);
    }

    private static Map<String, String> labels() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(PATCH_CARRY, "这个补丁成员在目标版本的补丁台账里还是它，不用改");
        map.put(PATCH_NOW_VANILLA, "这个补丁成员已被原版吸收，目标原版表里就有");
        map.put(PATCH_INCREMENT, "这个补丁成员在目标版本换了名字、形状没变：按改名处理");
        map.put(PATCH_VANILLA_CHANGE, "这个补丁成员没了，但原版更改账能对上：指向那次改动");
        map.put(PATCH_UNMAPPABLE, "这个补丁成员在目标版本没有对应：无解，不是模组缺陷");
        map.put(PATCH_SOURCE_UNCOVERED, "源版本的补丁台账没有：这一格核不到，不判模组缺陷");
        map.put(PATCH_TARGET_UNCOVERED, "目标版本的补丁台账没有：这一格核不到");
        map.put(LEDGER_REJECTED, "补丁台账读不动或行不成形，已中止");
        return Map.copyOf(map);
    }
}
