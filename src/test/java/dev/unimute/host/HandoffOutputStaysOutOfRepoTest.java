package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 生成器不许把仓库当缺省输出目录。
 *
 * <p>事故（2026-12-17）：{@code tools/classgate/shims/forge/forge_patch_census.py} 的 {@code --out}
 * 缺省指向被跟踪的 {@code libs/patch-donors/forge-vanilla-member-patches.tsv}，任何人跑一次（或任何批处理跑到它）
 * 就把工作树弄脏，而提交惯用 {@code git add -A}，于是 18 行变 1712 行被一起带进 PR。
 * 同一族本月已经出现过一次（{@code .pyc} 被 {@code pr_create} 一并提交）。
 *
 * <p>本类的四条判据**两个方向都做**，不留「从未触发过」的那种：
 * <ul>
 *   <li>负向①：仓库 {@code libs/} 在跑完这些用例后必须干净（拦任何写者，不止这一个脚本）；</li>
 *   <li>负向②：脚本源码里不存在指向仓库的 {@code --out} 缺省，且 {@code --in-place} 与 {@code return 2} 在；</li>
 *   <li>正向①：不带 {@code --out}/{@code --in-place} 跑一次，**退出码 2** 且打印 {@code [CENSUS_OUT_REQUIRED]}
 *       ——证明那道闸真的会落下来，不是常量；</li>
 *   <li>正向②：带 {@code --out <临时路径>} 跑一次，**退出码 0**、文件落在临时目录（只有表头一行）、仓库仍干净。</li>
 * </ul>
 *
 * <p>正向②用合成输入跑（空语料目录 + 一个只有 MANIFEST 的空 jar 顶替上游件），
 * 这样它在 CI 上也能跑（{@code python3} 在 runner 上有，上游 jar 与真语料不在），
 * 不需要 {@code assumeTrue} 跳过——跳过等于没验。
 */
class HandoffOutputStaysOutOfRepoTest {

    private static final String SCRIPT = "tools/classgate/shims/forge/forge_patch_census.py";

    /** `--out` 一旦有路径缺省，跑一次就可能写进被跟踪的路径；缺省必须是不存在（None）。 */
    private static final String OUT_NO_DEFAULT = "\"--out\", default=None";

    /** 负向①：跑完这些用例之后，被跟踪的表不许被任何人写过。 */
    @Test
    void gitStatusUnderHandoffsIsEmpty() throws Exception {
        Result status = run(List.of("git", "status", "--porcelain", "--", "libs/"), null);
        assertEquals(0, status.exit(), () -> "git status 自身失败: " + status);
        assertEquals("", status.stdout().strip(), () -> "libs/ 下出现未提交改动，说明有东西在往仓库里写: "
                + status.stdout());
    }

    /** 负向②：根因那一行要消失，显式维护动作要存在。 */
    @Test
    void censusScriptHasNoRepoPointingOutDefault() throws IOException {
        String source = read(SCRIPT);
        assertTrue(source.contains(OUT_NO_DEFAULT),
                "--out 的缺省必须是不给（给了路径缺省谁跑一次都可能脏树），输出路径必须显式指定");
        assertTrue(source.contains("\"--in-place\""), "维护批需要一个显式选择（--in-place）才能写回被跟踪的表");
        assertTrue(source.contains("CENSUS_OUT_REQUIRED"), "拒绝写仓库时必须带一个可被断言匹配的码");
        assertTrue(source.contains("CENSUS_OUT_TRACKED"), "目标就是被跟踪的表时必须另有码");
    }

    /** 正向①：不给输出就退 2——证明那道闸会落下来。 */
    @Test
    void censusWithoutOutIsRefused() throws Exception {
        Result run = run(List.of(python(), SCRIPT), null);
        assertEquals(2, run.exit(), () -> "不给 --out 时必须以退出码 2 拒绝，实际: " + run);
        assertTrue(run.merged().contains("CENSUS_OUT_REQUIRED"), () -> "拒绝时必须打印 CENSUS_OUT_REQUIRED: " + run);
        assertEquals("", run(List.of("git", "status", "--porcelain", "--", "libs/"), null).stdout().strip(),
                "被拒绝的那次不许有任何落盘");
    }

    /** 正向②：给了 --out 就只写到那里。 */
    @Test
    void censusWithOutWritesOnlyToTheGivenPath(@TempDir Path directory) throws Exception {
        Path corpus = Files.createDirectories(directory.resolve("corpus"));
        Path upstream = emptyJar(directory.resolve("empty-upstream.jar"));
        Path out = directory.resolve("out.tsv");

        Result run = run(List.of(python(), SCRIPT,
                "--corpus", corpus.toString(),
                "--upstream", upstream.toString(),
                "--out", out.toString()), null);
        assertEquals(0, run.exit(), () -> "给了 --out 应当成功，实际: " + run);
        assertTrue(Files.exists(out), "输出必须落在 --out 指定的位置");
        assertEquals(1, Files.readAllLines(out, StandardCharsets.UTF_8).size(),
                "空语料 + 空上游件时只应写出表头一行");
        assertEquals("", run(List.of("git", "status", "--porcelain", "--", "libs/"), null).stdout().strip(),
                "生成器跑完之后仓库必须仍然干净");
    }

    private static Path emptyJar(Path target) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return target;
    }

    private static String python() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
                ? "python" : "python3";
    }

    private static String read(String relative) throws IOException {
        return Files.readString(Path.of(relative), StandardCharsets.UTF_8);
    }

    private static Result run(List<String> command, Path workingDirectory) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        if (workingDirectory != null) {
            builder.directory(workingDirectory.toFile());
        }
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new Result(process.waitFor(), output);
    }

    private record Result(int exit, String stdout) {
        String merged() {
            return stdout;
        }
    }
}
