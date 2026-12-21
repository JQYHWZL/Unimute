package dev.unimute.host;

import dev.unimute.preflight.host.HostIndexJarBuilder;
import dev.unimute.preflight.host.HostNameMappings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
 *
 * <h2>宿主索引也在这里产（{@link #intermediaryIndex()} / {@link #mojmapIndex()}）</h2>
 *
 * <p>索引这类产物在本仓只有内容、没有版本，唯一的合法产出方是生成器本身。此前有七条真实宿主用例
 * 读的是 {@code ~/.capy/work/host-jar/} 下的本机遗留文件——CI 从不创建那个目录，于是它们全部
 * {@code assumeTrue} 恒假、永久 SKIPPED，而报表上只有一行 skipped，「没跑」和「验过了」分不开。
 *
 * <p>现在索引由本类**就地生成**：输入是 CI 一定有的两件（客户端 jar + 随仓表），产物按输入内容寻址
 * 落在 {@code build/test-host-index/}。同名即同输入，换输入即换名字——不存在「读到上一次那份」。
 */
public final class RealHostInputs {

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

    /** 同一个脚本按版本 json 生成的整套库（88 个 jar）：库目录的第一档。 */
    static final String GENERATED_LIBRARIES = "build/mojang-inputs/libraries";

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
    public static Path clientJar() {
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
     *
     * <p><b>第三档是「硬失败」，不是「本机那棵树」。</b> 此前这里写死 {@code D:/Minecraft/meta/libraries}：
     * 那台机器上一切静默通过，别的机器上这批用例换成另一个原因红，而两份报表读起来一模一样。
     * 「唯一定位点」的最后一档只能是拒绝，否则定位点自己就是后门。
     */
    static Path libraries() {
        return librariesFrom(repoRoot().resolve(GENERATED_LIBRARIES), System.getenv(LIBRARIES_ENV));
    }

    /**
     * {@link #libraries()} 的判据本体：生成目录 → 覆盖变量 → 抛。
     *
     * <p>抽成纯函数是为了反例可测：喂「两档都不在」必须拿到带码的失败，而这条在真实机器上
     * 永远构造不出来（生成目录在 CI 上一定存在，覆盖变量在别处可能被导出）。
     */
    static Path librariesFrom(Path generated, String override) {
        if (Files.isDirectory(generated)) {
            return generated;
        }
        if (override != null && !override.isBlank()) {
            Path resolved = Path.of(override).toAbsolutePath().normalize();
            if (!Files.isDirectory(resolved)) {
                throw new IllegalStateException("INPUT_MISSING: " + LIBRARIES_ENV + " 指到 " + resolved
                        + "，但那里不是目录；变量给了就是它，不回落别的档（回落会让「指错了」看起来像「没指」）");
            }
            return resolved;
        }
        throw new IllegalStateException("INPUT_MISSING: 库目录不存在（" + LIBRARIES_ENV + " 未设置，"
                + generated + " 也不存在）；用 `bash scripts/fetch-mojang-inputs.sh --require 1.20.1/mojmap`"
                + " 生成 " + GENERATED_LIBRARIES + "，或把 " + LIBRARIES_ENV + " 指到一棵 1.20.1 库树");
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

    /** Mojang ProGuard 文本（mojmap 命名索引的输入）：与客户端 jar 同一间房，由同一个脚本落盘。 */
    static final String MOJMAP_TEXT_ENV = "UNIMUTE_MC_MOJMAP_TEXT";

    /** 就地生成的宿主索引落点：仓库内 `build/`，按输入内容寻址，不进 git。 */
    private static final String TEST_INDEX_ROOM = "build/test-host-index";

    /**
     * Mojang ProGuard 文本：覆盖变量优先，否则取 {@code fetch-mojang-inputs.sh} 的产物。
     *
     * <p>此前这条用例读的是 {@code ~/.capy/work/host-jar/maps/client-mappings-1.20.1.txt}——一个本机
     * 某轮的手工目录，CI 从不创建，于是整族用例恒 SKIPPED。现在读的是 CI 的 build 作业在 {@code Test}
     * 之前就会落盘的那一份。
     */
    public static Path mojmapText() {
        String override = System.getenv(MOJMAP_TEXT_ENV);
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        return repoRoot().resolve(MOJANG_ROOM).resolve("client-mappings.txt");
    }

    /**
     * {@code libs/maps/} 下按角色取**唯一**一张表：命中零份或多份都硬红。
     *
     * <p>不挑一份：索引与表只有内容、没有版本，多份并存时「我验的是哪一份」说不清——这条规矩是
     * {@code scripts/host-index.sh} 的 {@code resolve_unique} 早就写死的，这里照抄同一口径。
     */
    public static Path uniqueTable(String role, String glob) {
        Path maps = repoRoot().resolve("libs/maps");
        List<Path> hits = new ArrayList<>();
        try (var stream = Files.newDirectoryStream(maps, glob)) {
            stream.forEach(hits::add);
        } catch (IOException failure) {
            throw new UncheckedIOException("读不了随仓映射目录: " + maps, failure);
        }
        List<Path> sorted = hits.stream().sorted().toList();
        if (sorted.size() == 1) {
            return sorted.get(0);
        }
        throw new IllegalStateException("随仓映射表 " + role + " 命中 " + sorted.size() + " 份（" + sorted
                + "，模式 libs/maps/" + glob + "）：索引只有内容没有版本，这里不许挑一份。"
                + "多份并存时先确认哪一份是当前口径，删/移走其余的，再跑这条用例");
    }

    /** {@code official → mojmap → intermediary} 三列表：intermediary 命名索引的输入（成员行齐）。 */
    public static Path officialToIntermediaryTable() {
        return uniqueTable("official→mojmap→intermediary", "official-mojmap-intermediary-*.tiny");
    }

    /** {@code mojmap → intermediary} 两列表：写进索引的别名表（按名字找类型的那条路）。 */
    public static Path mojmapToIntermediaryTable() {
        return uniqueTable("mojmap→intermediary", "mojmap-intermediary-*.tiny");
    }

    /**
     * 1.20.1 的 intermediary 命名宿主索引：**就地生成**，不读任何本机遗留目录。
     *
     * <p>这是本轮修的那件事本身：此前四条用例把 {@code ~/.capy/work/host-jar/client-intermediary-4c74a547.jar}
     * 当固定名读，而那个文件 CI 里没有任何产出方（据其 provenance，它还是 1.21.1 的客户端字节），
     * 于是它们在任何一次 CI 上都是 {@code assumeTrue(false)} —— 报表上只有一行 skipped。
     * 现在两份输入都在 CI：客户端 jar 与表。
     *
     * <p>输入按内容寻址命名（{@code <命名空间>-<客户端 jar 的 sha8>-<表的 sha8>.jar}），所以同名即同输入，
     * 同一发构建里五条用例共用一份产物；换了输入就是另一个名字，不会有人读到过期索引。
     */
    public static Path intermediaryIndex() {
        return hostIndex("intermediary").jar();
    }

    /** 1.20.1 的 mojmap 命名宿主索引：同样就地生成（Forge / NeoForge 的目标名写在 mojmap）。 */
    public static Path mojmapIndex() {
        return hostIndex("mojmap").jar();
    }

    /** 同 {@link #intermediaryIndex()}，但要那份产物自报的数（类数、映射覆盖、sha256）。 */
    public static HostIndexJarBuilder.Projection intermediaryProjection() {
        return hostIndex("intermediary");
    }

    /** 同 {@link #mojmapIndex()}，但要那份产物自报的数。 */
    public static HostIndexJarBuilder.Projection mojmapProjection() {
        return hostIndex("mojmap");
    }

    private static final java.util.Map<String, HostIndexJarBuilder.Projection> BUILT = new java.util.HashMap<>();

    /** 同一发构建里只生成一次（Surefire 复用同一个 JVM）：两条用例要同一份索引时不该建两遍。 */
    private static synchronized HostIndexJarBuilder.Projection hostIndex(String namespace) {
        HostIndexJarBuilder.Projection cached = BUILT.get(namespace);
        if (cached != null) {
            return cached;
        }
        Path client = clientJar();
        Path table = "mojmap".equals(namespace) ? mojmapText() : officialToIntermediaryTable();
        requireInputs(client, table);
        HostIndexJarBuilder.Projection projection;
        try {
            Path out = repoRoot().resolve(TEST_INDEX_ROOM)
                    .resolve(namespace + "-" + sha8(client) + "-" + sha8(table) + ".jar");
            if (Files.isRegularFile(out)) {
                // 复用已有产物时，数**从产物自己的 provenance 读回来**，不在这里另算一份：
                // 用例断言的是「这份索引覆盖了多少类」，那必须是被验那份产物自报的数。
                projection = projectionOf(out, namespace);
            } else {
                Files.createDirectories(out.getParent());
                HostNameMappings naming = "mojmap".equals(namespace)
                        ? HostNameMappings.fromProguardText("mojmap", table)
                        : HostNameMappings.fromTinyV2("intermediary", table);
                HostNameMappings alias = "mojmap".equals(namespace)
                        ? null
                        : HostNameMappings.fromTinyV2("intermediary", mojmapToIntermediaryTable());
                HostIndexJarBuilder.project(client, out, naming, List.of(), null, alias, null);
                // 数一律从**产物自己的 provenance** 读回来，不用生成器返回的那个记录：
                // 实测同一次生成里两者不一致（mojmap 产物自报 mapped.classes=7436，
                // 而返回的 Projection.mappedClasses()=7411），用例断言的是「这份产物覆盖了多少类」，
                // 那必须是产物自报的数。这个不一致本身是产品侧的一条 finding，已记进报告。
                projection = projectionOf(out, namespace);
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(
                    "就地生成 " + namespace + " 宿主索引失败（输入 " + client + " / " + table + "）", failure);
        }
        BUILT.put(namespace, projection);
        return projection;
    }

    /**
     * 从产物自己的 {@code META-INF/unimute-host-index.properties} 读回那几项自报的数。
     *
     * <p>键缺席时**抛**，不回落到 0：0 会被读成「这个命名空间一个类都没映射上」，
     * 那正是本仓最贵的一类假结论（把我们的数据不全算到模组头上）。
     */
    private static HostIndexJarBuilder.Projection projectionOf(Path jar, String namespace) throws IOException {
        java.util.Properties properties = new java.util.Properties();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile());
                java.io.InputStream stream = zip.getInputStream(
                        zip.getEntry(HostIndexJarBuilder.PROVENANCE_ENTRY))) {
            properties.load(stream);
        }
        return new HostIndexJarBuilder.Projection(
                jar,
                sha256(jar),
                namespace,
                number(properties, "source.classes", jar),
                number(properties, "namespace.mapped.classes", jar),
                new HostIndexJarBuilder.MemberCoverage(
                        number(properties, "mapped.members", jar),
                        number(properties, "total.members", jar),
                        List.of()));
    }

    private static int number(java.util.Properties properties, String key, Path jar) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank() || "none".equals(value)) {
            throw new IllegalStateException("索引产物 " + jar + " 没有自报 " + key
                    + "：这一格不可核对（键缺席不是 0），删掉 " + TEST_INDEX_ROOM + " 重建");
        }
        return Integer.parseInt(value.trim());
    }

    /** 整份 sha256（hex），用于报数与名字自证。 */
    static String sha256(Path file) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder();
            for (byte value : digest) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (IOException failure) {
            throw new UncheckedIOException("读不了 " + file, failure);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("JVM 没有 SHA-256", failure);
        }
    }

    /** 文件 sha256 的前 8 位：按内容寻址的名字只用这两样东西算（输入身份），不用时间、不用「最新」。 */
    static String sha8(Path file) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            StringBuilder hex = new StringBuilder();
            for (int index = 0; index < 4; index++) {
                hex.append(String.format("%02x", digest[index]));
            }
            return hex.toString();
        } catch (IOException failure) {
            throw new UncheckedIOException("读不了 " + file, failure);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("JVM 没有 SHA-256", failure);
        }
    }
}
