package net.minecraftforge.network.filters;

import java.util.Map;
import java.util.function.Function;
import net.minecraft.class_2535;

/**
 * 给入站连接装原版协议修正过滤器（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类）。
 *
 * <p>上游取 {@code manager.channel().pipeline()} 后按需插入两个过滤器。本宿主的编译视图里
 * {@code class_2535} 没有可用的 {@code channel()} 入口（连接通道面未承载），所以按既定口径带码拒绝。
 */
public class NetworkFilters {

    public static void injectIfNecessary(class_2535 manager) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " NetworkFilters.injectIfNecessary：本宿主没有可注入的连接通道面（class_2535 的 channel 入口未承载）");
    }

    private NetworkFilters() {
    }
}
