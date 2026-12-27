package net.fabricmc.loader.launch.server;

import dev.unimute.boot.BootCode;
import dev.unimute.boot.BootRefusal;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.launch.server.FabricServerLauncher}：
 * fabric 服务端安装器的启动入口。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——公开无参构造器 + 静态
 * {@code main(String[])}。
 *
 * <p>按「唯一主导原则」：上游加载器自己的启动入口不是运行时主导，被选中一律以
 * {@link BootCode#BOOT_LOADER_PROFILE_REFUSED} 拒绝。
 */
public final class FabricServerLauncher {

    public FabricServerLauncher() {
    }

    public static void main(String[] args) {
        throw BootRefusal.refuse(BootCode.BOOT_LOADER_PROFILE_REFUSED,
                "FabricServerLauncher 是 fabric-loader 的服务端启动入口，不由我们执行");
    }
}
