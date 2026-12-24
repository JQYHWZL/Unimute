package dev.unimute.preflight.host;

import dev.unimute.cache.CacheKey;
import dev.unimute.failure.CapabilityGapCodes;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.TreeMap;

/**
 * 预检表打包的两个动作：**建包**（`build`）与**自检**（`verify`）。
 *
 * <p>打包把两张表按内容寻址放进一个目录，并写一份 `META-INF/unimute-tables/manifest.properties`：
 * 每张表记名字、正文 sha256、字节数、版本、来源、许可证。`scripts/loader-dist.sh` 把整个目录原样塞进
 * 加载器 jar，运行期由 {@link PatchProvenance} 读同一份清单。
 *
 * <h2>为什么许可证与来源必须进清单</h2>
 *
 * <p>三来源表是**派生数据**：原版客户端字节（Mojang EULA）+ Forge 补丁面（LGPL-2.1）+ 加载器自己的垫片面。
 * yarn 对照表来自 yarn 发布物（CC0-1.0）。发行件里带什么、依据是什么，读发行件的人有权一眼看到，
 * 而不是回头翻生成脚本。清单里这两栏不许写「未知」。
 *
 * <h2>缺一张表不是失败</h2>
 *
 * <p>yarn 对照表由另一条线产出；它还没落地时，本工具**记 absent 与原因**，不伪造、也不让整份打包失败——
 * 但三来源表必须在，因为运行期归因靠它；缺了就是 `MAPPING_TABLE_ABSENT`。
 */
public final class PreflightTableBundleMain {

    /** 清单里三来源表的来源栏：三份输入各自是什么，连同 sha。 */
    static final String THREE_SOURCE_SOURCE =
            "derived: minecraft-client-jar + forge-patch-surface + unimute-shim-face";

    /** 三来源表的许可证：派生自 Mojang 原版字节与 Forge 补丁面。 */
    static final String THREE_SOURCE_LICENSE =
            "derived-data: minecraft 1.20.1 (Mojang EULA) + forge 47.4.28 (LGPL-2.1) + unimute shim face";

    /** yarn 对照表的许可证。 */
    static final String YARN_LICENSE = "yarn mappings (CC0-1.0)";

    private static final int EXIT_USAGE = 2;
    private static final int EXIT_FAILED = 3;

    private PreflightTableBundleMain() {}

    public static void main(String[] args) {
        System.exit(dispatchOrRefuse(args));
    }

    private static int dispatchOrRefuse(String[] args) {
        try {
            return dispatch(args);
        } catch (IllegalArgumentException usage) {
            return refuse(EXIT_USAGE, "usage: " + usage.getMessage());
        } catch (IOException unreadable) {
            return refuse(EXIT_FAILED, "preflight-tables failed: " + unreadable.getMessage());
        }
    }

    /** 拒绝汇：把结局写成一行、带回退出码。别处各自打印就是第二个入口。 */
    private static int refuse(int exitCode, String line) {
        System.err.println(line);
        return exitCode;
    }

    private static int dispatch(String[] args) throws IOException {
        Map<String, List<String>> options = options(args);
        if (options.containsKey("verify")) {
            Path directory = Path.of(first(options, "verify"));
            PatchProvenance provenance = PatchProvenance.fromDirectory(directory);
            System.out.println(provenance.line());
            ThreeSourceDiff table = provenance.requireTable();
            System.out.println("bundle.verify=ok rows=" + table.rows().size() + " coordinates=" + table.coordinates());
            return 0;
        }
        if (!options.containsKey("out")) {
            throw new IllegalArgumentException("要么 --out <目录>（建包），要么 --verify <目录>（自检）");
        }
        Path out = Path.of(first(options, "out"));
        Options build = new Options(
                Path.of(first(options, "vanilla")),
                Path.of(first(options, "surface")),
                Optional.ofNullable(firstOrNull(options, "shim")).map(Path::of),
                Optional.ofNullable(firstOrNull(options, "maps")).map(Path::of),
                firstOrNull(options, "mc-version") == null
                        ? dev.unimute.host.LoaderIdentity.minecraft()
                        : firstOrNull(options, "mc-version"),
                firstOrNull(options, "loader-version") == null
                        ? dev.unimute.host.LoaderIdentity.versionOf("forge")
                        : firstOrNull(options, "loader-version"));
        Path manifest = buildBundle(build, out);
        System.out.println("bundle.manifest=" + manifest.toAbsolutePath());
        return 0;
    }

