package dev.unimute.install;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.unimute.boot.launcher.VersionMerge;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一次安装的全部写入：备份 → 版本 json → 入口 jar → 官方 profile → 台账。
 *
 * <p>**先备份、后动手**：{@link Backup#create} 返回之前一个字节都不写实例；
 * 每个文件都先写 {@code *.unimute-tmp} 再原子替换，失败清理。
 *
 * <p>版本 json 只有一份产出函数（{@link #versionJsonBytes}）：{@code --print-merged-json}
 * 与真正落盘用它同一份字节，不许打印一套、落盘另一套。
 */
final class InstallTransaction {

    static final String VERSION_ID = "1.20.1-unimute";
    static final String BOOT_MAIN = "dev.unimute.boot.UnimuteEntry";
    static final String LEDGER = "unimute-install.json";
    static final String PROFILE_NAME = "1.20.1-unimute";
    static final String TOOL_VERSION = "0.1.0";

    private static final ObjectMapper JSON = new ObjectMapper();

    private InstallTransaction() {}

    static String versionJsonRelative() {
        return "versions/" + VERSION_ID + "/" + VERSION_ID + ".json";
    }

    static String bootJarRelative(String bootJarVersion) {
        return "libraries/dev/unimute/unimute-boot/" + bootJarVersion
                + "/unimute-boot-" + bootJarVersion + ".jar";
    }

    /** 合并后的版本 json 字节（唯一产出点）。 */
    static byte[] versionJsonBytes(InstanceShape shape, String bootJarVersion) {
        ObjectNode child = JSON.createObjectNode();
        child.put("id", VERSION_ID);
        child.put("mainClass", BOOT_MAIN);
        child.put("type", "release");
        ObjectNode arguments = child.putObject("arguments");
        arguments.putArray("jvm");
        arguments.putArray("game");
        ArrayNode libraries = child.putArray("libraries");
        ObjectNode ours = libraries.addObject();
        ours.put("name", "dev.unimute:unimute-boot:" + bootJarVersion);
        ObjectNode artifact = ours.putObject("downloads").putObject("artifact");
        artifact.put("path", bootJarRelative(bootJarVersion));
        JsonNode merged = VersionMerge.merge(shape.parentJson(), child);
        try {
            return (JSON.writerWithDefaultPrettyPrinter().writeValueAsString(merged) + "\n")
                    .getBytes(StandardCharsets.UTF_8);
        } catch (IOException impossible) {
            throw new IllegalStateException("合并后的版本 json 写不出来", impossible);
        }
    }

    static InstallLedger install(InstanceShape shape, Path bootJar, String bootJarVersion, boolean reinstall,
                                 Path profilesTarget, PrintStream out) {
        Path root = shape.root();
        Path versionJson = root.resolve(versionJsonRelative());
        Path jarTarget = root.resolve(bootJarRelative(bootJarVersion));
        Path ledgerPath = root.resolve(LEDGER);

        if (Files.isRegularFile(ledgerPath) && !reinstall) {
            InstallLedger existing = InstallLedger.read(ledgerPath);
            if (existing.matchesOnDisk(root)) {
                throw new InstallRefusal(InstallCodes.INSTALL_ALREADY_INSTALLED,
                        "台账 " + ledgerPath + " 与磁盘一致（installId=" + existing.installId() + "）");
            }
        }

        List<String> existing = new ArrayList<>();
        List<String> created = new ArrayList<>(List.of(versionJsonRelative(), bootJarRelative(bootJarVersion), LEDGER));
        for (String relative : created) {
            if (Files.isRegularFile(root.resolve(relative))) {
                existing.add(relative);
            }
        }
        boolean official = shape.launcher() == InstanceShape.Launcher.OFFICIAL;
        String profilesRelative = "";
        if (official && profilesTarget != null && Files.isRegularFile(profilesTarget)) {
            profilesRelative = root.relativize(profilesTarget).toString().replace('\\', '/');
            existing.add(profilesRelative);
        }

        String installId = UUID.randomUUID().toString();
        Backup.Done backup = Backup.create(root, installId, TOOL_VERSION, existing, created);

        List<String> written = new ArrayList<>();
        // 事务边界：备份建好之后任何一步失败，实例都必须回到安装前——已经落过盘的用**本轮**备份还原，
        // 一笔都没落盘就只收回本轮备份。旧备份（别的某一次安装的）一律不碰。
        try {
            byte[] versionBytes = versionJsonBytes(shape, bootJarVersion);
            write(versionJson, versionBytes);
            written.add(versionJsonRelative());
            write(jarTarget, readBootJar(bootJar));
            written.add(bootJarRelative(bootJarVersion));
            if (!profilesRelative.isEmpty()) {
                write(profilesTarget, withProfileEntry(profilesTarget, shape.versionId()));
                written.add(profilesRelative);
            }
            java.util.Map<String, String> installed = new java.util.LinkedHashMap<>();
            for (String relative : created) {
                if (LEDGER.equals(relative)) {
                    // 台账不能记自己的哈希：这一段算在 write(ledgerPath, …) 之前，
                    // 记下来的是**写前**状态（--reinstall 时就是旧台账的 sha），
                    // 于是 rollback 一律判「被用户改过」而拒绝恢复（D-13）。
                    // matchesOnDisk 对「没有条目的文件」只查存在性，少这一格不放松幂等判断。
                    continue;
                }
                Path target = root.resolve(relative);
                if (Files.isRegularFile(target)) {
                    installed.put(relative, Backup.sha256(target));
                }
            }
            InstallLedger ledger = new InstallLedger(installId, TOOL_VERSION, bootJarVersion,
                    backup.directory().getFileName().toString(), created, java.util.Map.copyOf(installed));
            write(ledgerPath, ledger.toJsonBytes());
            written.add(LEDGER);

            out.println("INSTALL_OK installId=" + installId + " version=" + VERSION_ID
                    + " backup=" + backup.directory().getFileName());
            out.println("BACKUP files=" + backup.files().size() + " created=" + created.size()
                    + " dir=" + backup.directory());
            return ledger;
        } catch (InstallRefusal failed) {
            rollbackOrDiscard(root, backup, written, failed);
            throw failed;
        }
    }

    /**
     * 失败边界：一笔都没落盘 → 只收回本轮备份；已经落过盘 → 先用本轮备份把替换过的文件还原、
     * 把我们新建的文件删掉，再收回备份。
     *
     * <p>只删备份就够了的形态只有「还没动实例」。一旦某一笔已经落盘（典型是 {@code --reinstall}
     * 替换了既有版本 json），那份原件只存在于本轮备份里——这时删备份等于把原件一起删掉。
     */
    private static void rollbackOrDiscard(Path root, Backup.Done backup, List<String> written, InstallRefusal failed) {
        if (!written.isEmpty()) {
            restoreFromBackup(root, backup, written, failed);
        }
        discardBackupDirectory(root, backup.directory(), failed);
    }

    private static void restoreFromBackup(Path root, Backup.Done backup, List<String> written, InstallRefusal failed) {
        for (java.util.Map.Entry<String, String> entry : backup.files().entrySet()) {
            Path source = backup.directory().resolve("files").resolve(entry.getKey());
            try {
                Backup.writeAtomically(root.resolve(entry.getKey()), Files.readAllBytes(source));
            } catch (IOException stuck) {
                throw new InstallRefusal(InstallCodes.INSTALL_ROLLBACK_MISMATCH,
                        "失败后还原不下去（" + entry.getKey() + "）：" + stuck + "；原拒绝 " + failed.line()
                                + "；本轮备份留在 " + backup.directory());
            }
        }
        for (String relative : written) {
            if (backup.files().containsKey(relative)) {
                continue;
            }
            Path file = root.resolve(relative);
            try {
                Files.deleteIfExists(file);
                Backup.pruneEmptyParents(root, file.getParent());
            } catch (IOException stuck) {
                throw new InstallRefusal(InstallCodes.INSTALL_ROLLBACK_MISMATCH,
                        "失败后删不掉加载器新建的文件（" + relative + "）：" + stuck + "；原拒绝 " + failed.line()
                                + "；本轮备份留在 " + backup.directory());
            }
        }
        for (java.util.Map.Entry<String, String> entry : backup.files().entrySet()) {
            if (!Backup.sha256(root.resolve(entry.getKey())).equals(entry.getValue())) {
                throw new InstallRefusal(InstallCodes.INSTALL_ROLLBACK_MISMATCH,
                        "还原后哈希不符：" + entry.getKey() + "；原拒绝 " + failed.line()
                                + "；本轮备份留在 " + backup.directory());
            }
        }
    }

    /** 删掉本轮刚建的备份目录（含它在 {@code unimute-backup/} 下成为空目录的那一层）。 */
    private static void discardBackupDirectory(Path root, Path directory, InstallRefusal failed) {
        try {
            try (java.util.stream.Stream<Path> walk = Files.walk(directory)) {
                for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
            Backup.pruneEmptyParents(root, directory.getParent());
        } catch (IOException stuck) {
            // 原拒绝要保住（它是这次失败的真因），同时不许把「备份没收回」藏起来。
            throw new InstallRefusal(InstallCodes.INSTALL_BACKUP_FAILED,
                    "拒绝后删不掉本轮备份（" + directory + "）：" + stuck + "；原拒绝 " + failed.line());
        }
    }

    private static byte[] readBootJar(Path bootJar) {
        try {
            return Files.readAllBytes(bootJar);
        } catch (IOException unreadable) {
            throw new InstallRefusal(InstallCodes.INSTALL_DIR_ABSENT, "入口 jar 读不出来: " + bootJar);
        }
    }

    private static void write(Path target, byte[] bytes) {
        try {
            Backup.writeAtomically(target, bytes);
        } catch (IOException failed) {
            throw new InstallRefusal(InstallCodes.INSTALL_DIR_NOT_WRITABLE,
                    "写不下去（" + target + "）：" + failed);
        }
    }

    /** 官方启动器：追加一条 profile（不改既有条目；同名已存在就不重复追加）。 */
    static byte[] withProfileEntry(Path profilesPath, String parentVersionId) {
        JsonNode root;
        try {
            root = JSON.readTree(profilesPath.toFile());
        } catch (IOException unreadable) {
            throw new InstallRefusal(InstallCodes.INSTALL_PROFILES_UNREADABLE,
                    profilesPath + " 读不出来: " + unreadable);
        }
        if (!root.isObject()) {
            throw new InstallRefusal(InstallCodes.INSTALL_PROFILES_UNREADABLE,
                    profilesPath + " 不是 JSON 对象");
        }
        ObjectNode profiles = root.path("profiles").isObject()
                ? (ObjectNode) root.path("profiles")
                : ((ObjectNode) root).putObject("profiles");
        if (!profiles.path(PROFILE_NAME).isObject()) {
            ObjectNode entry = profiles.putObject(PROFILE_NAME);
            entry.put("name", PROFILE_NAME);
            entry.put("type", "custom");
            entry.put("lastVersionId", VERSION_ID);
            entry.put("created", "1970-01-01T00:00:00.000Z");
            entry.put("lastUsed", "1970-01-01T00:00:00.000Z");
            entry.put("icon", "Grass");
        }
        try {
            return (JSON.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n")
                    .getBytes(StandardCharsets.UTF_8);
        } catch (IOException impossible) {
            throw new IllegalStateException("profile 写不出来", impossible);
        }
    }
}
