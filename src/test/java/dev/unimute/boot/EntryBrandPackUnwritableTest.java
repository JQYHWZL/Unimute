package dev.unimute.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.boot.ui.BrandPack;
import dev.unimute.failure.HostCodes;
import dev.unimute.host.HostBridge;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * D5：换皮包写不出来<b>不许掐死整次启动</b>，但也不许静默。
 *
 * <h2>这一条复现的原错</h2>
 *
 * <p>{@code brandTheClient} 当时 {@code throws IOException}，一路抛到 {@code main} 的兜底，于是
 * 「游戏目录只读」或「{@code options.txt} 被占用」这类与游戏本身无关的环境问题被记成
 * <b>加载器崩溃 3</b>：玩家一件模组都没跑起来，日志上写的是我们自己崩了。它自己的注释还写着
 * 「不静默跳过」——静默确实没有，代价是把整次启动赔进去。
 *
 * <p>现在的口径：只吞 {@link IOException}（那是「写不进去」这一档），留一行带落点与包名的证据，
 * 然后照常启动。{@code RuntimeException}（例如早期文案不是 ASCII）仍然按崩溃处置——那是我们自己的
 * 判据炸了，不许在这里抹平。
 */
class EntryBrandPackUnwritableTest {

    /** 让「装包」必然失败的一种可靠形态：{@code resourcepacks} 这个位置被一个普通文件占住。 */
    private static Path gameDirectoryWherePackCannotBeWritten(Path root) throws IOException {
        Files.writeString(root.resolve("resourcepacks"), "占位：这个位置本该是目录", StandardCharsets.UTF_8);
        return root;
    }

    @Test
    void anUnwritablePackLeavesTheLaunchAlive(@TempDir Path root) throws IOException {
        Path gameDirectory = gameDirectoryWherePackCannotBeWritten(root);
        PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

        // 前提先立住：这个形态确实让「装包」这一步失败。立不住就说明用例什么都没验。
        assertThrows(IOException.class,
                () -> BrandPack.install(gameDirectory, "Unimute 0.1.0 (1.20.1)", sink),
                "场景没造出来：这个目录下装包竟然成功了");

        HostBridge.reset();
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
            int bytes = UnimuteEntry.installBrandPack(gameDirectory, "Unimute 0.1.0 (1.20.1)", out);

            assertEquals(0, bytes, "没写成就是 0 字节，不许报一个假装成功的数字");
            String text = buffer.toString(StandardCharsets.UTF_8);
            assertTrue(text.contains("UNIMUTE_UI skipped reason=unwritable"),
                    "写不进去必须留一行，不许静默: " + text);
            assertTrue(text.contains(HostCodes.UI_BRAND_PACK_UNWRITABLE),
                    "这一行要带码，否则日志里没法按码聚合: " + text);
            assertTrue(text.contains(gameDirectory.toString()),
                    "证据里要有落点，否则不知道是哪台机器、哪个目录出的问题: " + text);
            assertTrue(text.contains("resourcepacks/" + BrandPack.PACK_ID),
                    "证据里要点名是哪个包没写进去: " + text);
            assertTrue(text.contains("原版加载屏"),
                    "要说清后果——这次玩家看到的是原版加载屏，而不是「加载器崩了」: " + text);
            // 只打印一行还不够：启动摘要读的是门面缺口登记，那里没有这一条就等于报告里没发生。
            assertTrue(HostBridge.gaps().stream()
                            .anyMatch(gap -> HostCodes.UI_BRAND_PACK_UNWRITABLE.equals(gap.code())),
                    "写不进去必须登记为带码的门面缺口，实际登记: " + HostBridge.gaps());
        } finally {
            HostBridge.reset();
        }
    }

    /** 写成功时原样返回字节数：这个接缝不许把成功也折成一个常数。 */
    @Test
    void aWritablePackStillReportsItsBytes(@TempDir Path gameDirectory) {
        HostBridge.reset();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);

        int bytes = UnimuteEntry.installBrandPack(gameDirectory, "Unimute 0.1.0 (1.20.1)", out);

        assertTrue(bytes > 0, "写得成就该报真实字节数，实际: " + bytes + " // " + buffer);
        assertTrue(buffer.toString(StandardCharsets.UTF_8).contains("UNIMUTE_UI pack="),
                "成功那一行照旧: " + buffer);
        assertTrue(HostBridge.gaps().stream()
                        .noneMatch(gap -> HostCodes.UI_BRAND_PACK_UNWRITABLE.equals(gap.code())),
                "写得成就不许登记这个缺口，实际登记: " + HostBridge.gaps());
    }
}
