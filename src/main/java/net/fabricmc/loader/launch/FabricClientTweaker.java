package net.fabricmc.loader.launch;

import dev.unimute.boot.BootCode;
import dev.unimute.boot.BootRefusal;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.launch.FabricClientTweaker}：
 * launchwrapper 时代的客户端 tweaker（上游已弃用，0.15 只剩一个转发构造器）。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——公开无参构造器。
 *
 * <p>按「唯一主导原则」：launchwrapper tweaker 是 fabric-loader 的启动链一环，不由我们执行；
 * 一旦被实例化一律以 {@link BootCode#BOOT_LOADER_PROFILE_REFUSED} 拒绝。
 */
public final class FabricClientTweaker {

    public FabricClientTweaker() {
        throw BootRefusal.refuse(BootCode.BOOT_LOADER_PROFILE_REFUSED,
                "FabricClientTweaker 是 fabric-loader 的 launchwrapper 客户端入口，不由我们执行");
    }
}
