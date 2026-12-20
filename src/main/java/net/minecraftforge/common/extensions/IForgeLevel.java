package net.minecraftforge.common.extensions;

/**
 * 上游 Forge 47.4.28 的 {@code IForgeLevel}：接口注入到 {@code class_1937}（Level）上。
 *
 * <h2>成员级：本版本没有可声明的成员（与上游一致）</h2>
 *
 * <p>对照 Forge 本体 1.20.x 的 {@code common/extensions/IForgeLevel.java}：该接口**没有任何
 * {@code default}/{@code static} 方法**——它的成员都是注入后由补丁类直接提供的实现，不是接口默认值。
 * 因此这里保持空接口是**与上游一致**，不是「只给类型没给成员」的中间态。
 */
public interface IForgeLevel {
}
