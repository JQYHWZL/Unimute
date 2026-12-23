package net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraftforge.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 玩家名缓存的四路失败都必须留一条**带码**的行。
 *
 * <p>上游在同样几处就是「记一行日志后继续」（坏 JSON 删文件并清空表、IO 读不出只清空表），我们照抄这个
 * 处置；此前抄的是**处置**、丢的是**可聚合性**——裸字符串在报表里算「未登记码」，于是「这一局没有玩家名」
 * 这件事在数据里没有痕迹。本用例盯的就是那一行：码在登记表里（{@link dev.unimute.failure.EventCodes}），
 * 并且 `action=` 说明是哪一步。
 */
class UsernameCacheDegradationTest {

    @TempDir
    Path gameDir;

    private PrintStream originalOut;

    @BeforeEach
    void bindGameDir() {
        originalOut = System.out;
        FMLPaths.loadAbsolutePaths(gameDir);
    }

    @AfterEach
    void restoreStdout() {
        System.setOut(originalOut);
    }

    private String captured(Runnable action) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            action.run();
        } finally {
            System.setOut(originalOut);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    /** 修前红的这一条：坏 JSON 只印一句裸字符串，码表里没有它。 */
    @Test
    void invalidJsonIsReportedWithARegisteredCode() throws Exception {
        Files.writeString(gameDir.resolve("usernamecache.json"), "{ 这不是 json", StandardCharsets.UTF_8);

        String printed = captured(UsernameCache::load);

        assertTrue(dev.unimute.failure.EventCodes.isEventCode(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE),
                "码必须先登记：没登记的码在报表里算「未登记码」");
        assertTrue(printed.contains(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE),
                "坏 JSON 那一路必须带码打印： " + printed);
        assertTrue(printed.contains("action=invalid-json"), "还要说明是哪一步失败： " + printed);
        assertTrue(UsernameCache.getMap().isEmpty(), "上游处置：清空表");
        assertFalse(Files.exists(gameDir.resolve("usernamecache.json")), "上游处置：删掉坏文件");
    }

    /** 读不出来（这里用目录占位，读必然会抛 IOException）也只清表、不删盘，并留下带码的一行。 */
    @Test
    void unreadableFileIsReportedWithARegisteredCode() throws Exception {
        Files.createDirectories(gameDir.resolve("usernamecache.json"));

        String printed = captured(UsernameCache::load);

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE), printed);
        assertTrue(printed.contains("action=read"), "读失败与坏 JSON 是两种事实： " + printed);
        assertTrue(UsernameCache.getMap().isEmpty(), "上游处置：清空表");
        assertTrue(Files.isDirectory(gameDir.resolve("usernamecache.json")), "读失败不删盘");
    }

    /** 写盘失败不向上抛（上游语义），但必须带码。 */
    @Test
    void saveFailureIsReportedWithARegisteredCode() throws Exception {
        // 目标路径被一个目录占着：Files.writeString 必然失败，而缓存文件本身写不出来。
        Files.createDirectories(gameDir.resolve("usernamecache.json"));
        UUID player = UUID.nameUUIDFromBytes("player".getBytes(StandardCharsets.UTF_8));

        String printed = captured(() -> UsernameCache.setUsername(player, "史莱姆"));

        assertTrue(printed.contains(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE), printed);
        assertTrue(printed.contains("action=save"), printed);
        assertEquals("史莱姆", UsernameCache.getLastKnownUsername(player), "内存里的表照旧可用：失败只发生在落盘");
    }

    /** 正常路径一条码都不许出现：留痕只给失败。 */
    @Test
    void healthyRoundTripPrintsNothing() throws Exception {
        UUID player = UUID.nameUUIDFromBytes("healthy".getBytes(StandardCharsets.UTF_8));

        String saved = captured(() -> UsernameCache.setUsername(player, "Alex"));
        String loaded = captured(UsernameCache::load);

        assertFalse(saved.contains(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE), saved);
        assertFalse(loaded.contains(dev.unimute.failure.EventCodes.USERNAME_CACHE_UNAVAILABLE), loaded);
        assertEquals("Alex", UsernameCache.getLastKnownUsername(player));
    }

    /** 没记录过的 uuid 答 null（上游同），不是「空字符串」也不是抛。 */
    @Test
    void unknownUuidAnswersNull() {
        assertNull(UsernameCache.getLastKnownUsername(UUID.randomUUID()));
    }
}
