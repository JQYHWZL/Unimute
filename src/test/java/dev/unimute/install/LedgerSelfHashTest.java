package dev.unimute.install;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * D-13：台账**不许记自己的哈希**。
 *
 * <p>缺陷形态：那一段哈希循环跑在 {@code write(ledgerPath, …)} 之前，而 {@code created} 含台账自身 →
 * 记下来的是**写前**状态（{@code --reinstall} 时就是旧台账的 sha），于是
 * {@code InstallLedger#matchesOnDisk} 恒 false、回滚一律被判「被用户改过」。
 */
class LedgerSelfHashTest {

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
        assertEquals(0, code, "安装必须成功：" + text);
        return text;
    }

    @Test
    void reinstallLedgerDoesNotRecordItsOwnHash(@TempDir Path temp) throws IOException {
        // 夹具用 pcl2：与既有那条「重装失败要还原原件」的用例同一套（InstallerEndToEndTest
        // aFailedReinstallGivesTheOriginalVersionJsonBack）。official 夹具装完一次之后，
        // 实例里会同时有 versions/1.20.1 与我们装的 versions/1.20.1-unimute，
        // 第二次安装会先被 SHAPE 探针判「两个版本目录」而拒——那是夹具形态问题，不是本用例要验的东西。
        Path instance = TestInstance.pcl2(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);

        String first = run(instance, bootJar);
        assertTrue(first.contains("INSTALL_OK"), "第一次安装要真的落下：" + first);
        String second = run(instance, bootJar, "--reinstall");
        assertTrue(second.contains("INSTALL_OK"), "重装要真的落下（这是本用例的前提）：" + second);

        InstallLedger ledger = InstallLedger.read(instance.resolve(InstallTransaction.LEDGER));
        assertFalse(ledger.files().containsKey(InstallTransaction.LEDGER),
                "台账不能记自己的哈希：那一段算在写台账之前，记下来的是写前状态（D-13）");
        assertTrue(ledger.matchesOnDisk(instance),
                "台账与磁盘必须一致——少记自己那一格只影响自引用，不放松幂等判断");
    }
}
