package net.minecraftforge.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

/**
 * {@code ForgeEventFactory#readMember} 必须把**两种「取不到」分开**：
 *
 * <ul>
 *   <li>成员真的不存在 → {@code null}（调用方据此带 {@code PATCH_SURFACE_ABSENT} 拒绝）；</li>
 *   <li>成员在、但反射失败 → {@code IllegalStateException}（我们自己的内部缺陷）。</li>
 * </ul>
 *
 * <p>此前两种都吞成 {@code null}：于是「补丁没生效」与「我们的反射写错了」在日志里长得一样，
 * 排查会一路往制品上找。这条用例用两个合成的目标类把两条路都钉住——不需要真实的
 * {@code PlayerDataStorage}，也不需要启动游戏。
 */
class ForgeEventFactoryReadMemberTest {

    /** 有成员、但调用它会抛：走「成员在，反射失败」那一支。 */
    public static final class Throws {
        public String explode() {
            throw new IllegalStateException("成员自己抛的");
        }
    }

    /** 什么成员都没有：走「真的不存在」那一支。 */
    public static final class Empty {
    }

    private static Method readMember() throws NoSuchMethodException {
        Method method = ForgeEventFactory.class.getDeclaredMethod("readMember", Object.class, String.class);
        method.setAccessible(true);
        return method;
    }

    private static Object invoke(Object target, String name) throws Exception {
        try {
            return readMember().invoke(null, target, name);
        } catch (InvocationTargetException wrapped) {
            throw (Exception) wrapped.getCause();
        }
    }

    @Test
    void absentMemberIsNullBecauseTheCallerHasACodedRefusalForIt() throws Exception {
        assertNull(invoke(new Empty(), "field_144"),
                "方法名与字段名都不存在时，空是调用方要判断的那个事实");
    }

    @Test
    void presentMemberThatFailsReflectionIsAnInternalDefectNotAnAbsence() throws Exception {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> invoke(new Throws(), "explode"));

        assertTrue(failure.getMessage().contains("INTERNAL_DEFECT"), failure.getMessage());
        assertTrue(failure.getMessage().contains("explode"), failure.getMessage());
        assertTrue(failure.getCause() instanceof InvocationTargetException
                        || failure.getCause() instanceof IllegalStateException,
                "原因必须保住（不许折成一个没有栈的新异常）: " + failure.getCause());
    }

    @Test
    void theValuePathStillWorks() throws Exception {
        Object value = invoke(new java.util.Date(1234L), "getTime");
        assertEquals(1234L, value, "能取到的成员必须照旧取到（这条防的是「为了报错把正常路也堵了」）");
    }
}
