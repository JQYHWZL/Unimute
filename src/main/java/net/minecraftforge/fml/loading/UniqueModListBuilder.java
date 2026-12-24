package net.minecraftforge.fml.loading;

/**
 * 上游 net.minecraftforge:fmlloader:1.20.1-47.4.28（sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class UniqueModListBuilder {
    public UniqueModListBuilder(java.util.List a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.UniqueModListBuilder#<init>(Ljava/util/List;)V");
    }

    /**
     * 上游 {@code UniqueModListBuilder.UniqueModListData}（record）：去重后的模组文件表 +
     * 「按第一个 modId 分组」的索引表。纯数据。
     */
    public record UniqueModListData(java.util.List modFiles,
            java.util.Map<String, java.util.List> modFilesByFirstId) {
    }
}
