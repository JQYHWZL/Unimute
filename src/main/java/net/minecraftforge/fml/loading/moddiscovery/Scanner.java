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
}
