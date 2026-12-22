package net.minecraftforge.items;

import dev.unimute.failure.HostCodes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.class_1799;
import net.minecraft.class_2487;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * 对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.items.ItemStackHandler}：**内存里的物品容器**。
 *
 * <p>create 在 `<clinit>` 里就 `new` 它（物品属性、过滤器的容器），所以这个类的容器语义必须是真的，
 * 不能是骨架：{@link #getSlots()}、{@link #getStackInSlot(int)}、{@link #insertItem}、
 * {@link #extractItem}、{@link #getSlotLimit(int)} 全按上游的**余量/实取**语义实现。
 *
 * <p><b>语义依上游</b>：`insertItem` 返回**没放进去的余量**（不是 boolean，也不是放下去了多少），
 * `extractItem` 返回**实际取出的那一份**；`simulate=true` 只算不动，且**不改任何槽**。
 *
 * <p><b>已核的名字</b>（`mojmap-intermediary` 成员行，与 `class_1799` 的官方名两两对齐）：
 * {@code copy}=`method_7972`、{@code isEmpty}=`method_7960`、{@code getCount}=`method_7947`、
 * {@code setCount}=`method_7939`、{@code shrink}=`method_7934`、{@code grow}=`method_7933`、
 * {@code split}=`method_7971`、{@code getMaxStackSize}=`method_7914`。
 * **行为未做字节码核验**（我们手头的索引 jar 没有 Code 属性，真客户端 jar 是混淆名）——
 * 这一条写在 javadoc 里而不是留在心里：名字核了、行为没核。
 *
 * <p><b>没做的</b>：{@link #serializeNBT()} / {@link #deserializeNBT(class_2487)} 抛
 * {@code ITEM_HANDLER_NBT_UNSUPPORTED} 并写明「内存容器可用、落盘不可用」。
 * 上游的 `protected NonNullList stacks` 字段也不声明（我们不知道 `class_2371` 的强制类型工厂名），
 * 依赖它的子类会拿到 {@code NoSuchFieldError}——那是成员缺口，比一个类型对不上的假字段好查。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class ItemStackHandler implements IItemHandler, IItemHandlerModifiable, INBTSerializable<class_2487> {

    /** 落盘/读盘没实现（内存容器可用）：带码，不返回假值。 */

    private final List<class_1799> stacks;

    private int size;

    public ItemStackHandler() {
        this(1);
    }

    public ItemStackHandler(int size) {
        this.size = size;
        this.stacks = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            stacks.add(class_1799.field_8037);
        }
    }

    /**
     * 上游 {@code ItemStackHandler(NonNullList<ItemStack>)}（intermediary {@code (Lnet/minecraft/class_2371;)V}）：
     * 按已有内容建，大小取内容条数。
     *
     * <p>参数类型必须是 {@code class_2371}（{@code NonNullList}）而不是 {@code List}——模组按上游描述符
     * {@code (Lnet/minecraft/class_2371;)V} 链接，写成 {@code List} 就是 {@code NoSuchMethodError}
     * （看起来像「没实现」，实际是签名写窄了）。{@code NonNullList} 是 {@code List} 的子类，内部照旧装箱。
     */
    public ItemStackHandler(net.minecraft.class_2371<class_1799> contents) {
        this.size = contents.size();
        this.stacks = new ArrayList<>(contents);
    }

    /** 改大小：多出来的槽补空栈，缩小时丢弃尾部内容（上游同）。 */
    public void setSize(int size) {
        this.size = size;
        while (stacks.size() < size) {
            stacks.add(class_1799.field_8037);
        }
        while (stacks.size() > size) {
            stacks.remove(stacks.size() - 1);
        }
    }

    @Override
    public void setStackInSlot(int slot, class_1799 stack) {
        validateSlotIndex(slot);
        stacks.set(slot, stack);
        onContentsChanged(slot);
    }

    @Override
    public int getSlots() {
        return size;
    }

    @Override
    public class_1799 getStackInSlot(int slot) {
        validateSlotIndex(slot);
        return stacks.get(slot);
    }

    @Override
    public class_1799 insertItem(int slot, class_1799 stack, boolean simulate) {
        if (stack.method_7960()) {
            return class_1799.field_8037;
        }
        validateSlotIndex(slot);
        if (!isItemValid(slot, stack)) {
            return stack;
        }
        class_1799 existing = stacks.get(slot);
        int limit = getStackLimit(slot, stack);
        if (!existing.method_7960()) {
            if (!class_1799.method_31577(existing, stack)) {
                return stack;
            }
            limit -= existing.method_7947();
        }
        if (limit <= 0) {
            return stack;
        }
        boolean full = stack.method_7947() > limit;
        class_1799 remainder = full ? copyWithSize(stack, stack.method_7947() - limit) : class_1799.field_8037;
        if (!simulate) {
            if (existing.method_7960()) {
                stacks.set(slot, full ? copyWithSize(stack, limit) : stack.method_7972());
            } else {
                existing.method_7933(full ? limit : stack.method_7947());
            }
            onContentsChanged(slot);
        }
        return remainder;
    }

    @Override
    public class_1799 extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return class_1799.field_8037;
        }
        validateSlotIndex(slot);
        class_1799 existing = stacks.get(slot);
        if (existing.method_7960()) {
            return class_1799.field_8037;
        }
        int toExtract = Math.min(amount, existing.method_7947());
        class_1799 taken;
        if (existing.method_7947() <= toExtract) {
            taken = existing.method_7972();
            if (!simulate) {
                stacks.set(slot, class_1799.field_8037);
                onContentsChanged(slot);
            }
        } else {
            taken = copyWithSize(existing, toExtract);
            if (!simulate) {
                existing.method_7934(toExtract);
                onContentsChanged(slot);
            }
        }
        return taken;
    }

    /**
     * 复制一份指定数量的栈，**不改入参**。上游 {@code ItemStackHandler} 的 insertItem/extractItem 用
     * {@code copyWithSize}（copy + setCount），不是 {@code split}——{@code split} 会就地 shrink 原栈，
     * 等于静默改调用方手上的物品计数（D-23/D-24：物品凭空消失/翻倍）。
     */
    private static class_1799 copyWithSize(class_1799 stack, int count) {
        class_1799 copy = stack.method_7972();
        copy.method_7939(count);
        return copy;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    /** 某个槽对某份物品的实际上限（上游被子类覆写的那个点）。 */
    protected int getStackLimit(int slot, class_1799 stack) {
        return Math.min(getSlotLimit(slot), stack.method_7914());
    }

    @Override
    public boolean isItemValid(int slot, class_1799 stack) {
        return true;
    }

    /** 内存容器可用、落盘不可用：抛并写明这一刀切在哪（只抛不说是又一次归因错误）。 */
    @Override
    public class_2487 serializeNBT() {
        throw new UnsupportedOperationException(HostCodes.ITEM_HANDLER_NBT_UNSUPPORTED
                + ": 内存容器（getSlots/insertItem/extractItem/setStackInSlot）可用，但 NBT 落盘不可用——"
                + "我们还没有「物品栈 ↔ NBT」的完整链路；这次调用没有写任何东西");
    }

    @Override
    public void deserializeNBT(class_2487 tag) {
        throw new UnsupportedOperationException(HostCodes.ITEM_HANDLER_NBT_UNSUPPORTED
                + ": 内存容器可用，但从 NBT 读回不可用——还没有「NBT ↔ 物品栈」的完整链路；这次调用没有改任何槽");
    }

    protected void validateSlotIndex(int slot) {
        if (slot < 0 || slot >= size) {
            throw new IndexOutOfBoundsException("槽 " + slot + " 超出范围 0.." + (size - 1) + "（共 " + size + " 个槽）");
        }
    }

    /** 内容变了：上游留给子类做缓存失效的钩子，默认什么都不做是有意的（没有缓存要失效）。 */
    protected void onContentsChanged(int slot) {
        // 上游是空方法：子类覆写它做自己的缓存失效。这里同样为空——不是丢数据，是没有数据要丢。
    }
    // region generated by tools/shim-gen from net.minecraftforge:forge:1.20.1-47.4.28:universal sha256=9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97；不要手改，改请改生成器
    protected void onLoad() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.ItemStackHandler#onLoad()V");
    }
    public ItemStackHandler() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.ItemStackHandler#<init>()V");
    }
    public ItemStackHandler(int a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.ItemStackHandler#<init>(I)V");
    }
    public ItemStackHandler(net.minecraft.class_2371 a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.items.ItemStackHandler#<init>(Lnet/minecraft/core/NonNullList;)V");
    }
    // endregion generated by tools/shim-gen
}
