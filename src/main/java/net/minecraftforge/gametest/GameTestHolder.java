package net.minecraftforge.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.gametest.GameTestHolder}：
 * 标在类上，声明这一组 GameTest 的归属 id。
 *
 * <h2>对齐情况（基线 MEMBER 行：{@code M value()String}）</h2>
 *
 * <p><b>实现了</b>：{@code value()} 元素 + {@code @Retention(RUNTIME)} + {@code @Target(TYPE)}。
 * 保留期必须是运行期：GameTest 的收集在运行期按注解扫描。
 *
 * <p><b>没实现</b>：无（注解类型本身没有行为）。本宿主不跑 GameTest 收集，但类型必须在场——
 * 模组字节码的描述符里带着它。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GameTestHolder {

    String value();
    // region forge1211gen net/minecraftforge/gametest/GameTestHolder
    java.lang.String namespace();
    // endregion forge1211gen
}
