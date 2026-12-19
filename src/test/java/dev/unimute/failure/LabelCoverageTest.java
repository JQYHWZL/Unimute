package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * 「登记一个码就要有产出点」的反向一半：**每个码都要有一句人话**。
 *
 * <p>为什么要全量遍历而不是抽查：{@link CodeLabels#require(String)} 取不到标签就抛，于是漏登记的那条码
 * 只会在**它真的产出时**炸——那正是玩家已经看到它的那一刻。抽查抽不到的那几个，恰好就是从来没人写过的。
 *
 * <p>两个方向一起钉：
 *
 * <ol>
 *   <li>码表里的每个常量（{@link Refusals} 的字符串常量 ∪ {@link CapabilityGapCodes.Code} 的全部取值）
 *       都能在标签表里取到；</li>
 *   <li>标签表里的每一条也都能在码表里找到来源——多出来的标签等于有人在表外造了一个码。</li>
 * </ol>
 */
class LabelCoverageTest {

    @Test
    void everyCodeConstantHasALabel() throws Exception {
        // 只对「拒绝码 + 缺口码」这两族要求每题都有玩家文案：崩溃族的归因是开发者措辞（只印在报告里），
        // 引导链族多数只印在失败窗口上，两族都不走 CodeLabels 那条第三方口吻的闸门。
        Set<String> codes = new TreeSet<>(Refusals.declaredCodes());
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            codes.add(code.code());
        }
        Set<String> missing = new TreeSet<>();
        for (String code : codes) {
            if (CodeLabels.of(code).isEmpty()) {
                missing.add(code);
            }
        }
        assertTrue(missing.isEmpty(),
                "这些码能产出却没有玩家文案（每个码都要在 CodeLabels 登记归属/人话/指路/条款）：" + missing);
    }

    @Test
    void theLabelTableHasNoOrphanEntries() throws Exception {
        Set<String> codes = declaredCodes();
        Set<String> orphans = new TreeSet<>();
        for (String labelled : CodeLabels.all()) {
            if (!codes.contains(labelled)) {
                orphans.add(labelled);
            }
        }
        assertTrue(orphans.isEmpty(), "标签表里有码表里不存在的码（表外造词？）：" + orphans);
        // 条数不再一一相等：崩溃族与引导链族有各自更小的「有文案」子集（不是每个码都写玩家文案，
        // 例如崩溃码的归因是开发者措辞、引导链码多数只印在失败窗口上）。真正要钉的方向由上面那条
        // orphans 承担：**每条标签都必须有声明处**。
    }

    /** 两个码表里的全部码字符串。{@link Refusals} 的常量可能带别名，所以按 value 去重。 */
    private static Set<String> declaredCodes() throws IllegalAccessException {
        Set<String> codes = new TreeSet<>();
        for (Field field : Refusals.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                codes.add((String) field.get(null));
            }
        }
        for (CapabilityGapCodes.Code code : CapabilityGapCodes.Code.values()) {
            codes.add(code.code());
        }
        // 崩溃码与引导链码的标签也在这张表里：它们的声明处是 HostCodes / BootCode，不是 Refusals。
        // 少了这两处，「表外造词」这条会把真实登记误判成孤儿。
        codes.addAll(dev.unimute.failure.HostCodes.all());
        for (dev.unimute.boot.BootCode code : dev.unimute.boot.BootCode.values()) {
            codes.add(code.name());
        }
        return codes;
    }
}
