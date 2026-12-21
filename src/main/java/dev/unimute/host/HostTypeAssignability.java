package dev.unimute.host;

import dev.unimute.inject.TypeAssignability;
import dev.unimute.preflight.host.HostClassIndex;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * 类型层级端口在宿主侧的实现：把 L3 索引的三态答案<b>原样</b>转给注入层。
 *
 * <p>为什么不在这里自己算层级：{@code HostClassIndex#assignable} 是「能不能赋值」这个问题的唯一数据来源，
 * 两边各算一次会得到两个答案，而「能不能赋值」只该有一个。这一层只做三态的一一对应，不做任何判据。
 *
 * <p>三态必须一一对应、不许折：{@code UNKNOWN} 既不是 YES 也不是 NO——它是加载器自己的问题（我们没数据），
 * 折成 YES 会在运行期抛 {@code ClassCastException}，折成 NO 会把我们的视野缺口记到模组头上。
 */
final class HostTypeAssignability implements TypeAssignability {

    private final HostClassIndex index;

    private HostTypeAssignability(HostClassIndex index) {
        this.index = Objects.requireNonNull(index, "index");
    }

    /** 用本次加载真正在用的那份索引接线；要求索引必须存在，没有索引就不是「没数据」而是装配错了。 */
    static TypeAssignability of(JarInjectionTargetRegistry registry) {
        Objects.requireNonNull(registry, "registry");
        return new HostTypeAssignability(registry.index());
    }

    /** 用一份裸索引接线（评测 harness 只拿得到索引时）。 */
    static TypeAssignability of(HostClassIndex index) {
        return new HostTypeAssignability(index);
    }

    /**
     * 加一道「这个类型运行期取不取得到字节」的闸：取不到时一律答 {@link Answer#UNKNOWN}，不答 YES。
     *
     * <p>为什么需要它：索引里**有**这个类不等于运行期**能定义**它。真机上 {@code IForgeFluid} 在索引里有条目
     * （桩），于是 {@code @Coerce} 的宽返回被判成 YES，我们给原版方法补了
     * {@code CHECKCAST IForgeFluidState}——那条引用在链接期解析不到，崩在 {@code Registries.<clinit>}，
     * 栈上看不出这是我们补的。答 UNKNOWN 的那一刻，注入层会按「加载器自己的问题」带码拒绝这一条，
     * 既不写引用，也不把账记到模组头上。
     *
     * @param inner       真正的层级判据（{@link HostClassIndex} 那一份）
     * @param suppliable  这个类型运行期能不能取出字节（垫片字节或模组自带）
     */
    static TypeAssignability requiringSuppliable(TypeAssignability inner, Predicate<String> suppliable) {
        Objects.requireNonNull(inner, "inner");
        Objects.requireNonNull(suppliable, "suppliable");
        return new TypeAssignability() {
            @Override
            public Answer assignable(String from, String to) {
                return suppliable.test(to) ? inner.assignable(from, to) : Answer.UNKNOWN;
            }

            @Override
            public boolean suppliable(String internalName) {
                return suppliable.test(internalName);
            }
        };
    }

    @Override
    public Answer assignable(String from, String to) {
        return switch (index.assignable(from, to)) {
            case YES -> Answer.YES;
            case NO -> Answer.NO;
            case UNKNOWN -> Answer.UNKNOWN;
        };
    }
}
