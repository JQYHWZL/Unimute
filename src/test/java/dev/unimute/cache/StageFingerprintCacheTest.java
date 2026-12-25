package dev.unimute.cache;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 阶段内容指纹缓存：内容未变只算一次、内容变了必须重算、关掉开关不写缓存但照常计算。 */
class StageFingerprintCacheTest {

    @TempDir
    Path temporary;

    private Map<String, byte[]> run(Path input, AtomicInteger computes) {
        return StageFingerprintCache.mapOrCompute(
                "classload", "remap", List.of(input), List.of("test-v1"),
                () -> {
                    computes.incrementAndGet();
                    return Map.of("class_1", new byte[] {1, 2, 3});
                });
    }

    @Test
    void unchangedInputsReuseCachedPayloadAndChangedInputsRecompute() throws IOException {
        Path previous = Path.of(System.getProperty(StageFingerprintCache.ROOT_PROPERTY,
                temporary.resolve("default-cache").toString()));
        System.setProperty(StageFingerprintCache.ROOT_PROPERTY, temporary.resolve("cache").toString());
        try {
            Path input = temporary.resolve("host.jar");
            Files.writeString(input, "v1");
            AtomicInteger computes = new AtomicInteger();
            Map<String, byte[]> first = run(input, computes);
            Map<String, byte[]> second = run(input, computes);
            assertEquals(1, computes.get(), "内容未变不应重算");
            assertArrayEquals(first.get("class_1"), second.get("class_1"));

            Files.writeString(input, "v2");
            Map<String, byte[]> changed = run(input, computes);
            assertEquals(2, computes.get(), "输入内容变化必须重算");
            assertArrayEquals(new byte[] {1, 2, 3}, changed.get("class_1"));
        } finally {
            System.setProperty(StageFingerprintCache.ROOT_PROPERTY, previous.toString());
        }
    }

    @Test
    void disabledSwitchSkipsCacheAndStillComputes() throws IOException {
        String previous = System.getProperty(StageFingerprintCache.PROPERTY);
        System.setProperty(StageFingerprintCache.PROPERTY, "0");
        try {
            Path input = temporary.resolve("host.jar");
            Files.writeString(input, "v1");
            AtomicInteger computes = new AtomicInteger();
            run(input, computes);
            run(input, computes);
            assertEquals(2, computes.get(), "关闭开关时每次都要走原计算路径");
            assertTrue(Files.notExists(temporary.resolve("cache")), "关闭开关不应写缓存目录");
        } finally {
            if (previous == null) {
                System.clearProperty(StageFingerprintCache.PROPERTY);
            } else {
                System.setProperty(StageFingerprintCache.PROPERTY, previous);
            }
        }
    }
}
