package net.minecraftforge.fml.loading.moddiscovery;

import net.minecraftforge.forgespi.language.ModFileScanData;

/**
 * 上游的 ASM 扫描器（{@code net.minecraftforge:fmlloader:1.20.1-47.4.28}）。
 *
 * <p>本宿主的类/注解扫描走 {@link ModClassScanner}，{@link ModFile#getScanResult()} 就是那份结果；
 * 这里 {@link #scan()} 直接返回它（上游同样是一份缓存的 {@link ModFileScanData}），
 * 不另起一套 ASM 收集链。
 */
public class Scanner {
    private final ModFile fileToScan;

    public Scanner(ModFile fileToScan) {
        this.fileToScan = fileToScan;
    }

    public ModFileScanData scan() {
        return this.fileToScan.getScanResult();
    }
    // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/Scanner
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.Scanner#equals(Ljava/lang/Object;)Z");
    }
    public net.minecraftforge.fml.loading.moddiscovery.ModFile fileToScan() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.Scanner#fileToScan()Lnet/minecraftforge/fml/loading/moddiscovery/ModFile;");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.Scanner#hashCode()I");
    }
    public net.minecraftforge.forgespi.language.ModFileScanData result() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.Scanner#result()Lnet/minecraftforge/forgespi/language/ModFileScanData;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.Scanner#toString()Ljava/lang/String;");
    }
    // endregion forge1211gen
}
