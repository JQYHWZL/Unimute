package net.fabricmc.loader.launch.knot;

import dev.unimute.boot.BootCode;
import dev.unimute.boot.BootRefusal;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.launch.knot.KnotClient}：
 * fabric-loader 的客户端启动入口。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——公开无参构造器 + 静态
 * {@code main(String[])}。
 *
 * <p>按「唯一主导原则」：Fabric 的 knot 启动器不是运行时主导，模组（或启动脚本）若选中它，
 * 一律以 {@link BootCode#BOOT_LOADER_PROFILE_REFUSED} 拒绝——启动只走
 * {@code dev.unimute.boot.UnimuteEntry}。这里不委派 {@code net.minecraft.client.main.Main}：
 * 那样会把「谁拉起的游戏」再次交给原版类加载器。
 */
public final class KnotClient {

    public KnotClient() {
    }

    public static void main(String[] args) {
        throw BootRefusal.refuse(BootCode.BOOT_LOADER_PROFILE_REFUSED,
                "KnotClient 是 fabric-loader 的启动入口，不由我们执行；启动只走 dev.unimute.boot.UnimuteEntry");
    }
}
