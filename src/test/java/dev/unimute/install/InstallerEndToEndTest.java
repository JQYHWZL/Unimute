package dev.unimute.install;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 「同一套产物，两条路行为一致」那一格：安装程序落盘的字节，手抄一遍必须一模一样；
 * 且不许出现「拒了但已经写了一半」这种形态。
 *
 * <p>与 {@link InstallerRoundTripTest} 的分工：那一份验「装 → 自证 → 回滚」的闭环，本份验**手动路径**与
 * **拒绝后的目录不变**。两者都用同一份夹具，不重复断言同一条判据。
 *
 * <h2>失败边界要按「第几笔失败」分开验</h2>
 *
 * <p>安装是顺序的四笔（版本 json → boot jar → profiles → 台账），只在第一笔失败时验「目录不变」，
 * 会把「已经落过盘怎么撤」整条漏掉：第一笔成功、第二笔失败时，失败路径必须先用本轮备份还原
 * （{@code --reinstall} 下那份原件只在备份里），而不是把备份删掉。所以这里按第一笔 / 第二笔 /
 * 第三笔各配一条。
 *
 * <h2>为什么不用「只读目录」模拟写不进去</h2>
 *
 * <p>Windows 上只读目录的行为不可靠（只读位不阻止在其中创建文件，改 ACL 又会污染 {@code @TempDir}），
 * 所以在写不进去那一格用「**占位冲突**」代替：先把安装目标 {@code versions/1.20.1-unimute} 造成一个普通文件，
 * 安装程序往它下面写 json/jar 必然失败。这个形态在两个平台上语义相同（父路径不是目录），
 * 而它的判据与「磁盘写不进去」完全一致：必须带码拒绝，且目录里不许留下任何半写产物。
 * 下一轮若在 Linux 上补一条真只读目录的用例，两者应当给出同一个结论——这就是这里留注的理由。
 */
class InstallerEndToEndTest {

    private static final String BOOT_VERSION = "0.1.0";

