package net.minecraftforge.forgespi.locating;

/**
 * 上游 net.minecraftforge:forgespi:7.0.1（sha256=2298eaba25d066afd9b329de7f75e7bf78ef47f3045e6ecb0e40428d875e4b84）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface IModLocator extends net.minecraftforge.forgespi.locating.IModProvider {
    java.util.List scanMods();

    /** 上游 {@code IModLocator.ModFileOrException}（record）：定位结果要么是文件、要么是加载异常。纯数据。 */
    record ModFileOrException(IModFile file, ModFileLoadingException ex) {
    }
}
