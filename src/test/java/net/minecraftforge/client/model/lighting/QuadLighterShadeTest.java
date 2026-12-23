package net.minecraftforge.client.model.lighting;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * {@code QuadLighter#calculateShade} 的四个方向：上/下/侧向/常量环境光。
 *
 * <p>这条用例存在的理由：亮度系数是**模组自己也会调**的公开静态函数（自定义 quad 的着色），而它的错法
 * 在游戏里只表现为「这里有点暗」，没人能从现象反推是算错了。所以四个数字钉死在上游公式上：
 *
 * <pre>
 * yFactor = constantAmbientLight ? 0.9F : (3.0F + normalY) / 4.0F
 * shade   = min(nx² * 0.6 + ny² * yFactor + nz² * 0.8, 1.0)
 * </pre>
 *
 * <p>期望值来源：Forge 47.4.28 {@code QuadLighter.java} 原文代进去算，不是照抄我们自己的实现。
 */
class QuadLighterShadeTest {

    @Test
    void anUpwardNormalAtFullAmbientIsFullBrightness() {
        assertEquals(1.0F, QuadLighter.calculateShade(0.0F, 1.0F, 0.0F, false), 1.0e-6F,
                "(3+1)/4 = 1.0，朝上的面应当是满亮");
    }

    @Test
    void aDownwardNormalIsHalfBrightness() {
        assertEquals(0.5F, QuadLighter.calculateShade(0.0F, -1.0F, 0.0F, false), 1.0e-6F,
                "(3-1)/4 = 0.5，朝下的面最暗");
    }

    @Test
    void sideNormalsUseTheirOwnCoefficients() {
        assertEquals(0.6F, QuadLighter.calculateShade(1.0F, 0.0F, 0.0F, false), 1.0e-6F,
                "x 方向系数 0.6");
        assertEquals(0.8F, QuadLighter.calculateShade(0.0F, 0.0F, 1.0F, false), 1.0e-6F,
                "z 方向系数 0.8");
    }

    @Test
    void constantAmbientLightPinsTheYFactorAtNineTenths() {
        assertEquals(0.9F, QuadLighter.calculateShade(0.0F, 1.0F, 0.0F, true), 1.0e-6F,
                "维度有固定环境光时 yFactor 恒 0.9，与法线无关");
    }
}
