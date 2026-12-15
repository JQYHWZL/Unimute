package dev.unimute.boot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.HostLauncher;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「读在写之前」是顺序问题，只能靠顺序解决：界面先读过一次（那时文件还没有），
 * 宿主写完之后必须再读一次，界面显示的是第二次读到的内容。
 *
 * <p>这条用例钉住三个时点：写之前读是 {@code ABSENT}（第一次读合法），
 * 写完成的通知在**文件已存在之后**才发出，通知之后读是 {@code PRESENT} 且有内容。
 * 任何一段顺序错了，这里就会红——而不是只在玩家屏幕上看出一句「宿主没有写」。
 */
class ArbitrationRereadOrderTest {

    @TempDir
    Path gameDir;

    @Test
    void theSecondReadHappensAfterTheFileExists() throws Exception {
        List<String> out = new ArrayList<>();
        assertEquals(SplashArbitration.Status.ABSENT, SplashArbitration.read(gameDir, out::add).status(),
                "写之前那次读本来就该是 absent——它证明的是「读的时点比写的时点早」，取到的输出: " + out);

        AtomicReference<Path> notified = new AtomicReference<>();
        AtomicBoolean presentAtNotification = new AtomicBoolean(false);
        HostLauncher.onArbitrationWritten(file -> {
            notified.set(file);
            presentAtNotification.set(Files.isRegularFile(file));
        });

        HostLauncher.writeArbitrationFile(
                List.of("--gameDir", gameDir.toString(), "--version", "1.20.1"), List.of(), List.of(), out::add);

        Path file = notified.get();
        assertNotNull(file, "宿主写完没有通知读者，界面就只能停在第一次读到的 absent 上，取到的输出: " + out);
        assertTrue(presentAtNotification.get(), "通知发出时文件还不存在，读者仍会读到 absent: " + file);

        SplashArbitration.Snapshot second = SplashArbitration.read(gameDir, out::add);
        assertEquals(SplashArbitration.Status.PRESENT, second.status(),
                "写完之后再读必须读到内容，实际 " + second.status() + "，取到的输出: " + out);
        assertFalse(second.lines().isEmpty(), "读到了文件却是空的——那与「没写」在界面上要分开");
    }
}
