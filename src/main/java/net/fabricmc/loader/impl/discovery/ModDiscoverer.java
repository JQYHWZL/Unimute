package net.fabricmc.loader.impl.discovery;

public abstract class ModDiscoverer extends java.lang.Object {
    public abstract class ModScanTask extends java.util.concurrent.RecursiveTask {
    }
    public abstract class NestedModInitData extends java.lang.Object {
    }
    public abstract class RewindableInputStream extends java.io.InputStream {
        public java.nio.ByteBuffer getBuffer() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$RewindableInputStream#getBuffer()Ljava/nio/ByteBuffer;");
        }
        public int read() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$RewindableInputStream#read()I");
        }
        public int read(byte[] a0, int a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$RewindableInputStream#read([BII)I");
        }
        public void rewind() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$RewindableInputStream#rewind()V");
        }
    }
    public interface ZipEntrySource {        default net.fabricmc.loader.impl.discovery.ModDiscoverer.RewindableInputStream getInputStream() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$ZipEntrySource#getInputStream()Lnet/fabricmc/loader/impl/discovery/ModDiscoverer$RewindableInputStream;");
        }
        default java.util.zip.ZipEntry getNextEntry() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer$ZipEntrySource#getNextEntry()Ljava/util/zip/ZipEntry;");
        }
}
    public void addCandidateFinder(net.fabricmc.loader.impl.discovery.ModCandidateFinder a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer#addCandidateFinder(Lnet/fabricmc/loader/impl/discovery/ModCandidateFinder;)V");
    }

    public java.util.List discoverMods(net.fabricmc.loader.impl.FabricLoaderImpl a0, java.util.Map a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer#discoverMods(Lnet/fabricmc/loader/impl/FabricLoaderImpl;Ljava/util/Map;)Ljava/util/List;");
    }
    public ModDiscoverer(net.fabricmc.loader.impl.metadata.VersionOverrides a0, net.fabricmc.loader.impl.metadata.DependencyOverrides a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk ctor net/fabricmc/loader/impl/discovery/ModDiscoverer#<init>(Lnet/fabricmc/loader/impl/metadata/VersionOverrides;Lnet/fabricmc/loader/impl/metadata/DependencyOverrides;)V");
    }
        public java.util.List getNonFabricMods() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.discovery.ModDiscoverer#getNonFabricMods()Ljava/util/List;");
        }
}
