package net.minecraftforge.common;

import com.mojang.serialization.Codec;
import java.util.function.Function;
import net.minecraft.class_3542;
import java.util.function.Supplier;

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
 *
 * <ul>
 *   <li>{@code default void init()} —— 留给「生成的工厂代码」在构造后做收尾，默认空体（上游就是空体）；</li>
 *   <li>{@code static <E> Codec<E> createCodecForExtensibleEnum(Supplier, Function)} —— 给可扩展枚举生成 Codec。</li>
 * </ul>
 *
 * <p><b>实现了</b>：{@link #init()} 的默认空体（与上游逐字同义：它本就该由生成代码覆盖，
 * 默认什么都不做是上游的语义，不是我们省事）。
 *
 * <p><b>成员级面对齐、行为未实现</b>：{@link #createCodecForExtensibleEnum}。上游方法体（{@code javap -c}）是
 * {@code Codec.either(Codec.STRING, Codec.INT).comapFlatMap(<两个 invokedynamic 拉姆达>)}：字符串一支按名字查、
 * 整数一支按序号查。两个拉姆达的**方法体在字节里是 invokedynamic**，读不到逐行实现，所以这里不重写一份
 * 「大概是这样」的 Codec——那样的产物在上游改了判定细节时会静默分叉。它成立的前提是
 * **枚举真的被扩展过**——本宿主不做枚举扩展（那是 ASM 生成常量的活），没有这份「运行期新增常量」的登记表，
 * 生成的 Codec 会在遇到扩展常量时把它判成非法值。所以这里抛 {@link UnsupportedOperationException}：
 * 返回一个只认编译期常量的 Codec 会让序列化静默丢字段，比抛更糟。
 */
public interface IExtensibleEnum {

    /** 上游语义：生成的工厂代码构造完枚举后调用；默认空体（本类不做枚举扩展，所以它永远保持空体）。 */
    default void init() {
    }

    /**
     * 上游：给「可扩展枚举」生成按名字解析的 Codec。
     *
     * @throws UnsupportedOperationException 恒抛：本宿主不做枚举扩展，没有运行期常量的登记表（见类注释）
     */
    static <E extends Enum<E> & class_3542> Codec<E> createCodecForExtensibleEnum(
            Supplier<E[]> values, Function<? super String, ? extends E> valueOf) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.IExtensibleEnum#createCodecForExtensibleEnum: 上游用 values/valueOf 建一个"
                        + "「名字 → 常量、找不到即报错」的 Codec，而本宿主不做枚举扩展（没有运行期新增常量的登记表），"
                        + "生成的 Codec 会把扩展常量判成非法值；只认编译期常量的 Codec 会让序列化静默丢字段");
    }
}
