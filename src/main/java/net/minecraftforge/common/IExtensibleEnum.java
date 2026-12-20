package net.minecraftforge.common;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.IExtensibleEnum}：
 * 让枚举在运行期能被 Forge 用 ASM「加常量」的标记接口。
 *
 * <h2>为什么必须存在</h2>
 *
 * <p>接口注入表里它同样在册（{@code class_1657} 那批之外的一条）。缺席时，实现它的模组枚举在 link 期
 * 拿不到这个接口，直接 {@code NoClassDefFoundError}。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/IExtensibleEnum.java}。两个成员：
 * <ul>
 *   <li>{@code default void init()} —— 留给「生成的工厂代码」在构造后做收尾，默认空体（上游就是空体）；</li>
 *   <li>{@code static <E> Codec<E> createCodecForExtensibleEnum(Supplier, Function)} —— 给可扩展枚举生成 Codec。</li>
 * </ul>
 *
 * <p><b>实现了</b>：{@link #init()} 的默认空体（与上游逐字同义：它本就该由生成代码覆盖，
 * 默认什么都不做是上游的语义，不是我们省事）。
 *
 * <p><b>没实现</b>：{@code createCodecForExtensibleEnum}。它要拼
 * {@code com.mojang.serialization.Codec} 与 {@code StringRepresentable} 一整套，且只在**真的扩展过枚举**
 * 的宿主里成立；本宿主不做枚举扩展（那是 ASM 生成常量的活）。**不声明** = 调用即
 * {@code NoSuchMethodError}，比返回一个空 Codec（会让序列化静默丢字段）更安全。
 */
public interface IExtensibleEnum {

    /** 上游语义：生成的工厂代码构造完枚举后调用；默认空体（本类不做枚举扩展，所以它永远保持空体）。 */
    default void init() {
    }
}
