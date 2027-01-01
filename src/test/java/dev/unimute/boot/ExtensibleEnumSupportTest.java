package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * 可扩展枚举的运行期工厂：{@code create} 必须真的产出一个能用的枚举常量。
 *
 * <p>真机形态（FarmersDelight-1.20.1-1.3.4，{@code MOD_CLASS_INIT_FAILED}）：{@code FarmersDelight.<clinit>} 里
 * {@code RecipeBookType.create("COOKING")} 走进本类，旧实现走 {@code Constructor.newInstance}，被 JVM 的
 * 「枚举类不许反射构造」当场拒绝：{@code IllegalArgumentException: Cannot reflectively create enum objects}。
 * 现在改为 {@code Unsafe.allocateInstance} + 补 {@code name}/{@code ordinal}——等价于枚举构造器里 javac 生成的
 * {@code super(name, ordinal)}，所以这三条钉的就是那三件事：
 *
 * <ul>
 *   <li>新常量进 {@code values()}、{@code valueOf} 认得它、{@code name()}/{@code ordinal()} 是给进去的那两个值；
 *   <li>同名（忽略大小写）常量已在时返回同一份，不重复扩；
 *   <li>声明了实例字段的枚举不硬造（不跑构造器会把字段留在默认值上）——带理由拒绝。
 * </ul>
 *
 * <p>每条用例各用各的枚举：{@code create} 改的是那个枚举类自己的常量表，共用一个枚举就会让先后顺序决定结果。
 */
class ExtensibleEnumSupportTest {

    /** 与 {@code RecipeBookType} 同形：没有自己的实例字段。 */
    enum Sample {
        ALPHA,
        BETA
    }

    /** 第二个同形枚举，给「同名已存在」那条用（不与上一条共用常量表）。 */
    enum Existing {
        GAMMA,
        DELTA
    }

    /** 有自有状态的枚举：不跑构造器就造不出忠实的常量。 */
    enum Stateful {
        ONE(1);

        private final int weight;

        Stateful(int weight) {
            this.weight = weight;
        }
    }

    @Test
    void createAppendsAUsableConstantWithTheGivenNameAndOrdinal() {
        Object created = ExtensibleEnumSupport.create(Sample.class, "COOKING");

        assertSame(Sample.class, created.getClass(), "新常量的类型必须是那个枚举类本身");
        assertEquals("COOKING", ((Sample) created).name(), "name() 要等于 create 给的名字");
        assertEquals(2, ((Sample) created).ordinal(), "ordinal 接在既有常量之后（ALPHA=0、BETA=1）");
        assertTrue(Arrays.asList(Sample.values()).contains(created), "values() 要看得见新常量");
        assertSame(created, Sample.valueOf("COOKING"), "valueOf 要认得新常量（枚举缓存放清过）");
    }

    @Test
    void createReturnsTheExistingConstantWhenTheNameIsAlreadyThere() {
        int before = Existing.values().length;

        Object upper = ExtensibleEnumSupport.create(Existing.class, "GAMMA");
        Object lower = ExtensibleEnumSupport.create(Existing.class, "gamma");

        assertSame(Existing.GAMMA, upper, "同名常量已在时返回已有的那一份");
        assertSame(Existing.GAMMA, lower, "名字比对忽略大小写（与上游一致）");
        assertEquals(before, Existing.values().length, "没有新增常量时数组长度不许变");
    }

    @Test
    void anEnumWithItsOwnStateIsRefusedWithAReasonInsteadOfHalfBuilt() {
        IllegalStateException refused =
                assertThrows(IllegalStateException.class, () -> ExtensibleEnumSupport.create(Stateful.class, "TWO"));

        assertTrue(refused.getMessage().contains("weight") && refused.getMessage().contains("实例字段"),
                "拒绝理由要点名那个实例字段，实际: " + refused.getMessage());
        assertEquals(1, Stateful.values().length, "拒绝之后不许把半初始化的常量挂进常量表");
    }
}
