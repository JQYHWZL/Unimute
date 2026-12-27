package net.minecraftforge.items.wrapper;

import net.minecraft.class_1263;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraftforge.items.IItemHandlerModifiable;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.items.wrapper.RecipeWrapper}：
 * 把 {@link IItemHandlerModifiable} 包成原版的 {@code Container}，好让原版配方匹配那套按
 * {@code Container} 取槽的代码读到物品。
 *
 * <p>1.20.1 的原版类型就是 {@code net.minecraft.world.Container}（intermediary {@code class_1263}）。
 * **任务书里提到的 {@code class_8786}（{@code RecipeInput}）在 1.20.1 的 intermediary jar 里不存在**，
 * 那是 1.20.2 之后的类型；所以这里按实际存在的 {@code class_1263} 写。
 *
 * <p><b>语义照上游</b>：
 * <ul>
 *   <li>{@code removeItem} 直接在被包容器的堆上 {@code split}，因此会**就地改掉**那个槽——上游如此；</li>
 *   <li>{@code removeItemNoUpdate} 先取再写空栈，走的是被包容器的写入口；</li>
 *   <li>文末五个成员（{@code getMaxStackSize}/{@code setChanged}/{@code stillValid}/{@code startOpen}/
 *       {@code stopOpen}）上游注释写明「原版配方面不会调用它们」，返回值取上游的中性值；
 *       这不是我们伪造的结果，而是上游对这些「配方匹配用不到」的成员给出的固定答复。</li>
 * </ul>
 *
 * <p><b>已核的名字</b>（{@code mojmap-intermediary-a577a487} 成员行 + {@code javap} 两两对齐）：
 * {@code getContainerSize}=`method_5439`、{@code isEmpty}=`method_5442`、{@code getItem}=`method_5438`、
 * {@code removeItem}=`method_5434`、{@code removeItemNoUpdate}=`method_5441`、{@code setItem}=`method_5447`、
 * {@code canPlaceItem}=`method_5437`、{@code getMaxStackSize}=`method_5444`、{@code setChanged}=`method_5431`、
 * {@code stillValid}=`method_5443`、{@code startOpen}=`method_5435`、{@code stopOpen}=`method_5432`；
 * {@code clearContent}=`method_5448`（来自父接口 {@code class_3829} / {@code Clearable}）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class RecipeWrapper implements class_1263 {

    protected final IItemHandlerModifiable inv;

    public RecipeWrapper(IItemHandlerModifiable inv) {
        this.inv = inv;
    }

    /** 容器大小：等于被包容器的槽位数。 */
    @Override
    public int method_5439() {
        return inv.getSlots();
    }

    /** 第 {@code slot} 个槽的物品——是被包容器的那一份引用，不是拷贝。 */
    @Override
    public class_1799 method_5438(int slot) {
        return inv.getStackInSlot(slot);
    }

    /** 从槽里切走 {@code count} 个并返回切下来的那份；空槽给空栈。切的是容器里真实的堆。 */
    @Override
    public class_1799 method_5434(int slot, int count) {
        class_1799 stack = inv.getStackInSlot(slot);
        return stack.method_7960() ? class_1799.field_8037 : stack.method_7971(count);
    }

    /** 直接覆盖某个槽。 */
    @Override
    public void method_5447(int slot, class_1799 stack) {
        inv.setStackInSlot(slot, stack);
    }

    /** 把这个槽整个取走（先读、再写空栈），返回取走的那一份。 */
    @Override
    public class_1799 method_5441(int index) {
        class_1799 s = method_5438(index);
        if (s.method_7960()) {
            return class_1799.field_8037;
        }
        method_5447(index, class_1799.field_8037);
        return s;
    }

    /** 所有槽都空才叫空。 */
    @Override
    public boolean method_5442() {
        for (int i = 0; i < inv.getSlots(); i++) {
            if (!inv.getStackInSlot(i).method_7960()) {
                return false;
            }
        }
        return true;
    }

    /** 这个槽收不收这种物品：交给被包容器的接受性判断。 */
    @Override
    public boolean method_5437(int slot, class_1799 stack) {
        return inv.isItemValid(slot, stack);
    }

    /** 清空全部槽。 */
    @Override
    public void method_5448() {
        for (int i = 0; i < inv.getSlots(); i++) {
            inv.setStackInSlot(i, class_1799.field_8037);
        }
    }

    // 以下五个成员原版配方面不调用（上游注释原文如此）；返回值取上游的中性值，不参与任何判断。
    @Override
    public int method_5444() {
        return 0;
    }

    @Override
    public void method_5431() {
        // 上游为空方法：配方匹配不改容器版本，没有要通知的一方。
    }

    @Override
    public boolean method_5443(class_1657 player) {
        return false;
    }

    @Override
    public void method_5435(class_1657 player) {
        // 上游为空方法：配方匹配不打开界面。
    }

    @Override
    public void method_5432(class_1657 player) {
        // 上游为空方法：配方匹配不关闭界面。
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code m_6643_()I}；未实现，调用即抛。 */
    public int m_6643_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6643_ capability=stub");
    }

    /** 上游成员 {@code m_8020_(I)Lnet/minecraft/world/item/ItemStack;}；未实现，调用即抛。 */
    public net.minecraft.class_1799 m_8020_(int a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_8020_ capability=stub");
    }

    /** 上游成员 {@code m_7407_(II)Lnet/minecraft/world/item/ItemStack;}；未实现，调用即抛。 */
    public net.minecraft.class_1799 m_7407_(int a0, int a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_7407_ capability=stub");
    }

    /** 上游成员 {@code m_6836_(ILnet/minecraft/world/item/ItemStack;)V}；未实现，调用即抛。 */
    public void m_6836_(int a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6836_ capability=stub");
    }

    /** 上游成员 {@code m_8016_(I)Lnet/minecraft/world/item/ItemStack;}；未实现，调用即抛。 */
    public net.minecraft.class_1799 m_8016_(int a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_8016_ capability=stub");
    }

    /** 上游成员 {@code m_7983_()Z}；未实现，调用即抛。 */
    public boolean m_7983_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_7983_ capability=stub");
    }

    /** 上游成员 {@code m_7013_(ILnet/minecraft/world/item/ItemStack;)Z}；未实现，调用即抛。 */
    public boolean m_7013_(int a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_7013_ capability=stub");
    }

    /** 上游成员 {@code m_6211_()V}；未实现，调用即抛。 */
    public void m_6211_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6211_ capability=stub");
    }

    /** 上游成员 {@code m_6893_()I}；未实现，调用即抛。 */
    public int m_6893_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6893_ capability=stub");
    }

    /** 上游成员 {@code m_6596_()V}；未实现，调用即抛。 */
    public void m_6596_() {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6596_ capability=stub");
    }

    /** 上游成员 {@code m_6542_(Lnet/minecraft/world/entity/player/Player;)Z}；未实现，调用即抛。 */
    public boolean m_6542_(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_6542_ capability=stub");
    }

    /** 上游成员 {@code m_5856_(Lnet/minecraft/world/entity/player/Player;)V}；未实现，调用即抛。 */
    public void m_5856_(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_5856_ capability=stub");
    }

    /** 上游成员 {@code m_5785_(Lnet/minecraft/world/entity/player/Player;)V}；未实现，调用即抛。 */
    public void m_5785_(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.items.wrapper.RecipeWrapper member=m_5785_ capability=stub");
    }
    // region forge1211gen net/minecraftforge/items/wrapper/RecipeWrapper
    public boolean canPlaceItem(int a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#canPlaceItem(ILnet/minecraft/class_1799;)Z");
    }
    public void clearContent() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#clearContent()V");
    }
    public int getContainerSize() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#getContainerSize()I");
    }
    public net.minecraft.class_1799 getItem(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#getItem(I)Lnet/minecraft/class_1799;");
    }
    public int getMaxStackSize() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#getMaxStackSize()I");
    }
    public boolean isEmpty() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#isEmpty()Z");
    }
    public net.minecraft.class_1799 removeItem(int a0, int a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#removeItem(II)Lnet/minecraft/class_1799;");
    }
    public net.minecraft.class_1799 removeItemNoUpdate(int a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#removeItemNoUpdate(I)Lnet/minecraft/class_1799;");
    }
    public void setChanged() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#setChanged()V");
    }
    public void setItem(int a0, net.minecraft.class_1799 a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#setItem(ILnet/minecraft/class_1799;)V");
    }
    public void startOpen(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#startOpen(Lnet/minecraft/class_1657;)V");
    }
    public boolean stillValid(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#stillValid(Lnet/minecraft/class_1657;)Z");
    }
    public void stopOpen(net.minecraft.class_1657 a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.wrapper.RecipeWrapper#stopOpen(Lnet/minecraft/class_1657;)V");
    }
    // endregion forge1211gen
}
