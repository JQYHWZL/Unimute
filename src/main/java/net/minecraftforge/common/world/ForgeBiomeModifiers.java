package net.minecraftforge.common.world;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.world.ForgeBiomeModifiers}：
 * Forge 内置的几个 BiomeModifier 工厂的容器类。
 *
 * <h2>为什么是空类型</h2>
 *
 * <p>语料里本类是**类型引用**，而基线 MEMBER 行里它**一个公开成员都没有**（上游把实际工厂放在
 * 嵌套类里，那些嵌套类各自在本仓的缺口清单里单独列出）。这里只提供类型本身，
 * **不声明任何成员**——凭空加一个静态工厂会让调用方以为效应器已经装配好了。
 *
 * <p><b>没实现</b>：上游的嵌套工厂类（它们需要 MC 的生物群系与效果器类型）。
 */
public final class ForgeBiomeModifiers {

    private ForgeBiomeModifiers() {
    }
}
