package net.minecraft.launchwrapper;

/**
 * 字节码变换器：launchwrapper 的变换链单元。
 *
 * <p>上游：{@code net.minecraft:launchwrapper:1.12}（Forge 1.12.2 及 1.13–1.16 的迁移面）。
 * 语义按上游照抄：<b>入参可以是 {@code null}</b>（表示「这个类根本不在磁盘/源上」），
 * 上游 {@code LaunchClassLoader#findClass} 就是拿着可能为 {@code null} 的 {@code basicClass}
 * 调过来的；返回 {@code null} 表示「变换器没有意见，用原字节」。
 *
 * <h2>已实现</h2>
 * <ul>
 *   <li>{@code transform(String name, String transformedName, byte[] basicClass)}——唯一方法，逐字对齐上游签名。</li>
 * </ul>
 *
 * <h2>未实现</h2>
 * <ul>
 *   <li>无。这是纯接口，全部成员都在这里；实现方（模组自己的变换器、我们的 {@code Proxy}）负责体。</li>
 * </ul>
 */
public interface IClassTransformer {

    /**
     * 变换一个类的字节。
     *
     * @param name            内部名（{@code a/b/C} 形态）
     * @param transformedName 变换后的名字（上游在 {@code LaunchClassLoader} 里区分两者，未启用重命名时它等于 {@code name}）
     * @param basicClass      原始字节；<b>允许为 {@code null}</b>（类不在源上）
     * @return 变换后的字节；返回 {@code null} 表示不修改
     */
    byte[] transform(String name, String transformedName, byte[] basicClass);
}
