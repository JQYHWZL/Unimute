package dev.unimute.install;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 同一秒内的两次安装必须各拿到**自己的**备份目录（D-34 的实测红点）。
 *
 * <p>缺陷形态：备份目录名只有秒级时间戳（{@code unimute-backup/<yyyyMMddTHHmmssZ>}），同一秒的第二次安装
 * 撞上同名目录就抛 {@code INSTALL_BACKUP_FAILED}——于是 `--reinstall`（或脚本连跑）在同一秒内必然失败。
 * 正确语义是「不许覆盖既有备份」，不是「不许有第二次」，所以让路号（`…Z-2`）而不是拒绝。
 *
 * <p>这条用例是确定性的：两次 {@code Backup.create} 背靠背调用，与机器快慢无关。
 */
class BackupDirectoryUniquenessTest {

    @Test
    void twoBackupsInTheSameSecondGetDistinctDirectories(@TempDir Path root) throws IOException {
        Files.createDirectories(root);
        Files.writeString(root.resolve("a.txt"), "x", StandardCharsets.UTF_8);

        Backup.Done first = Backup.create(root, "id-1", "0.1.0", List.of("a.txt"), List.of("b.txt"));
        Backup.Done second = Backup.create(root, "id-2", "0.1.0", List.of("a.txt"), List.of("b.txt"));

        assertNotEquals(first.directory(), second.directory(),
                "同一秒的两次备份不能共用一个目录（共用就得覆盖别人那份清单）");
        assertTrue(Files.isRegularFile(first.directory().resolve(Backup.MANIFEST)), "第一份清单必须在");
        assertTrue(Files.isRegularFile(second.directory().resolve(Backup.MANIFEST)), "第二份清单必须在");
        assertTrue(Files.readString(first.directory().resolve(Backup.MANIFEST), StandardCharsets.UTF_8)
                .contains("id-1"), "第一份的清单不许被第二份覆盖");
        assertTrue(Files.readString(second.directory().resolve(Backup.MANIFEST), StandardCharsets.UTF_8)
                .contains("id-2"), "第二份写的是自己那一轮");
    }
}
