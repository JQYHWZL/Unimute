package dev.unimute.failure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 台账码表（{@code LedgerCodes}）的自检：**每个码都要有一句人话**。
 *
 * <p>为什么这条比登记本身值钱：台账码不在 {@code CodeLabels}（那是拒绝码与缺口码的表），也没有进
 * {@code docs/refusal-codes.json} 的导出集——它们的唯一人话就在 {@code LedgerCodes#describe} 那张表里。
 * 于是「新加一个码、忘了写描述」在别处一点痕迹都没有：报表能按码聚合，读的人却只能看到一个光秃秃的常量名。
 * 这条把「忘写」从靠人记变成机判。
 *
 * <p>判据是**反射枚举全部 {@code public static final String} 常量**，不是读某一份清单：清单会漏（新码正是漏在清单外的
 * 那一条），反射不会。
 */
class LedgerCodesDescriptionTest {

    @Test
    void everyLedgerCodeHasANonBlankDescription() throws IllegalAccessException {
        List<String> missing = new ArrayList<>();
        for (Field field : LedgerCodes.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())
                    || !Modifier.isFinal(field.getModifiers())
                    || field.getType() != String.class) {
                continue;
            }
            if (!Modifier.isPublic(field.getModifiers())) {
                continue;
            }
            String code = (String) field.get(null);
            if (code == null || LedgerCodes.describe(code).map(String::isBlank).orElse(true)) {
                missing.add(field.getName());
            }
        }

        assertTrue(
                LedgerCodes.class.getDeclaredFields().length > 0,
                "一条常量都没反射到：零差异是假绿，判据得先能看见字段");
        assertEquals(List.of(), missing,
                "这些台账码没有非空的人话（LedgerCodes#describe 里没有它们）：报表按码聚合时读的人只能看到常量名");
    }

    /** 反向：未登记的码不许猜人话——猜出来的描述比没有更糟。 */
    @Test
    void anUnknownCodeHasNoDescription() {
        assertTrue(
                LedgerCodes.describe("MERGE_CODE_THAT_DOES_NOT_EXIST").isEmpty(),
                "未登记的码不许猜人话");
    }

    /**
     * 本批新增的那条码：人话必须点明「访问不到的是别人的类型」，与自引用那条分开。
     */
    @Test
    void theForeignTypeCodeSaysItIsSomeoneElsesTypeWeCannotReach() {
        String described = LedgerCodes.describe(LedgerCodes.MERGE_FOREIGN_TYPE_INACCESSIBLE)
                .orElseThrow(() -> new AssertionError("MERGE_FOREIGN_TYPE_INACCESSIBLE 没有人话"));

        assertTrue(described.contains("访问不到"), "人话必须点明「访问不到」这件事：" + described);
        assertTrue(described.contains("模组侧"), "人话必须点明那个类型来自模组侧：" + described);
        assertTrue(
                !described.equals(LedgerCodes.describe(LedgerCodes.MERGE_SELF_TYPE_REFERENCE).orElse("")),
                "与 MERGE_SELF_TYPE_REFERENCE 的描述一字不差：那就等于两条码讲同一件事，不该拆");
    }
}
