package dev.unimute.inject;

/**
 * 类型层级查询端口：只回答一个问题——{@code from} 能不能赋给 {@code to}。
 *
 * <p>为什么是一个端口而不是自己造表：注入层判 {@code @Coerce} 的宽度需要类型层级，而层级数据只有宿主索引
 * （L3 的 {@code HostClassIndex#assignable}）有。两边各判一次会得到两个答案，而"能不能赋值"只该有一个。
 *
 * <p>三档的语义必须分开，{@link Answer#UNKNOWN} 既不是 YES 也不是 NO：
 * <ul>
 *   <li>{@link Answer#YES}——确知可赋值，宽返回放行并补 {@code CHECKCAST}；</li>
 *   <li>{@link Answer#NO}——确知不可赋值，上游在同一个位置也会拒绝，归模组缺陷；</li>
 *   <li>{@link Answer#UNKNOWN}——我们没数据（索引里查不到、链断在索引外），归加载器自己的问题。
 *       把 UNKNOWN 当 YES 会发出可能抛 {@code ClassCastException} 的强转；当 NO 会把我们的视野缺口
 *       记到模组头上。</li>
 * </ul>
 */
public interface TypeAssignability {

    /** 三档答案。 */
    enum Answer {
        YES,
        NO,
        UNKNOWN
    }

    /**
     * {@code from} 能否赋给 {@code to}（内部名，斜杠写法）。
     *
     * <p>方向：判的是「目标类型能不能赋给处理器声明的类型」——处理器声明宽、目标要窄时，目标那一侧要能赋给宽的那侧。
     */
    Answer assignable(String from, String to);

    /**
     * 这个类型在运行期**拿不拿得出字节**。
     *
     * <p>与 {@link #assignable} 是两个问题：层级能答 {@code YES}（索引里有它）不等于运行期定义得了
     * （我们可能根本没有这份垫片）。真机事故 {@code NoClassDefFoundError: class_3611} 就是这么来的——
     * 索引里有 {@code IForgeFluid}、宽返回被判成可赋值、于是给原版方法补了
     * {@code CHECKCAST IForgeFluidState}，而那条引用在链接期解析不到。
     *
     * <p>默认恒真：端口的两条既有实现（{@link #NONE} 与宿主索引那一份）对「字节」没有意见，
     * 只有装配期接过字节判据的那一层会覆盖它。
     */
    default boolean suppliable(String internalName) {
        return true;
    }

    /** 没有层级数据时的端口：一律 {@link Answer#UNKNOWN}，即"我们不知道"，不是"不可能"。 */
    TypeAssignability NONE = (from, to) -> Answer.UNKNOWN;
}
