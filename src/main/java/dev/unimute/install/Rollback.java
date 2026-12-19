package dev.unimute.install;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 回滚：验备份 → 删我们创建的（用户改过就停）→ 还原既有 → 逐文件自证。
 *
 * <p>**先验完整性，一个字节都不动**：清单或任一条备份哈希不符就拒绝——用不完整的备份覆盖现有文件，
 * 比不回滚更糟。
 */
final class Rollback {

    private Rollback() {}

    /** 默认保留备份（并打印 `BACKUP retained=`）；`--purge-backup` 走三参那一版。 */
    static void run(Path root, PrintStream out) {
        run(root, out, false);
    }

    static void run(Path root, PrintStream out, boolean purgeBackup) {
        Path ledgerPath = root.resolve(InstallTransaction.LEDGER);
        if (!Files.isRegularFile(ledgerPath)) {
            throw new InstallRefusal(InstallCodes.ROLLBACK_BACKUP_INCOMPLETE,
                    "没有台账：" + ledgerPath + "（手动安装的实例请按安装说明手工删除）");
        }
        InstallLedger ledger = InstallLedger.read(ledgerPath);
        Path backupDir = root.resolve(Backup.DIRECTORY).resolve(ledger.backupDir());
        Backup.Done backup = Backup.read(root, backupDir);

        List<String> modified = new ArrayList<>();
        for (String relative : ledger.created()) {
            Path file = root.resolve(relative);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            String expected = ledger.files().get(relative);
            if (expected != null && !expected.equals(Backup.sha256(file))) {
                modified.add(relative);
            }
        }
        if (!modified.isEmpty()) {
            throw new InstallRefusal(InstallCodes.ROLLBACK_MODIFIED_BY_USER,
                    "这些文件被改过，不替你覆盖或删除：" + modified);
        }

        int removed = 0;
        for (String relative : ledger.created()) {
            Path file = root.resolve(relative);
            try {
                if (Files.deleteIfExists(file)) {
                    removed++;
                }
                Backup.pruneEmptyParents(root, file.getParent());
            } catch (IOException failed) {
                throw new InstallRefusal(InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                        "删不下去（" + file + "）：" + failed);
            }
        }

        for (Map.Entry<String, String> entry : backup.files().entrySet()) {
            Path source = backupDir.resolve("files").resolve(entry.getKey());
            Path target = root.resolve(entry.getKey());
            try {
                Backup.writeAtomically(target, Files.readAllBytes(source));
            } catch (IOException failed) {
                throw new InstallRefusal(InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                        "还原不下去（" + target + "）：" + failed);
            }
        }

        int verified = 0;
        for (Map.Entry<String, String> entry : backup.files().entrySet()) {
            Path restored = root.resolve(entry.getKey());
            if (!Files.isRegularFile(restored) || !Backup.sha256(restored).equals(entry.getValue())) {
                throw new InstallRefusal(InstallCodes.INSTALL_ROLLBACK_MISMATCH,
                        "还原后哈希不符：" + entry.getKey());
            }
            verified++;
        }
        for (String relative : ledger.created()) {
            if (Files.exists(root.resolve(relative))) {
                throw new InstallRefusal(InstallCodes.INSTALL_ROLLBACK_MISMATCH,
                        "加载器创建的文件还在：" + relative);
            }
        }
        try {
            Files.deleteIfExists(ledgerPath);
        } catch (IOException failed) {
            throw new InstallRefusal(InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                    "台账删不掉（" + ledgerPath + "）：" + failed);
        }
        // 备份目录是**已声明保留**：它不进「多余文件」那本账，但必须出现在输出里——
        // 白留三个文件不说，和留一堆不说，是同一种病。
        Path retained = root.resolve(Backup.DIRECTORY).resolve(ledger.backupDir());
        out.println("ROLLBACK verified=" + verified + " removed=" + removed + " backup=" + ledger.backupDir());
        if (purgeBackup) {
            deleteTree(retained);
            out.println("BACKUP purged=" + retained);
        } else {
            out.println("BACKUP retained=" + retained + " files=" + countFiles(retained));
        }
    }

    /** 递归删掉一份备份目录（`--purge-backup` 的唯一下场）。 */
    private static void deleteTree(Path directory) {
        try (var walk = Files.walk(directory)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException failed) {
            throw new InstallRefusal(InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                    "备份目录删不掉（" + directory + "）：" + failed);
        }
    }

    /** 保留时点明份数：`BACKUP retained=… files=N` 里的 N 必须是真的数出来的。 */
    private static int countFiles(Path directory) {
        if (!Files.isDirectory(directory)) {
            return 0;
        }
        try (var walk = Files.walk(directory)) {
            return (int) walk.filter(Files::isRegularFile).count();
        } catch (IOException unreadable) {
            throw new InstallRefusal(InstallCodes.ROLLBACK_BACKUP_INCOMPLETE,
                    "备份目录数不出来（" + directory + "）：" + unreadable);
        }
    }
}
