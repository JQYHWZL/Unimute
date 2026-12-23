package net.minecraft.launchwrapper;

/**
 * 类名双向映射：launchwrapper 用它把运行期名字与源名字互相翻译。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}。引用面来自 Mixin 的
 * {@code MixinServiceLaunchWrapper}，它拿 {@code unmapClassName} 把宿主名字换回源名字再查 mixin 配置。
 *
 * <h2>已实现</h2>
 * <ul>
 *   <li>{@code unmapClassName(String)}、{@code remapClassName(String)}——两个方法，签名逐字对齐上游。</li>
 * </ul>
 *
 * <h2>未实现</h2>
 * <ul>
 *   <li>无。这是纯接口；上游 1.12 的实现是 {@code FMLDeobfuscatingRemapper}，那是 Forge 的类，不在本仓。</li>
 * </ul>
 */
public interface IClassNameTransformer {

    /** 运行期名 → 源名。 */
    String unmapClassName(String name);

    /** 源名 → 运行期名。 */
    String remapClassName(String name);
}
