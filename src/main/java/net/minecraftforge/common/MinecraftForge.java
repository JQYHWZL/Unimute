package net.minecraftforge.common;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Forge 的全局入口（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.MinecraftForge}）。
 *
 * <p>模组加载期最常碰的那一项就是 {@link #EVENT_BUS}：{@code MinecraftForge.EVENT_BUS.addListener(this::onTick)}
 * 之类。它是<b>字段</b>而不是方法，所以类型必须在这个类里声明成上游的类型，否则字节码里的
 * {@code GETSTATIC MinecraftForge.EVENT_BUS:Lnet/minecraftforge/eventbus/api/IEventBus;} 直接链接失败。
 *
 * <p><b>我们的实现范围</b>：{@link #EVENT_BUS} 是<b>游戏事件总线</b>，与
 * {@code FMLJavaModLoadingContext.get().getModEventBus()}（每模组一条）是**两条互不投递的总线**——
 * 这与上游一致。此前两者返回同一个单例、注释却写着「不同」，是一处注释与行为相反的缺陷
 * （2026-12-20 修正）。登记与派发都是真的：游戏总线上的监听器收游戏事件，mod 总线上的收生命周期事件。
 *
 * <p>已知边界：上游的 {@code ForgeChunkManager}/{@code TerritorialStateManager} 一类静态工具类
 * 不在这里实现——它们需要 Forge 的内部状态，我们提供不了（记入我方缺口，不返回假值）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class MinecraftForge {

    /**
     * 游戏事件总线。上游是 {@code public static final IEventBus EVENT_BUS}；这里同样是字段，
     * 因为模组字节码用 {@code GETSTATIC} 取它。
     */
    public static final IEventBus EVENT_BUS = dev.unimute.host.shims.ForgeEventBus.forgeBus();

    public MinecraftForge() {}

    /**
     * 登记一个带 {@link SubscribeEvent} 方法的对象到游戏事件总线。
     *
     * <p>上游这个方法就是 {@code EVENT_BUS.register(target)}；我们转发到同一条总线，不另立一份登记表。
     */
    public static void register(Object target) {
        EVENT_BUS.register(target);
    }

    /** {@code EVENT_BUS.unregister(target)} 的便捷入口。 */
    public static void unregister(Object target) {
        EVENT_BUS.unregister(target);
    }
}
