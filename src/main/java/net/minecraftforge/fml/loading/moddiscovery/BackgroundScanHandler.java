/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading.moddiscovery;

import com.mojang.logging.LogUtils;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraftforge.fml.loading.ImmediateWindowHandler;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.slf4j.Logger;

/**
 * 后台扫描模组文件的执行器（对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，
 * 按反编译源对齐）：单线程守护线程池，逐个提交、记录状态，等待时按 50ms 轮询直到完成或超时（10 分钟）。
 */
public class BackgroundScanHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final ExecutorService modContentScanner;
    private final List<ModFile> pendingFiles;
    private final List<ModFile> scannedFiles;
    private final List<ModFile> allFiles;
    private final List<ModFile> modFiles;
    private ScanStatus status;
    private LoadingModList loadingModList;

    public BackgroundScanHandler(List<ModFile> modFiles) {
        this.modFiles = modFiles;
        this.modContentScanner = Executors.newSingleThreadExecutor(r -> {
            Thread thread = Executors.defaultThreadFactory().newThread(r);
            thread.setDaemon(true);
            return thread;
        });
        this.scannedFiles = new ArrayList<>();
        this.pendingFiles = new ArrayList<>();
        this.allFiles = new ArrayList<>();
        this.status = ScanStatus.NOT_STARTED;
    }

    public List<ModFile> getModFiles() {
        return this.modFiles;
    }

    public void submitForScanning(ModFile file) {
        if (this.modContentScanner.isShutdown()) {
            this.status = ScanStatus.ERRORED;
            throw new IllegalStateException("Scanner has shutdown");
        }
        this.status = ScanStatus.RUNNING;
        ImmediateWindowHandler.updateProgress("Scanning mod candidates");
        this.allFiles.add(file);
        this.pendingFiles.add(file);
        CompletionStage<ModFileScanData> future =
                ((CompletableFuture<ModFileScanData>) CompletableFuture
                        .supplyAsync(file::getScanResult, this.modContentScanner)
                        .whenComplete(file::setScanResult))
                        .whenComplete((r, t) -> this.addCompletedFile(file, r, t));
        file.setFutureScanResult((CompletableFuture<ModFileScanData>) future);
    }

    private void addCompletedFile(ModFile file, ModFileScanData modFileScanData, Throwable throwable) {
        if (throwable != null) {
            this.status = ScanStatus.ERRORED;
            LOGGER.error("An error occurred scanning file {}", file, throwable);
        }
        this.pendingFiles.remove(file);
        this.scannedFiles.add(file);
    }

    public void setLoadingModList(LoadingModList loadingModList) {
        this.loadingModList = loadingModList;
    }

    public LoadingModList getLoadingModList() {
        return this.loadingModList;
    }

    public void waitForScanToComplete(Runnable ticker) {
        boolean timeoutActive = System.getProperty("fml.disableScanTimeout") == null;
        Instant deadline = Instant.now().plus(Duration.ofMinutes(10L));
        this.modContentScanner.shutdown();
        do {
            ticker.run();
            try {
                this.status = this.modContentScanner.awaitTermination(50L, TimeUnit.MILLISECONDS)
                        ? ScanStatus.COMPLETE : ScanStatus.RUNNING;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                this.status = ScanStatus.INTERRUPTED;
            }
            if (!timeoutActive || !Instant.now().isAfter(deadline)) {
                continue;
            }
            this.status = ScanStatus.TIMED_OUT;
        } while (this.status == ScanStatus.RUNNING);
        if (this.status == ScanStatus.INTERRUPTED) {
            Thread.currentThread().interrupt();
        }
        if (this.status != ScanStatus.COMPLETE) {
            throw new IllegalStateException("Failed to complete mod scan");
        }
    }

    public static enum ScanStatus {
        COMPLETE, ERRORED, INTERRUPTED, NOT_STARTED, RUNNING, TIMED_OUT;
    }
}
