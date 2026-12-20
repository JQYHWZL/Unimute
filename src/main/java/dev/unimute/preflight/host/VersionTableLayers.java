package dev.unimute.preflight.host;

import dev.unimute.paths.RepositoryRoot;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * 版本表的叠层读取：`shared → 分区`，固定顺序，**每次读取都打一行自证**。
 *
 * <p>表按「版本分区 × 分类线」展开：`libs/version-tables/<分区>/{maps,at,patch,identity,shim}/`。
 * 共用部分放 `shared/`，分区目录里只放差异；读取时先 `shared` 再分区，后者覆盖前者同名前缀的那份。
 *
 * <p>为什么要自证行：叠层一旦不说话，读数就分不清「这一版没有这张表」与「这一版用了 shared 的那张」——
 * 两者在报表上长得一样，而修法完全相反（前者要补分区差异，后者本来就是共用）。
 * 自证行必须同时给出**用了哪几层**与**缺哪几层**，缺一层不许当成「没有这张表」。
 *
 * <p>自证行格式（一行，可 grep）：
 * {@code TABLE_LAYERS version=1.21.1 category=maps used=shared/maps,1.21.1/maps missing=}
 */
public final class VersionTableLayers {

    /** 分类线：顺序固定，别处引用同一组常量，避免「有人只加了一半」。 */
    public static final List<String> CATEGORIES = List.of("maps", "at", "patch", "identity", "shim");

    /** 仓库根里那份「版本分区表」的位置；根本身由 {@code RepositoryRoot} 三档去找，不在这里另写一份。 */
    private static final String REPO_MARKER = "contracts/clauses.json";

    /**
     * 版本表的根：{@code -D}{@link MappingTables#REPO_ROOT_PROPERTY} 优先，其次按仓库标记向上找。
     *
     * <p>与 {@link MappingLibrary} 同源的理由见那边：同一份夹具里两处各认一个根，就会出现「主清单在临时目录、
     * 叠层在真实仓库」的混读。
     */
    private static Path root() {
        String configured = System.getProperty(MappingTables.REPO_ROOT_PROPERTY);
        Path base = configured != null && !configured.isBlank()
                ? Path.of(configured)
                : RepositoryRoot.find(REPO_MARKER)
                        .map(RepositoryRoot.Found::root)
                        .orElseGet(() -> Path.of(""));
        return base.resolve("libs/version-tables");
    }
    private static final String SHARED = "shared";

    /**
     * 旧层：1.20.1 的表目前仍住在 `libs/maps`（那一层有冻结不变量：顶层只允许一张
     * `official-mojmap-intermediary-*.tiny`，由 `OfficialMojmapIntermediaryTableTest` 守着）。
     * 在冻结批允许改那条用例之前，这些表**不许搬**——搬了就违反判据 1 之外的冻结约束，
     * 而不搬又不能让读取断档，所以把 `libs/maps` 作为**最低优先层的旧层**接进来：
     * 叠层顺序变成 `shared → 分区 → 旧层`，旧层只在上面两层都没有时才被读到（并写进自证行）。
     */
    private static Path legacy() {
        return RepositoryRoot.find(REPO_MARKER)
                .map(RepositoryRoot.Found::root)
                .orElseGet(() -> Path.of(""))
                .resolve("libs/maps");
    }

    /** 一次解析的结果：选中的文件、实际读到的层、缺的层。 */
    public record Resolved(Path file, List<String> usedLayers, List<String> missingLayers) {

        /** 自证行：`version` 是版本键，`category` 是分类线。 */
        public String selfProof(String versionKey, String category) {
            return "TABLE_LAYERS version=" + versionKey + " category=" + category
                    + " used=" + String.join(",", usedLayers)
                    + " missing=" + String.join(",", missingLayers);
        }

        /** 这次读到的文件是不是来自旧层（`libs/maps`）：是的话读数要带一句「还没搬」。 */
        public boolean fromLegacy() {
            return usedLayers.stream().anyMatch(layer -> layer.equals("libs/maps"));
        }
    }

    private VersionTableLayers() {}

    /** 分区键的合法性：只有这四个，别处不许自定义（自定义分区会让「哪些表是共用」无从判断）。 */
    public static void requireKnownPartition(String partition) {
        if (!List.of("shared", "lt-1.20.1", "1.20.1", "1.21.1", "1.26.1").contains(partition)) {
            throw new IllegalArgumentException("未知版本分区「" + partition + "」：只认 shared / lt-1.20.1（即 <1.20.1）/ 1.20.1 / 1.21.1 / 1.26.1");
        }
    }

