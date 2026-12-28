package net.minecraftforge.network;

/**
 * 上游 Forge 52.1.20 的 {@code SimpleChannel}（1.21.1 线覆盖层，最小声明面）。
 *
 * <p>1.21.1 的 SimpleChannel 是 {@code Channel<Object>} + {@code SimpleConnection<Object>}，并带
 * {@code MessageBuilder<MSG,BUF>}（含 {@code StreamCodec} 与两个 toBoolean 函数式接口）。
 * 那些兄弟垫片在本线仍是 1.20.1 形状（非泛型），整串一起改是跨文件的活；这里先只保一个能编译的
 * 声明面，调用即抛带码异常，不返回假值。
 */
public abstract class SimpleChannel extends Channel {

    public SimpleChannel() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 SimpleChannel 构造，语义未实现");
    }

    public SimpleChannel build() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 上游 SimpleChannel#build，语义未实现");
    }
}
