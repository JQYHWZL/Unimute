package net.minecraftforge.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.gametest.PrefixGameTestTemplate}：
 * 标在类上，声明这一组 GameTest 的方法名是否带模板前缀。
 *
 * <h2>对齐情况（基线 MEMBER 行：{@code M value()Z}）</h2>
 *
 * <p><b>实现了</b>：{@code value()} 元素 + 运行期保留 + {@code @Target(TYPE)}（上游同样只打类上）。
 *
 * <p><b>没实现</b>：无。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface PrefixGameTestTemplate {

    boolean value();
}
