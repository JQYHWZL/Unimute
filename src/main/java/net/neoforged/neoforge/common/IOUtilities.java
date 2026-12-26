package net.neoforged.neoforge.common;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * NeoForge 1.21.1 的 {@code IOUtilities}（只承载注入点面引用到的两个成员）。
 *
 * <p>已实现：{@link #waitUntilIOWorkerComplete()}（等后台保存任务完成，与上游原文一致）与
 * {@link #writeNbtCompressed}（把 NBT 写成 gzip 压缩文件）。上游的 {@code atomicWrite} /
 * {@code tryCleanupTempFiles} 等没被注入点面引用，未移植。
 */
public final class IOUtilities {

    private static CompletableFuture<Void> saveDataTasks = CompletableFuture.completedFuture(null);

    private IOUtilities() {
    }

    public static void waitUntilIOWorkerComplete() {
        saveDataTasks.join();
        saveDataTasks = CompletableFuture.completedFuture(null);
    }

    public static void writeNbtCompressed(net.minecraft.class_2487 tag, Path path) {
        try (BufferedOutputStream buffered = new BufferedOutputStream(Files.newOutputStream(path))) {
            net.minecraft.class_2507.method_10634(tag, buffered);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
