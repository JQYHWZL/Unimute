// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from net.fabricmc:fabric-loader:0.20.1 sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad；不要手改，改请改生成器
package net.fabricmc.loader.impl.lib.mappingio.format;

/**
 * 上游 net.fabricmc:fabric-loader:0.20.1（sha256=d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public interface FeatureSet {
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.LocalSupport args();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.ClassSupport classes();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.ElementCommentSupport elementComments();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.MetadataSupport elementMetadata();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.MemberSupport fields();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.MetadataSupport fileMetadata();
    boolean hasFileComments();
    boolean hasNamespaces();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.MemberSupport methods();
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.NameSupport packages();
    default boolean supportsArgs() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet#supportsArgs()Z");
    }
    default boolean supportsVars() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet#supportsVars()Z");
    }
    net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.LocalSupport vars();
    public interface ClassSupport extends net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.NameSupport {
        boolean hasRepackaging();
    }
    public interface DescSupport {
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence dstDescs();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence srcDescs();
    }
    public enum ElementCommentSupport {
        NAMESPACED, SHARED, NONE;
        private ElementCommentSupport() {
        }
    }
    public enum FeaturePresence {
        REQUIRED, OPTIONAL, ABSENT;
        private FeaturePresence() {
        }
    }
    public interface LocalSupport extends net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.DescSupport, net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.NameSupport {
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence endOpIndices();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence lvIndices();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence lvtRowIndices();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence positions();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence startOpIndices();
    }
    public interface MemberSupport extends net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.DescSupport, net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.NameSupport {
    }
    public enum MetadataSupport {
        NONE, FIXED, ARBITRARY;
        private MetadataSupport() {
        }
    }
    public interface NameSupport {
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence dstNames();
        net.fabricmc.loader.impl.lib.mappingio.format.FeatureSet.FeaturePresence srcNames();
    }
}
