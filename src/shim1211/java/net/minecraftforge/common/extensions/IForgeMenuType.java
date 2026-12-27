package net.minecraftforge.common.extensions;

import net.minecraft.class_1661;
import net.minecraft.class_1703;
import net.minecraft.class_2540;
import net.minecraft.class_3917;
import net.minecraft.class_7701;
import net.minecraftforge.network.IContainerFactory;

/**
 * 菜单类型的 Forge 侧工厂（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名接口；
 * 静态 {@code create} 的字节码是 {@code new MenuType(factory, FeatureFlags.DEFAULT_FLAGS)}，照抄）。
 *
 * <p>为什么它必须存在：模组注册菜单写的是
 * {@code IForgeMenuType.create((id, inv, buf) -> new MyMenu(id, inv, buf))}，
 * 没有这个类型就链接不上；而 {@code MenuType} 的构造器在原版是 {@code private}，
 * 由仓库里的 AT（{@code forge-47.4.28.cfg:258}）在编译视图里放宽成 public——运行期那份菜单类型
 * 由模组自己的构造器产生，不需要我们反射。
 *
 * <p>标志位用 {@code FeatureFlags.DEFAULT_FLAGS}（上游字节码里的 {@code f_244332_}
 * 经 {@code libs/maps/mojmap-srg} 折回 {@code DEFAULT_FLAGS}，再折到运行期 {@code field_40182}）。
 */
public interface IForgeMenuType<T> {

    static <T extends class_1703> class_3917<T> create(IContainerFactory<T> factory) {
        return new class_3917<>(factory, class_7701.field_40182);
    }

    /**
     * 上游 {@code MenuType#create(int, Inventory, FriendlyByteBuf)}（client jar 反汇编）：
     * 若这个菜单类型的工厂是 {@link IContainerFactory} 就调它的三参 {@code create}，否则退回原版二参
     * {@code method_17434}。
     *
     * <p>工厂在 {@code class_3917} 的私有字段 {@code field_17344} 里，本宿主不改原版字节，
     * 所以经反射读它一次（读不到就响亮抛，不静默当成非 IContainerFactory）。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    default T create(int windowId, class_1661 inventory, class_2540 data) {
        Object supplier = dev.unimute.host.patch.ForgeInterfaceState.fieldValue(this, "field_17344");
        if (supplier instanceof IContainerFactory) {
            return (T) ((IContainerFactory) supplier).create(windowId, inventory, data);
        }
        return (T) ((class_3917) this).method_17434(windowId, inventory);
    }
}