    record Options(
            Path vanilla,
            Path surface,
            Optional<Path> shim,
            Optional<Path> maps,
            String minecraftVersion,
            String loaderVersion) {}

    /**
     * 建包：三来源表（必需）+ yarn 对照表（有就带、没有就记 absent 与原因）+ 清单。
     *
     * @return 清单路径
     */
    static Path buildBundle(Options options, Path out) throws IOException {
        Path directory = out.resolve("META-INF/unimute-tables");
        Files.createDirectories(directory);

        MemberSnapshot vanilla = MemberSnapshot.of(
                "vanilla-client-jar", HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.host(options.vanilla()))));
        PatchSurfaceTable.Table surface = PatchSurfaceTable.read(options.surface());
        MemberSnapshot shim = options.shim()
                .map(path -> {
                    try {
                        return MemberSnapshot.of("unimute-shim-face", indexOf(path), HostIndexJarBuilder::isShimPackage);
                    } catch (IOException unreadable) {
                        throw new IllegalStateException("垫片源读不动: " + path + "（" + unreadable.getMessage() + "）",
                                unreadable);
                    }
                })
                .orElseGet(() -> new MemberSnapshot("unimute-shim-face(absent)", Map.of()));
        ThreeSourceDiff diff = ThreeSourceDiff.build(vanilla, shim, surface);
        Path table = diff.writeGzip(directory, PreflightTableBundleMain.class.getName());
        byte[] tableStored = Files.readAllBytes(table);

        Map<String, String> manifest = new TreeMap<>();
        manifest.put("format", PatchProvenance.FORMAT);
        manifest.put("generator", PreflightTableBundleMain.class.getName());
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".name", table.getFileName().toString());
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".sha256", CacheKey.sha256Hex(tableBody(table)));
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".bytes", Integer.toString(tableStored.length));
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".format", ThreeSourceDiff.FORMAT);
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".compression", "gzip");
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".version",
                options.minecraftVersion() + "-" + options.loaderVersion());
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".source", THREE_SOURCE_SOURCE);
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".license", THREE_SOURCE_LICENSE);
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".rows", Integer.toString(diff.rows().size()));
        manifest.put("table." + PatchProvenance.THREE_SOURCE + ".coordinates",
                Integer.toString(diff.coordinates()));
        manifest.put("source.vanilla.sha256", CacheKey.sha256Hex(Files.readAllBytes(options.vanilla())));
        manifest.put("source.patch.sha256", surface.sha256());

        Optional<Path> yarn = options.maps().flatMap(PreflightTableBundleMain::yarnAliasOf);
        if (yarn.isPresent()) {
            Path source = yarn.get();
            Map<String, String> yarnProperties = propertiesOf(PreflightTableBundleMain.sidecarOf(source));
            String recorded = yarnProperties.getOrDefault("table.sha256", "");
            byte[] bytes = Files.readAllBytes(source);
            String actual = CacheKey.sha256Hex(bytes);
            if (!actual.equals(recorded)) {
                throw new IllegalStateException(CapabilityGapCodes.Code.PATCH_PROVENANCE_MISMATCH.code()
                        + ": yarn 对照表 " + source.getFileName() + " 的正文哈希是 " + actual
                        + "，sidecar 记的是 " + recorded + "——拿一份与清单不符的表打进发行件，"
                        + "读它的人会把两个不同的名字当成一对");
            }
            Path copy = directory.resolve(source.getFileName().toString());
            Files.write(copy, bytes);
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".name", copy.getFileName().toString());
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".sha256", actual);
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".bytes", Integer.toString(bytes.length));
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".format", "tsv");
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".compression", "none");
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".version",
                    yarnProperties.getOrDefault("source.jar", "?"));
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".source",
                    "derived: " + yarnProperties.getOrDefault("source.jar", "?") + " sha256="
                            + yarnProperties.getOrDefault("source.jar.sha256", "?"));
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".license", YARN_LICENSE);
        } else {
            // 缺件不是失败，但必须写出「缺的是哪一份、为什么不带」：空着与「没有这张表」在产物里长得一样。
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".state", "absent");
            manifest.put("table." + PatchProvenance.YARN_ALIAS + ".reason",
                    options.maps().isPresent()
                            ? "libs/maps 下没有 yarn-alias-*.tsv（yarn 对照表由另一条线产出，尚未落地）"
                            : "没有给 --maps：这次打包不试图带 yarn 对照表");
        }

        Path properties = directory.resolve("manifest.properties");
        StringBuilder text = new StringBuilder();
        text.append("# preflight table bundle; every consumer checks table.<name>.sha256\n");
        manifest.forEach((key, value) -> text.append(key).append('=').append(value).append('\n'));
        Files.writeString(properties, text.toString(), StandardCharsets.UTF_8);

        System.out.println("bundle.table=" + table.getFileName() + " rows=" + diff.rows().size()
                + " coordinates=" + diff.coordinates()
                + " source.vanilla=" + diff.rows(MemberSource.VANILLA).size()
                + " source.patch=" + diff.rows(MemberSource.PATCH_ADDED).size()
                + " source.shim=" + diff.rows(MemberSource.SHIM_ADDED).size()
                + " unlabeled=" + diff.unlabeled().size());
        System.out.println("bundle.yarn-alias=" + (yarn.isPresent() ? yarn.get().getFileName() : "absent"));
        return properties;
    }

    /** 表正文（解压后的字节）：清单里的 sha256 锚在它上面，不锚在压缩形态上。 */
    private static byte[] tableBody(Path table) throws IOException {
        byte[] stored = Files.readAllBytes(table);
        return table.getFileName().toString().endsWith(".gz") ? ThreeSourceDiff.gunzip(stored) : stored;
    }

    /** {@code libs/maps} 下的 yarn 对照表；有多份就拒——「哪一份」不许猜。 */
    static Optional<Path> yarnAliasOf(Path mapsDirectory) {
        if (!Files.isDirectory(mapsDirectory)) {
            return Optional.empty();
        }
        List<Path> found = new ArrayList<>();
        try (java.util.stream.Stream<Path> files = Files.list(mapsDirectory)) {
            for (Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                if (name.startsWith("yarn-alias-") && name.endsWith(".tsv")) {
                    found.add(file);
                }
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("读不动 maps 目录 " + mapsDirectory + ": " + unreadable.getMessage(),
                    unreadable);
        }
        if (found.size() > 1) {
            List<String> names = new ArrayList<>();
            for (Path path : found) {
                names.add(path.getFileName().toString());
            }
            throw new IllegalArgumentException("maps 目录里有多份 yarn 对照表 " + names
                    + "：哪一份生效不许猜，删掉旧的再打包");
        }
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    private static Path sidecarOf(Path table) {
        String name = table.getFileName().toString();
        return table.getParent().resolve(
                name.substring(0, name.length() - ".tsv".length()) + ".properties");
    }

    private static Map<String, String> propertiesOf(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException(dev.unimute.failure.Refusals.MAPPING_TABLE_ABSENT
                    + ": " + file.getFileName() + " 旁边没有 sidecar（" + file + "）——没有清单就说不清这份表怎么生成的");
        }
        Properties loaded = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            loaded.load(reader);
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String key : loaded.stringPropertyNames()) {
            values.put(key, loaded.getProperty(key));
        }
        return values;
    }

    private static HostClassIndex indexOf(Path path) throws IOException {
        return Files.isDirectory(path)
                ? HostClassIndex.ofClassesDirectory(path)
                : HostClassIndex.ofSources(List.of(HostClassIndex.IndexSource.shim(path)));
    }

    private static Map<String, List<String>> options(String[] args) {
        Map<String, List<String>> options = new LinkedHashMap<>();
        String key = null;
        for (String argument : args) {
            if (argument.startsWith("--")) {
                key = argument.substring(2);
                options.computeIfAbsent(key, ignored -> new ArrayList<>());
            } else {
                if (key == null) {
                    throw new IllegalArgumentException("参数 " + argument + " 前面没有 --键");
                }
                options.get(key).add(argument);
            }
        }
        return options;
    }

    private static String first(Map<String, List<String>> options, String key) {
        String value = firstOrNull(options, key);
        if (value == null) {
            throw new IllegalArgumentException("--" + key + " 必须给");
        }
        return value;
    }

    private static String firstOrNull(Map<String, List<String>> options, String key) {
        List<String> values = options.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }
}
