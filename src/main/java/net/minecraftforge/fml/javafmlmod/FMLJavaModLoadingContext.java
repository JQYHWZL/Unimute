package net.minecraftforge.fml.javafmlmod;

import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Java FML 的加载上下文（上游 1.20.1 的 {@code net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext}）。
 *
 * <p>{@code @Mod} 类的常规形态是「构造器收 {@code FMLJavaModLoadingContext} 或直接调
 * {@code FMLJavaModLoadingContext.get().getModEventBus()}」，所以这个类必须存在且 {@code getModEventBus()}
 * 返回<b>我们自己的</b>模组总线（{@code dev.unimute.host.shims.ForgeEventBus#modBus}），不返回假值、也不启动 FML。
 *
 * <p><b>上游 1.20.1 {@code javap} 原文</b>：{@code public class FMLJavaModLoadingContext extends
 * net.minecraftforge.fml.ModLoadingContext}——它是 {@code ModLoadingContext} 的<b>子类</b>。
 * 继承关系必须一致：模组写 {@code ModLoadingContext ctx = FMLJavaModLoadingContext.get();} 时，
 * 两边没有这条关系会在赋值处 {@code IncompatibleClassChangeError}。
 *
 * <p><b>已实现</b>：{@code get()}、{@code getModEventBus()}、继承来的
 * {@code getContainer()}/{@code getActiveContainer()}/{@code getActiveNamespace()}/
 * {@code registerExtensionPoint(...)}。
 *
 * <p><b>未实现</b>：上游重载的 {@code public FMLModContainer getContainer()}——返回类型是
 * {@code net.minecraftforge.fml.javafmlmod.FMLModContainer}，那个类型我们还没有垫片。
 * 后果要说清：模组若按这个更具体的返回类型调用，得到 {@code NoSuchMethodError}；
 * 按 {@code ModContainer} 接收的调用走父类那条描述符，能命中。记我方债。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class FMLJavaModLoadingContext extends net.minecraftforge.fml.ModLoadingContext {

    private static final FMLJavaModLoadingContext INSTANCE = new FMLJavaModLoadingContext();

    public static FMLJavaModLoadingContext get() {
        return INSTANCE;
    }

    /**
     * 本模组的生命周期事件总线。
     *
     * <p><b>每模组一条</b>：调用发生在哪个模组的入口点执行期，返回的就是那个模组的那一条
     * （{@code HostBridge.currentMod()} 给出 id，{@code ForgeEventBus#modBus} 按 id 缓存）。
     * 它不是 {@code MinecraftForge.EVENT_BUS}：两条总线互不投递，与上游一致。
     *
     * <p>没有模组上下文时返回「无归属」那条，它收不到按模组投递的事件；条数在启动摘要的
     * {@code ownerless=} 栏里报出来，不静默。
     */
    public IEventBus getModEventBus() {
        return dev.unimute.host.shims.ForgeEventBus.modBus(dev.unimute.host.HostBridge.currentMod());
    }

    /** 上游 {@code getContainer()}（协变返回 {@link FMLModContainer}）：活动容器就是它时返回，否则带码拒绝。 */
    @Override
    public FMLModContainer getContainer() {
        net.minecraftforge.fml.ModContainer container = super.getContainer();
        if (container instanceof FMLModContainer fml) {
            return fml;
        }
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " FMLJavaModLoadingContext#getContainer：本宿主的活动容器是 ForgeModContainers.Container，不是 FMLModContainer（JavaFML 容器链未承载）");
    }
}