    /**
     * 给定**版本键**（不要求是已登记的分区）的叠层目录：先 `shared/<分类>`，再 `<版本>/<分类>`（目录存在才接）。
     *
     * <p>给「按版本目录读表」的消费方用（{@code MappingLibrary} 的版本目录清单、AT 锚表）：它们的键来自
     * 制品/清单的版本串（{@code 1.13}、{@code 26.3-snapshot-2}），不一定是分区目录。叠层顺序与
     * {@link #layerDirectories} 一致，`maps` 这一线**不**在这一档接旧层 `libs/maps`——旧层由主清单那条
     * 路径负责，混进来会让「用的是哪张表」出现两个答案。
     */
    public static List<Path> versionLayerDirectories(String versionKey, String category) {
        return versionLayerDirectories(root(), versionKey, category);
    }

    /** 同上，但从给定根出发（{@code MappingLibrary} 的版本目录读取要用 {@code -Dunimute.repoRoot} 那个根）。 */
    public static List<Path> versionLayerDirectories(Path root, String versionKey, String category) {
        if (!CATEGORIES.contains(category)) {
            throw new IllegalArgumentException("未知分类线「" + category + "」：只认 " + CATEGORIES);
        }
        List<Path> directories = new ArrayList<>();
        directories.add(root.resolve(SHARED).resolve(category));
        if (versionKey != null && !versionKey.isBlank() && Files.isDirectory(root.resolve(versionKey))) {
            directories.add(root.resolve(versionKey).resolve(category));
        }
        return List.copyOf(directories);
    }

    /** 叠层目录（存在与否都返回，顺序 fixed）：先 `shared/<分类>`，再 `<分区>/<分类>`。 */
    public static List<Path> layerDirectories(String partition, String category) {
        requireKnownPartition(partition);
        if (!CATEGORIES.contains(category)) {
            throw new IllegalArgumentException("未知分类线「" + category + "」：只认 " + CATEGORIES);
        }
        // 第三条只有映射那一线接旧层：`libs/maps` 里装的全是映射表，别的分类线它没有对应目录。
        if ("maps".equals(category)) {
            return List.of(root().resolve(SHARED).resolve(category), root().resolve(partition).resolve(category), legacy());
        }
        return List.of(root().resolve(SHARED).resolve(category), root().resolve(partition).resolve(category));
    }

    /**
     * 按叠层取一张表：`shared` 先、分区覆盖；**同一层里同前缀多份不猜**（列出来拒绝）。
     *
     * <p>返回空 = 两层都没有这个前缀的表；调用方据此记「这一版没有这张表」，并**必须**把
     * {@link Resolved#selfProof} 那行打出来（有值时也一样），否则读的人分不清缺层与共用。
     */
    public static Optional<Resolved> resolve(String partition, String category, String prefix) throws IOException {
        List<String> used = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        java.util.Optional<Path> chosen = java.util.Optional.empty();
        for (Path directory : layerDirectories(partition, category)) {
            String layer = directory.equals(legacy())
                    ? "libs/maps"
                    : root().relativize(directory).toString().replace(java.io.File.separatorChar, '/');
            List<Path> hits = listByPrefix(directory, prefix);
            if (hits.isEmpty()) {
                missing.add(layer);
                continue;
            }
            if (hits.size() > 1) {
                throw new IllegalStateException("叠层 " + layer + " 里同前缀 " + prefix + " 命中 " + hits.size() + " 份（"
                        + hits.stream().map(path -> path.getFileName().toString()).toList()
                        + "）：同一层里同名不同字节的表只能靠取舍合并，而取舍会把错误埋进读数");
            }
            used.add(layer);
            chosen = java.util.Optional.of(hits.get(0));
        }
        return chosen.map(path -> new Resolved(path, List.copyOf(used), List.copyOf(missing)));
    }

    /** 这一版**实际存在**的分类线（有目录即可，不代表有表）：用于「哪些线这一版还没做」的读数。 */
    public static List<String> presentCategories(String partition) {
        requireKnownPartition(partition);
        TreeSet<String> present = new TreeSet<>();
        for (String category : CATEGORIES) {
            Path directory = root().resolve(partition).resolve(category);
            if (Files.isDirectory(directory) && hasAnyTable(directory)) {
                present.add(category);
            }
        }
        return List.copyOf(present);
    }

    private static boolean hasAnyTable(Path directory) {
        try (Stream<Path> listing = Files.list(directory)) {
            return listing.anyMatch(path -> path.getFileName().toString().endsWith(".tiny"));
        } catch (IOException unreadable) {
            throw new IllegalStateException("分类线目录读不出来：" + directory, unreadable);
        }
    }

    private static List<Path> listByPrefix(Path directory, String prefix) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> listing = Files.list(directory)) {
            return listing
                    .filter(path -> path.getFileName().toString().startsWith(prefix))
                    .filter(path -> path.getFileName().toString().endsWith(".tiny"))
                    .sorted()
                    .toList();
        }
    }
}