    private static String run(Path root, Path bootJar, String... extra) {
        List<String> args = new ArrayList<>(List.of("install", "--dir", root.toString(),
                "--jar", bootJar.toString(), "--boot-version", BOOT_VERSION));
        args.addAll(List.of(extra));
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        int code;
        try (PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8)) {
            code = InstallerMain.run(args.toArray(new String[0]), out);
        }
        String text = captured.toString(StandardCharsets.UTF_8);
        assertTrue(code == 0 || code == 1, "退出码只允许 0/1：" + code + " " + text);
        return text;
    }

    /** 手动路径：只按 delta 逐文件复制同一批字节，不跑安装程序。 */
    private static void replicate(Map<String, String> delta, Path from, Path to) throws IOException {
        for (String relative : delta.keySet()) {
            Path source = from.resolve(relative);
            Path target = to.resolve(relative);
            Files.createDirectories(target.getParent());
            Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Map<String, String> delta(Map<String, String> before, Map<String, String> after) {
        Map<String, String> changed = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : after.entrySet()) {
            if (!entry.getValue().equals(before.get(entry.getKey()))) {
                changed.put(entry.getKey(), entry.getValue());
            }
        }
        return changed;
    }

    @Test
    void manualReplicationOfTheDeltaProducesTheSameTree(@TempDir Path temp) throws IOException {
        Path installed = TestInstance.pcl2(temp.resolve("installed"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        Map<String, String> before = TestInstance.snapshot(installed);

        String installOutput = run(installed, bootJar);
        assertTrue(installOutput.contains("INSTALL_OK"), installOutput);
        Map<String, String> delta = delta(before, TestInstance.snapshot(installed));
        assertFalse(delta.isEmpty(), "装完必须有一个非空的 delta，否则这条判据从未触发过");

        Path manual = TestInstance.pcl2(temp.resolve("manual"));
        replicate(delta, installed, manual);

        Map<String, String> byHand = TestInstance.snapshot(manual);
        for (String relative : delta.keySet()) {
            assertEquals(delta.get(relative), byHand.get(relative),
                    "手动路径必须落同一份字节：" + relative);
        }

        // 证伪：把其中一个字节改掉，逐文件比较必须点出那一条（否则「一致」只是比较器没看见）。
        String victim = delta.keySet().iterator().next();
        byte[] bytes = Files.readAllBytes(manual.resolve(victim));
        bytes[bytes.length - 1] ^= 0x01;
        Files.write(manual.resolve(victim), bytes);
        Map<String, String> tampered = TestInstance.snapshot(manual);
        List<String> differing = new ArrayList<>();
        for (String relative : delta.keySet()) {
            if (!delta.get(relative).equals(tampered.get(relative))) {
                differing.add(relative);
            }
        }
        assertEquals(List.of(victim), differing, "改一个字节必须只报出那一个文件：" + differing);
    }

    @Test
    void withoutReinstallTheWholeTreeStaysByteIdentical(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.official(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        String first = run(instance, bootJar);
        assertTrue(first.contains("INSTALL_OK"), first);

        Map<String, String> before = TestInstance.snapshot(instance);
        String output = run(instance, bootJar);

        // 判据是**整棵树逐文件哈希不变**，不是「有没有 REFUSED 行」：
        // 拒绝行 + 也写了文件是最糟的形态，只看日志会把它读成「没写」。
        assertEquals(before, TestInstance.snapshot(instance), "不带 --reinstall 时一个字节都不许变：" + output);
        assertTrue(output.contains("INSTALL_ALREADY_INSTALLED"), output);
    }

    @Test
    void aTargetThatCannotBeWrittenIsRefusedAndLeavesNoHalfWrittenFile(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.pcl2(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        // 占位冲突：让 versions/1.20.1-unimute 是一个普通文件而不是目录（见类注释里「不用只读目录」的理由）。
        Path blocked = instance.resolve("versions").resolve("1.20.1-unimute");
        Files.writeString(blocked, "not a directory", StandardCharsets.UTF_8);
        Map<String, String> before = TestInstance.snapshot(instance);

        String output = run(instance, bootJar);

        assertTrue(output.contains("REFUSED") || output.contains("INSTALL_FAILED"),
                "写不进去必须带码拒绝，而不是抛未捕获异常：" + output);
        Map<String, String> after = TestInstance.snapshot(instance);
        assertEquals(before, after, "拒绝后目录必须与拒绝前逐文件一致（事务边界）：" + output);
    }

    /**
     * 反例：实例里已经有一份**旧**备份时，失败后那份旧备份必须原样保留——
     * 失败路径收回的只能是「本轮按时间戳新建的那一份」，不许连带清掉别人的备份。
     */
    @Test
    void aFailedInstallRemovesOnlyItsOwnBackupAndKeepsAnOlderOne(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.pcl2(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        Path oldBackup = instance.resolve("unimute-backup").resolve("20200101T000000Z");
        Files.createDirectories(oldBackup.resolve("files"));
        Files.writeString(oldBackup.resolve("files").resolve("options.txt"), "old\n", StandardCharsets.UTF_8);
        Files.writeString(oldBackup.resolve("manifest.json"),
                "{\"schema\":\"unimute-backup/1\"}\n", StandardCharsets.UTF_8);
        Files.writeString(oldBackup.resolve("manifest.sha256"), "0000\n", StandardCharsets.UTF_8);
        Path blocked = instance.resolve("versions").resolve("1.20.1-unimute");
        Files.writeString(blocked, "not a directory", StandardCharsets.UTF_8);
        Map<String, String> before = TestInstance.snapshot(instance);
        Map<String, String> oldBefore = TestInstance.snapshot(oldBackup);

        String output = run(instance, bootJar);

        assertTrue(output.contains("REFUSED"), "写不进去必须带码拒绝：" + output);
        assertEquals(before, TestInstance.snapshot(instance),
                "失败后实例必须与之前逐文件一致（本轮备份收回、旧备份原样）：" + output);
        assertEquals(oldBefore, TestInstance.snapshot(oldBackup), "旧备份一个字节都不许动：" + output);
    }

    /**
     * 第二笔才失败：第一笔（版本 json）已经落盘，失败路径必须把它撤掉——只收回备份是不够的，
     * 那份 json 不是安装前就有的东西。
     */
    @Test
    void aFailureOnTheSecondWriteStillRestoresTheTree(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.pcl2(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        Path blocked = instance.resolve("libraries/dev/unimute/unimute-boot");
        Files.createDirectories(blocked.getParent());
        Files.writeString(blocked, "not a directory", StandardCharsets.UTF_8);
        Map<String, String> before = TestInstance.snapshot(instance);

        String output = run(instance, bootJar);

        assertTrue(output.contains("REFUSED"), "第二笔写不进去也必须带码拒绝：" + output);
        assertEquals(before, TestInstance.snapshot(instance),
                "已落盘的版本 json 必须被撤回（失败后与安装前逐文件一致）：" + output);
    }

    /**
     * {@code --reinstall} 的半装陷阱：第一笔替换了**既有**版本 json，其原件只在本轮备份里。
     * 第二笔失败后必须把原件还原，而不是把备份删掉。
     */
    @Test
    void aFailedReinstallGivesTheOriginalVersionJsonBack(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.pcl2(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        String first = run(instance, bootJar);
        assertTrue(first.contains("INSTALL_OK"), first);
        Path versionJson = instance.resolve("versions/1.20.1-unimute/1.20.1-unimute.json");
        byte[] original = Files.readAllBytes(versionJson);
        Path jarDir = instance.resolve("libraries/dev/unimute/unimute-boot/0.1.0");
        Files.delete(jarDir.resolve("unimute-boot-0.1.0.jar"));
        Files.delete(jarDir);
        Files.writeString(jarDir, "not a directory", StandardCharsets.UTF_8);
        Map<String, String> before = TestInstance.snapshot(instance);

        String output = run(instance, bootJar, "--reinstall");

        assertTrue(output.contains("REFUSED"), "重装写不进去必须带码拒绝：" + output);
        assertArrayEquals(original, Files.readAllBytes(versionJson), "原版本 json 必须逐字节还原：" + output);
        assertEquals(before, TestInstance.snapshot(instance), "重装失败后实例必须与之前逐文件一致：" + output);
    }

    /**
     * 真实可触发的一格：{@code launcher_profiles.json} 内容坏掉。检测只看它在不在，
     * 解析要到第三笔写入时才发生——于是前两笔（版本 json、boot jar）已经落盘，第三笔拒绝。
     */
    @Test
    void anUnparsableProfileRefusesAfterTwoWritesAndStillRestoresTheTree(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.official(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        Files.writeString(instance.resolve("launcher_profiles.json"), "{ 这不是 JSON\n", StandardCharsets.UTF_8);
        Map<String, String> before = TestInstance.snapshot(instance);

        String output = run(instance, bootJar);

        assertTrue(output.contains("INSTALL_PROFILES_UNREADABLE"),
                "profiles 读不出来必须带码拒绝：" + output);
        assertEquals(before, TestInstance.snapshot(instance),
                "第三笔失败后实例必须与安装前逐文件一致（前两笔撤掉）：" + output);
    }
}
