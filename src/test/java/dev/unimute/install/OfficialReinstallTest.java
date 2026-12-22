package dev.unimute.install;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * D-34：**官方启动器实例上的 {@code --reinstall} 必须能走通**，且用户的原版版本目录一个字节都不动。
 *
 * <p>缺陷形态：装过一次之后 {@code versions/} 下同时有用户的 {@code 1.20.1} 与我们落的 {@code 1.20.1-unimute}；
 * {@code InstanceShape#chooseVersion} 把两个都当 1.20.1 族候选 → {@code INSTALL_VERSION_AMBIGUOUS}，
 * 于是「重装」在官方实例上永远走不通（pcl2 夹具能过，只是因为它没有 {@code versions/1.20.1}）。
 */
class OfficialReinstallTest {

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
        assertEquals(0, code, "安装必须成功（退出码 " + code + "）：\n" + text);
        return text;
    }

    @Test
    void officialInstanceCanReinstallWithoutTouchingTheVanillaVersion(@TempDir Path temp) throws IOException {
        Path instance = TestInstance.official(temp.resolve("instance"));
        Path bootJar = TestInstance.bootJar(temp, BOOT_VERSION);
        Path vanilla = instance.resolve("versions/1.20.1/1.20.1.json");
        byte[] vanillaBefore = Files.readAllBytes(vanilla);

        String first = run(instance, bootJar);
        assertTrue(first.contains("INSTALL_OK"), "第一次安装要真的落下：\n" + first);

        String second = run(instance, bootJar, "--reinstall");
        assertTrue(second.contains("INSTALL_OK"),
                "官方实例上的 --reinstall 必须走通——不许因为 versions/ 下多了我们自己那一份就判歧义（D-34）：\n" + second);

        assertArrayEquals(vanillaBefore, Files.readAllBytes(vanilla),
                "用户的原版版本目录一个字节都不许动");
        assertTrue(Files.isRegularFile(instance.resolve(InstallTransaction.versionJsonRelative())),
                "重装之后我们自己的版本 json 仍在");
    }
}
