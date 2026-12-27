package net.fabricmc.loader.impl.discovery;

public abstract class ModDiscoverer extends java.lang.Object {
    public abstract class ModScanTask extends java.util.concurrent.RecursiveTask {
    }
    public abstract class NestedModInitData extends java.lang.Object {
    }
    public abstract class RewindableInputStream extends java.io.InputStream {
    }
    public interface ZipEntrySource {}
    public void addCandidateFinder(net.fabricmc.loader.impl.discovery.ModCandidateFinder a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer#addCandidateFinder(Lnet/fabricmc/loader/impl/discovery/ModCandidateFinder;)V");
    }

    public java.util.List discoverMods(net.fabricmc.loader.impl.FabricLoaderImpl a0, java.util.Map a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " bulk shim net/fabricmc/loader/impl/discovery/ModDiscoverer#discoverMods(Lnet/fabricmc/loader/impl/FabricLoaderImpl;Ljava/util/Map;)Ljava/util/List;");
    }
}
