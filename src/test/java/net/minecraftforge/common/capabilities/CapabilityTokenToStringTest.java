package net.minecraftforge.common.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * {@code CapabilityToken#toString()} 是**隐式调用面**：日志、调试器、报错摘要都会打印 token。
 *
 * <p>上游（forge 1.20.1-47.4.28，{@code javap -v} 的 BootstrapMethods 原文）的形态是
 * {@code "CapabilityToken[" + getType() + "]"}，而 {@code getType()} 在拿不到泛型实参时抛
 * （上游由 {@code CapabilityTokenSubclass} 桩改写方法体，未改写时抛
 * {@code RuntimeException("This will be implemented by a transformer")}）。
 * 两者叠起来就是「打印一行 token 等于一次未捕获异常」。本用例盯死这一点：
 *
 * <ul>
 *   <li>有泛型实参：输出上游那个带方括号的形状（此前直接返回裸类型名，形状不对）；</li>
 *   <li>没有泛型实参：{@code toString()} 不抛（此前它转调 {@code getType()} 直接炸），
 *       但 {@code getType()} 仍然带码抛——诊断从「少一行日志」变成「少一段类型信息」，不是从「有」变「没有」。</li>
 * </ul>
 */
class CapabilityTokenToStringTest {

    /**
     * 无泛型实参的 token（模组写成 {@code new CapabilityToken() {}} 时就是这个形态：父类型是裸类，
     * 不是 {@code ParameterizedType}）。内部调 {@code getType()} 的那条路仍然要能测到。
     */
    @SuppressWarnings("rawtypes")
    private static final class RawToken extends CapabilityToken {
        String type() {
            return getType();
        }
    }

    /** 拿得到泛型实参：形状必须与上游的拼接配方一致。 */
    @Test
    void toStringCarriesTheUpstreamBracketShape() {
        CapabilityToken<String> typed = new CapabilityToken<String>() {};

        assertEquals("CapabilityToken[java.lang.String]", typed.toString(),
                "上游的配方串是 CapabilityToken[<实际类型实参>]，不是裸类型名");
    }

    /** 拿不到泛型实参：隐式调用面不许抛。 */
    @Test
    void toStringDoesNotThrowWithoutAGenericArgument() {
        RawToken raw = new RawToken();

        String rendered = raw.toString();

        assertTrue(rendered.startsWith("CapabilityToken["), "形状仍是上游那个前缀： " + rendered);
        assertTrue(rendered.contains(RawToken.class.getName()),
                "取不到类型实参时至少要说清是哪一个 token： " + rendered);
    }

    /** 真正取类型的那条路仍然带码抛：降级的是名字，不是判据。 */
    @Test
    void getTypeStillThrowsWithOurCodeWhenTheArgumentIsAbsent() {
        RawToken raw = new RawToken();

        UnsupportedOperationException failure =
                assertThrows(UnsupportedOperationException.class, raw::type,
                        "无实参的 token 取类型必须带码抛，而不是答空串");

        assertTrue(failure.getMessage().contains(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED),
                "异常消息里必须带本仓的码： " + failure.getMessage());
    }

    /** 有实参时按上游取法给出类型名（隐式面与本体的判据同源：同一个泛型父类）。 */
    @Test
    void typedTokenAnswersItsArgument() {
        CapabilityToken<java.util.List<?>> typed = new CapabilityToken<java.util.List<?>>() {};

        assertEquals("CapabilityToken[java.util.List<?>]", typed.toString());
    }
}
