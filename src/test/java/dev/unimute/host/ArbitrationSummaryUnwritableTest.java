package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 裁决摘要写不出来：**自己的码、自己的出口，不冒充「输入不可读」，也不掐死启动**。
 *
 * <p>缺陷原形（审② C1）：{@code writeArbitrationFile} 声明 {@code throws IOException}，而入口那条
 * {@code catch (IOException)} 是给「坏 jar、坏映射表」准备的，于是「游戏目录只读」被写成
 * {@code LIBRARY_JAR_UNUSABLE}（{@code subject=library-jar}）——玩家会去查一个不存在的坏库。
 * 正常机器上游戏目录可写，这条路径一直没人走到。
 *
 * <p>不可写路径的造法沿用 {@code ReportWriteFailureTest}：「父路径是一个普通文件」，
 * {@code Files.writeString} 在所有平台都会因此失败，不依赖 POSIX 权限位，也不会因为以 root 运行而失效。
 *
 * <p>两个方向都要钉住：写不出去时必须带 {@link HostFailure#ARBITRATION_SUMMARY_UNWRITABLE} 且**不抛**；
 * 写字得出去时不许误报同一枚码，也不许多出一条 UNWRITTEN 行。
 */
class ArbitrationSummaryUnwritableTest {

    @BeforeEach
    @AfterEach
    void clearLedger() {
        HostBridge.reset();
    }

    @Test
    void unwritableGameDirGetsItsOwnCodeAndDoesNotAbort(@TempDir Path directory) throws Exception {
        Path blocked = Files.createFile(directory.resolve("not-a-directory"));
        Path expected = blocked.resolve("unimute-arbitration.txt");
        List<String> out = new ArrayList<>();

        List<String> blockedFindings =
                HostLauncher.writeArbitrationFile(List.of("--gameDir", blocked.toString()), List.of(), List.of(), out::add);

        assertTrue(blockedFindings.isEmpty(), "没有拦截结论时应为空；写盘失败不许改变拦截清单: " + blockedFindings);
        assertFalse(Files.exists(expected), "父路径是普通文件，目标不可能存在");

        String line = out.stream().filter(text -> text.startsWith("arbitration file=")).findFirst()
                .orElseThrow(() -> new AssertionError("写盘失败必须留一行台账，取到的输出: " + out));
        assertTrue(line.startsWith("arbitration file=UNWRITTEN"), "写盘失败的那一行不许冒充写成功: " + line);
        assertTrue(line.contains(HostFailure.ARBITRATION_SUMMARY_UNWRITABLE),
                "那一行必须带自己的码: " + line);
        assertFalse(line.contains("LIBRARY_JAR_UNUSABLE"),
                "写不出来不许冒充「库 jar 不可用」: " + line);
        assertTrue(line.contains(expected.toAbsolutePath().toString()), "那一行必须写出目标路径: " + line);
        assertTrue(line.contains("reason="), "那一行必须写出原因: " + line);

        assertTrue(HostBridge.gaps().stream()
                        .anyMatch(gap -> gap.code().equals(HostFailure.ARBITRATION_SUMMARY_UNWRITABLE)),
                "写盘失败要进放弃清单，否则启动摘要里这一格缺口没人看得见: " + HostBridge.gaps());
    }

    @Test
    void theSharedWriterIsTheOneBothEntriesUse() {
        Path directory = Path.of(System.getProperty("java.io.tmpdir"), "unimute-arbitration-shared-" + System.nanoTime());
        Path file = directory.resolve("unimute-arbitration.txt");
        List<String> out = new ArrayList<>();

        Optional<Path> written = ArbitrationFile.write(file, "clean", out::add);

        assertTrue(written.isEmpty(), "目录不存在时写不出来，返回值必须是空而不是一个没落盘的路径");
        assertTrue(out.stream().anyMatch(line -> line.contains(HostFailure.ARBITRATION_SUMMARY_UNWRITABLE)),
                "两条装配入口共用的写方必须给出同一枚码: " + out);
    }

    @Test
    void writableGameDirWritesTheFileAndReportsNothing(@TempDir Path gameDir) throws Exception {
        Path expected = gameDir.resolve("unimute-arbitration.txt");
        List<String> out = new ArrayList<>();

        HostLauncher.writeArbitrationFile(List.of("--gameDir", gameDir.toString()), List.of(), List.of(), out::add);

        assertTrue(Files.isRegularFile(expected), "写得出去时必须真的落盘: " + expected);
        assertTrue(out.stream().noneMatch(line -> line.contains(HostFailure.ARBITRATION_SUMMARY_UNWRITABLE)),
                "写成功时不许误报写盘失败: " + out);
        assertTrue(out.stream().noneMatch(line -> line.startsWith("arbitration file=UNWRITTEN")),
                "写成功时不许出现 UNWRITTEN 行: " + out);
        assertEquals(1, out.stream().filter(line -> line.startsWith("arbitration file=")).count(),
                "同一次只许一行: " + out);
    }

    @Test
    void theEntryNoLongerDeclaresTheSummaryWriteAsAnIoFailure() throws IOException {
        List<String> declared = new ArrayList<>();
        for (java.lang.reflect.Method method : HostLauncher.class.getDeclaredMethods()) {
            if (!method.getName().equals("writeArbitrationFile")) {
                continue;
            }
            for (Class<?> thrown : method.getExceptionTypes()) {
                declared.add(thrown.getName());
            }
        }

        assertFalse(declared.contains(IOException.class.getName()),
                "writeArbitrationFile 不许再声明 throws IOException——入口那条 catch 会把写不出去折成 LIBRARY_JAR_UNUSABLE");
    }
}
