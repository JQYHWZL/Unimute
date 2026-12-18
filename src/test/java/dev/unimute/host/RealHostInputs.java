package dev.unimute.host;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 真实宿主输入的唯一定位点：1.20.1 客户端 jar、随仓的 official→intermediary 表、混入包、版本 json。
 *
 * <h2>为什么要有这一个类</h2>
 *
 * <p>此前这六个用例各自硬编码两处绝对路径：客户端 jar 取 {@code D:/Minecraft/meta/...}，
 * 映射表取 {@code C:/Users/Administrator/.capy/work/host-jar/maps/intermediary/mappings/mappings.tiny}。
 * 后一份在任何机器上都不存在（{@code host-jar} 下只有索引 jar，没有 {@code maps}），于是
 * {@code assumeTrue(... && MAPPINGS)} 恒假，**这 15 条用例从上线起一次都没执行过，而报表上只是一行 skipped**
 * （UNIM-204 G-2）。判据缺失被读成「环境不适用」，正是这个仓库花了整整一轮去清掉的那种形态。
 *
 * <h2>缺输入怎么办</h2>
 *
 * <p>**不跳过，硬失败，并把「差什么、去哪儿取」写在失败信息里。** 表在仓里（{@code libs/maps/}），
 * 它不在就说明仓被改坏了；客户端 jar 由 {@code scripts/fetch-mojang-inputs.sh} 落到
 * {@code build/mojang-inputs/artifacts/1.20.1/}（CI 的 build 作业在 {@code Test} 之前就跑这一步）。
 * 两种都只因为「输入真的没有」而红，判据本身一条都没有放宽。
 */
final class RealHostInputs {

    /**
     * 随仓表：{@code official → mojmap → intermediary}，成员行齐（68666 条 m/f）。
     *
     * <p>方向必须是 official→intermediary：{@link IntermediaryNames#load} 与
     * {@code HostClassIndex.ofJar} 都按原版 jar 的 official 名读字节，再翻成运行期那个名字。
     * 这份表的 sha256 与来源写在同目录 {@code manifest.json} 与 {@code .properties} 里，
     * 由 {@code MappingLibrary} 一处读。
     */
    static final String TABLE = "official-mojmap-intermediary-d725f882.tiny";

    /** 客户端 jar 的覆盖变量：CI 与别处指向自己那份 1.20.1 客户端 jar 时用。 */
    static final String CLIENT_JAR_ENV = "UNIMUTE_MC_CLIENT_JAR";

    /** 库目录的覆盖变量：CI 由 {@code mc-inputs} 导出，指到本版本那份单版本库集。 */
    static final String LIBRARIES_ENV = "UNIMUTE_MC_LIBRARIES";

    /** {@code scripts/fetch-mojang-inputs.sh} 的产物房间（默认 {@code build/mojang-inputs/artifacts/<version>}）。 */
    private static final String MOJANG_ROOM = "build/mojang-inputs/artifacts/1.20.1";

    /** 混入包坐标：1.20.1 的 mixin 0.8.5，库集里就是这个相对路径。 */
    static final String MIXIN_RELATIVE = "org/spongepowered/mixin/0.8.5/mixin-0.8.5.jar";

    private RealHostInputs() {}

    /** 仓根：构建系统转发 {@code unimute.repoRoot}（理由同 {@code MappingTablePinningTest}）。 */
    static Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        return Path.of(configured == null || configured.isBlank() ? "." : configured)
                .toAbsolutePath()
                .normalize();
    }

    /** 随仓的 official→intermediary 表（不存在时也返回路径，由 {@link #require} 报准确的位置）。 */
    static Path mappings() {
        return repoRoot().resolve("libs/maps").resolve(TABLE);
    }

    /** 1.20.1 客户端 jar：覆盖变量优先，否则取 {@code fetch-mojang-inputs.sh} 的产物。 */
    static Path clientJar() {
        String override = System.getenv(CLIENT_JAR_ENV);
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        return repoRoot().resolve(MOJANG_ROOM).resolve("client.jar");
    }

    /** 与客户端 jar 同一个房间里的版本 json（{@code ClassLinkSweepTest} 从它读库清单）。 */
    static Path versionJson() {
        String override = System.getenv(CLIENT_JAR_ENV);
        if (override != null && !override.isBlank()) {
            Path beside = Path.of(override).toAbsolutePath().normalize().resolveSibling("version.json");
            if (Files.isRegularFile(beside)) {
                return beside;
            }
        }
        return repoRoot().resolve(MOJANG_ROOM).resolve("version.json");
    }

    /**
     * 库目录：优先 {@code build/mojang-inputs/libraries}——那是 {@code scripts/fetch-mojang-inputs.sh}
     * 按版本 json 生成的一整套（CI 的 build 作业在 {@code Test} 之前就跑它，88 个 jar）。
     *
     * <p>**不优先 {@code UNIMUTE_MC_LIBRARIES}**：CI 里那个变量由 {@code mc-inputs} 导出，内容是
     * {@code fetch-mc-libraries.sh} 的 {@code REQUIRED} 三条坐标（brigadier / datafixerupper / authlib），
     * 是「命名空间归属」那道门的最小集，**不是一棵库树**。早先把它当库树用，`ClassLinkSweepTest`
     * 一跑就 `NoSuchFileException: …httpclient-4.5.13.jar`——闸门第一次真的开，撞出来的就是这个。
     */
    static Path libraries() {
        Path generated = repoRoot().resolve(MOJANG_ROOM).resolveSibling("libraries");
        if (Files.isDirectory(generated)) {
            return generated;
        }
        String override = System.getenv(LIBRARIES_ENV);
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        return Path.of("D:/Minecraft/meta/libraries");
    }

    /** 混入包本身。 */
    static Path mixinJar() {
        return libraries().resolve(MIXIN_RELATIVE);
    }

    /** 「客户端 jar + 映射表 + 混入包」（{@code UnsupportedShimBoundaryTest}）。 */
    static void requireWithMixin() {
        requireInputs(clientJar(), mappings(), mixinJar());
    }

    /** 只要「客户端 jar + 映射表」两样（四个类用它）。 */
    static void require() {
        requireInputs(clientJar(), mappings());
    }

    /** 「客户端 jar + 映射表 + 版本 json」（{@code ClassLinkSweepTest} 还要读库清单）。 */
    static void requireWithVersionJson() {
        requireInputs(clientJar(), mappings(), versionJson());
    }

    /**
     * 缺输入时**不放行**：抛 {@link IllegalStateException} 并点名每一个缺口与取法。
     *
     * <p>不用 {@code Assumptions}：跳过会让这 15 条用例在任何没有输入的机器上重新变成「没跑」，
     * 而那正是这一笔要修掉的东西。只因为输入缺失而红，是唯一可接受的失败原因。
     */
    private static void requireInputs(Path... inputs) {
        List<String> missing = new ArrayList<>();
        for (Path input : inputs) {
            if (!Files.isRegularFile(input)) {
                missing.add(input.toString());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("真实宿主输入缺失，这条判据无从谈起（缺输入才红，不是判据放宽）: "
                    + missing + "；客户端 jar 与版本 json 由 `bash scripts/fetch-mojang-inputs.sh --require 1.20.1/mojmap`"
                    + " 落到 " + repoRoot().resolve(MOJANG_ROOM) + "（CI 的 build 作业在 Test 之前就跑它），"
                    + "随仓表应在 libs/maps/" + TABLE + "（它不在说明仓被改坏了）");
        }
    }
}
