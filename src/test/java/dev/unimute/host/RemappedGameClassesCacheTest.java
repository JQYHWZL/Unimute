package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * D-22：{@code RemappedGameClasses} 的改写缓存必须是**并发表**。
 *
 * <h2>红的形态</h2>
 *
 * <p>调用方 {@link HostClassLoader} 只按「类名」加锁（{@code synchronized (getClassLoadingLock(binaryName))}），
 * 所以**不同类名**的加载线程会同时进 {@code bytes()}。缓存若是 {@code HashMap}，
 * {@code computeIfAbsent} 在两个线程上并发执行会破坏桶链——表现为丢条目、死循环、
 * 或 {@code ConcurrentModificationException}，而症状出现在「加载第 N 个类时莫名卡住」，
 * 与真正的死锁/内存不足难以区分。
 *
 * <p><b>为什么读源码判而不是并发压测</b>：这个竞态不是确定性的——压测在快机器上可能一直绿，
 * 在慢机器上偶发；而「缓存用了哪个 Map 实现」是确定的、可复核的事实。压测留在这里只会变成
 * 「有时红有时绿」的用例，那种用例比没有更糟。
 */
class RemappedGameClassesCacheTest {

    private static final Path SOURCE =
            Path.of("").toAbsolutePath().normalize().resolve("src/main/java/dev/unimute/host/RemappedGameClasses.java");

    @Test
    void cacheIsAConcurrentMap() throws IOException {
        assertTrue(Files.isRegularFile(SOURCE), "找不到 " + SOURCE);
        String source = Files.readString(SOURCE, StandardCharsets.UTF_8);

        assertTrue(source.contains("new java.util.concurrent.ConcurrentHashMap<>()"),
                "改写缓存必须是 ConcurrentHashMap：不同类名的加载线程会并发进 bytes()");
        assertFalse(source.contains("new HashMap<>()"),
                "不许再出现 HashMap：它的 computeIfAbsent 在并发下会破坏桶链（D-22）");
        assertFalse(source.contains("import java.util.HashMap;"),
                "HashMap 的 import 也该删掉，留着就是下一个人写回去的入口");
    }
}
