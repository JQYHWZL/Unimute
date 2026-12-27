package net.fabricmc.loader.launch.knot;

import dev.unimute.boot.BootCode;
import dev.unimute.boot.BootRefusal;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.launch.knot.KnotServer}：
 * fabric-loader 的服务端启动入口。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——公开无参构造器 + 静态
 * {@code main(String[])}。
 *
 * <p>按「唯一主导原则」：knot 启动器不是运行时主导，若被选中一律以
 * {@link BootCode#BOOT_LOADER_PROFILE_REFUSED} 拒绝；本宿主目前只有客户端启动路径。
 */
public final class KnotServer {

    public KnotServer() {
    }

    public static void main(String[] args) {
        throw BootRefusal.refuse(BootCode.BOOT_LOADER_PROFILE_REFUSED,
                "KnotServer 是 fabric-loader 的服务端启动入口，不由我们执行；本宿主目前只有客户端启动路径");
    }
}
