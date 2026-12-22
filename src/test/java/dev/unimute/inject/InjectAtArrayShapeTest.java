package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

/**
 * {@code @Inject.at} 必须按上游声明成 {@code At[]}：单数写法与数组写法都要能读。
 *
 * <p>上游 0.8.5 的签名是 {@code at ()[Lorg/spongepowered/asm/mixin/injection/At;}。我们写成单体
 * {@code At} 时，模组侧任何反射读 {@code @Inject}（{@code getAnnotations()}、{@code toString()}）
 * 都会当场抛 {@code AnnotationTypeMismatchException}；而 ASM 读字节码不受影响——两条路一条看得见、
 * 一条看不见，这正是这种错长期不显形的原因（与 {@code method} 那次同族）。
 *
 * <p>数组类型下 {@code @At(...)} 单数写法仍然合法（单元素数组），所以两种写法都要有用例钉住。
 */
class InjectAtArrayShapeTest {

    /** 夹具：一个单数写法、一个数组写法。 */
    @SuppressWarnings("unused")
    private static final class Fixture {

        @Inject(method = "tick", at = @At("HEAD"))
        void single() {}

        @Inject(method = "tick", at = {@At("HEAD"), @At("RETURN")})
        void multiple() {}
    }

    @Test
    void singleFormIsReadAsOneElementArray() throws Exception {
        At[] at = at("single");

        assertEquals(1, at.length, "单数写法是单元素数组");
        assertEquals("HEAD", at[0].value());
    }

    @Test
    void arrayFormKeepsEveryElement() throws Exception {
        At[] at = at("multiple");

        assertEquals(2, at.length, "数组写法要原样读回两格，不许被压成一格");
        assertEquals("HEAD", at[0].value());
        assertEquals("RETURN", at[1].value());
    }

    private static At[] at(String method) throws Exception {
        Method declared = Fixture.class.getDeclaredMethod(method);
        Inject inject = declared.getAnnotation(Inject.class);
        assertNotNull(inject,
                "夹具方法上读不到 @Inject：注解形状与上游不一致时这一步会先抛 AnnotationTypeMismatchException");
        return inject.at();
    }
}
