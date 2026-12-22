package net.minecraftforge.fluids;

import java.util.Optional;
import net.minecraft.class_1268;
import net.minecraft.class_1657;
import net.minecraft.class_1799;
import net.minecraft.class_1937;
import net.minecraft.class_2338;
import net.minecraft.class_2350;
import net.minecraft.class_2586;
import net.minecraft.class_2680;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * 流体搬运工具（对标 Forge 1.20.1 / 47.4.28 的 {@code net.minecraftforge.fluids.FluidUtil}）。
 *
 * <p><b>上游版本与形状</b>：{@code javap -p -s} 原文，16 个 public static 成员，逐个在本类里按同描述符声明。
 *
 * <h2>实现了哪些（真语义，按 {@code javap -c} 逐条搬）</h2>
 *
 * <ul>
 *   <li>{@link #tryFluidTransfer(IFluidHandler, IFluidHandler, int, boolean)}：先向源 {@code drain(SIMULATE)}
 *       探能抽多少，抽得到才转；</li>
 *   <li>{@link #tryFluidTransfer(IFluidHandler, IFluidHandler, FluidStack, boolean)}：同上，但先按
 *       {@code fluidStack.isFluidEqual(r drained)} 筛一遍「要的正是这种流体」；</li>
 *   <li>{@code tryFluidTransfer_Internal}：向目标 {@code fill(SIMULATE)} 得到可接受量；
 *       {@code <= 0} 直接回 {@code EMPTY}；{@code doTransfer} 时对源 {@code drain(EXECUTE)}，
 *       非空再向目标 {@code fill(EXECUTE)} 并把<b>实际</b>接受量写回返回值。这三条是整族搬运的核心，
 *       语义错一处就会「抽走了却没灌进去」——所以按字节码的分支顺序写，不做「等价简化」。</li>
 * </ul>
 *
 * <h2>能力读取这一档（2026-12-22 补）</h2>
 *
 * <p>{@link #getFluidHandler(class_1799)}、{@link #getFluidHandler(class_1937, class_2338, class_2350)}、
 * {@link #getFluidContained(class_1799)} 三条按上游实现。前提条件是两条同时成立：能力派发已落地
 * （{@code host/patch} 的 donor 把 {@code getCapability} 补进 {@code class_1799}/{@code class_2586}），
 * **且**编译视图按全量装了同一份补丁面（否则 at-view 里根本没有这些成员，写了编不过）。
 * 三条都不需要任何新垫片类。
 *
 * <h2>没实现哪些，以及为什么（B 栏：声明即抛，带码 + 缺的能力名）</h2>
 *
 * <p>其余 11 个成员要<b>能力包装器</b>：{@code FluidBlockWrapper}、{@code BlockWrapper}、
 * {@code BucketPickupHandlerWrapper}（把原版流体方块/桶包装成 {@code IFluidHandler}），以及由
 * {@link ItemHandlerHelper} 那侧完成的「放回容器」。三个包装器本仓都还没有。所以这些成员
 * <b>存在、可链接、调用即抛</b> {@code SHIM_MEMBER_UNIMPLEMENTED: FluidUtil#<名>}，
 * 不返回 {@code LazyOptional.empty()}、不返回 {@code FluidActionResult.FAILURE}——
 * 那两种「假成功/假失败」会让模组把「我们没做到」当成「这个物品没有流体能力」，
 * 于是静默换一条路走，而日志里什么都没有。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class FluidUtil {

    /** 所有 B 栏成员共用的缺能力名：两处依赖一起说清，读的人不用去翻别处。 */
    private static final String CAPABILITY_ABSENT =
            "缺 ForgeCapabilities 与物品/方块能力派发（common/capabilities 归 L5e、能力补丁面归 L4）";

    private FluidUtil() {
    }

    /**
     * 把 {@code fluidSource} 里的流体搬进 {@code fluidDestination}。
     *
     * @return 实际搬走的那一份（{@code SIMULATE} 时是「将要搬走」的那一份）；搬不动为 {@link FluidStack#EMPTY}
     */
    public static FluidStack tryFluidTransfer(IFluidHandler fluidDestination, IFluidHandler fluidSource,
            int maxAmount, boolean doTransfer) {
        FluidStack drainable = fluidSource.drain(maxAmount, FluidAction.SIMULATE);
        return drainable.isEmpty()
                ? FluidStack.EMPTY
                : tryFluidTransfer_Internal(fluidDestination, fluidSource, drainable, doTransfer);
    }

    /**
     * 搬指定流体：源里抽出来的必须与 {@code fluidStack} 是同一种，否则不搬。
     *
     * @return 同 {@link #tryFluidTransfer(IFluidHandler, IFluidHandler, int, boolean)}
     */
    public static FluidStack tryFluidTransfer(IFluidHandler fluidDestination, IFluidHandler fluidSource,
            FluidStack fluidStack, boolean doTransfer) {
        FluidStack drainable = fluidSource.drain(fluidStack, FluidAction.SIMULATE);
        return drainable.isEmpty() || !fluidStack.isFluidEqual(drainable)
                ? FluidStack.EMPTY
                : tryFluidTransfer_Internal(fluidDestination, fluidSource, drainable, doTransfer);
    }

    /** 上游同名私有入口，分支顺序照 {@code javap -c}：可接受量为 0 直接回空，不做任何 drain。 */
    private static FluidStack tryFluidTransfer_Internal(IFluidHandler fluidDestination, IFluidHandler fluidSource,
            FluidStack drainable, boolean doTransfer) {
        int fillableAmount = fluidDestination.fill(drainable, FluidAction.SIMULATE);
        if (fillableAmount <= 0) {
            return FluidStack.EMPTY;
        }
        drainable.setAmount(fillableAmount);
        if (!doTransfer) {
            return drainable;
        }
        FluidStack drained = fluidSource.drain(drainable, FluidAction.EXECUTE);
        if (!drained.isEmpty()) {
            drained.setAmount(fluidDestination.fill(drained, FluidAction.EXECUTE));
            return drained;
        }
        return FluidStack.EMPTY;
    }

    /** <b>未实现</b>：要先按方块位置取流体能力。 */
    public static boolean interactWithFluidHandler(class_1657 player, class_1268 hand, class_1937 level,
            class_2338 pos, class_2350 direction) {
        throw unimplemented("interactWithFluidHandler(Player,InteractionHand,Level,BlockPos,Direction)");
    }

    /** <b>未实现</b>：要按手上的物品取流体能力。 */
    public static boolean interactWithFluidHandler(class_1657 player, class_1268 hand, IFluidHandler handler) {
        throw unimplemented("interactWithFluidHandler(Player,InteractionHand,IFluidHandler)");
    }

    /** <b>未实现</b>：要取物品的 {@code IFluidHandlerItem}。 */
    public static FluidActionResult tryFillContainer(class_1799 container, IFluidHandler fluidSource, int maxAmount,
            class_1657 player, boolean doDrain) {
        throw unimplemented("tryFillContainer");
    }

    /** <b>未实现</b>：同上。 */
    public static FluidActionResult tryEmptyContainer(class_1799 container, IFluidHandler fluidSource, int maxAmount,
            class_1657 player, boolean doDrain) {
        throw unimplemented("tryEmptyContainer");
    }

    /** <b>未实现</b>：同上，且还要往 {@code IItemHandler} 里放回容器。 */
    public static FluidActionResult tryFillContainerAndStow(class_1799 container, IFluidHandler fluidSource,
            IItemHandler inventory, int maxAmount, class_1657 player, boolean doDrain) {
        throw unimplemented("tryFillContainerAndStow");
    }

    /** <b>未实现</b>：同上。 */
    public static FluidActionResult tryEmptyContainerAndStow(class_1799 container, IFluidHandler fluidSource,
            IItemHandler inventory, int maxAmount, class_1657 player, boolean doDrain) {
        throw unimplemented("tryEmptyContainerAndStow");
    }

    /**
     * 物品侧的流体能力（上游一句：{@code return itemStack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)}）。
     *
     * <p>{@code ItemStack#getCapability} 是 Forge 给原版类补的**成员**（{@code host/patch} 的 donor 补进
     * {@code class_1799}，两条重载都有）。编译视图现在按全量装同一份补丁面，所以这里能直接写；
     * 不折成 {@code LazyOptional.empty()}——「没有能力」与「我们没做」在调用方看来必须可分。
     */
    public static LazyOptional<IFluidHandlerItem> getFluidHandler(class_1799 itemStack) {
        return itemStack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM);
    }

    /**
     * 方块侧的流体能力。上游三步：取状态 → **有方块实体才继续** → {@code getCapability(FLUID_HANDLER, side)}。
     *
     * <p>「先看状态里有没有方块实体」这一步不能省：对着一个不该有方块实体的方块去查是白费，而且会把
     * 「这个方块没有能力」这条事实搅成「查了但没有」。
     */
    public static LazyOptional<IFluidHandler> getFluidHandler(class_1937 level, class_2338 pos,
            class_2350 direction) {
        class_2680 state = level.method_8320(pos);
        if (!state.method_31709()) {
            return LazyOptional.empty();
        }
        class_2586 blockEntity = level.method_8321(pos);
        return blockEntity == null
                ? LazyOptional.empty()
                : blockEntity.getCapability(ForgeCapabilities.FLUID_HANDLER, direction);
    }

    /**
     * 这件物品里装着什么流体（上游：拷成 1 个 → 取流体能力 → {@code drain(MAX_VALUE, SIMULATE)}）。
     *
     * <p>{@code SIMULATE} 是上游原文：这里只问「装着什么」，不许动那件物品。
     */
    public static Optional<FluidStack> getFluidContained(class_1799 itemStack) {
        if (itemStack.method_7960()) {
            return Optional.empty();
        }
        class_1799 single = ItemHandlerHelper.copyStackWithSize(itemStack, 1);
        Optional<FluidStack> contained = getFluidHandler(single)
                .map(handler -> handler.drain(Integer.MAX_VALUE, FluidAction.SIMULATE));
        return contained.filter(fluid -> !fluid.isEmpty());
    }

    /** <b>未实现</b>：要按方块位置取流体能力，且会真的改世界。 */
    public static FluidActionResult tryPickUpFluid(class_1799 emptyContainer, class_1657 player, class_1937 level,
            class_2338 pos, class_2350 direction) {
        throw unimplemented("tryPickUpFluid");
    }

    /** <b>未实现</b>：要取物品的流体能力，并把流体放进世界。 */
    public static FluidActionResult tryPlaceFluid(class_1657 player, class_1937 level, class_1268 hand,
            class_2338 pos, class_1799 container, FluidStack fluidStack) {
        throw unimplemented("tryPlaceFluid(Player,Level,InteractionHand,BlockPos,ItemStack,FluidStack)");
    }

    /** <b>未实现</b>：同上的「直接给一个处理器」版本，仍要改世界。 */
    public static boolean tryPlaceFluid(class_1657 player, class_1937 level, class_1268 hand, class_2338 pos,
            IFluidHandler handler, FluidStack fluidStack) {
        throw unimplemented("tryPlaceFluid(Player,Level,InteractionHand,BlockPos,IFluidHandler,FluidStack)");
    }

    /** <b>未实现</b>：要按方块状态判断「放流体前该不该先破坏这个方块」。 */
    public static void destroyBlockOnFluidPlacement(class_1937 level, class_2338 pos) {
        throw unimplemented("destroyBlockOnFluidPlacement");
    }

    /** <b>未实现</b>：要按流体查「装满它的桶」这件物品（注册表 + 物品面）。 */
    public static class_1799 getFilledBucket(FluidStack fluidStack) {
        throw unimplemented("getFilledBucket");
    }

    private static UnsupportedOperationException unimplemented(String member) {
        return new UnsupportedOperationException(
                dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + ": FluidUtil#" + member + " —— "
                        + CAPABILITY_ABSENT);
    }
}
