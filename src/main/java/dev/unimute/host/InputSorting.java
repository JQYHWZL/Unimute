package dev.unimute.host;

import dev.unimute.convert.InputKind;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * {@code mods/} 的防呆分拣：**先判类型，再决定怎么办**，绝不再把「这不是模组」写成「这个模组坏了」。
 *
 * <h2>为什么它必须存在</h2>
 *
 * <p>玩家与整合包作者往 {@code mods/} 里丢东西时不会先问我们。此前的结局是
 * {@code MOD_DEFECT/MOD_METADATA_MISSING}——把「这不是模组」判成「这个模组有缺陷」，主语错了：
 * 模组没坏，它压根不是模组；而这句错话会把玩家引去找模组作者。
 *
 * <p>现在的口径（用户 2026-12-21 定）：
 *
 * <ol>
 *   <li><b>只扫 {@code mods/}</b>。我们不去翻 {@code resourcepacks/}、{@code shaderpacks/}、存档里的
 *       {@code datapacks/}——那些原版自己管，我们插手就是替玩家做决定；</li>
 *   <li><b>认出来不是模组的，搬到它该去的目录</b>，记一行「已搬到 X，本加载器不加载它」，然后继续；
 *       <b>不报错、不当模组缺陷、不声称加载了</b>；</li>
 *   <li><b>光影包只搬运、不加载</b>：它会落到 {@code shaderpacks/}，摘要里明说需要 Iris/OptiFine 这类
 *       光影加载器读取；我们<b>不声称自己加载了光影</b>；</li>
 *   <li><b>玩家管理型的包只登记、不应用</b>：不替玩家改优先级、不替玩家打开开关；</li>
 *   <li><b>认不出形态的（{@link InputKind.Kind#UNKNOWN}）原样留在原地</b>，带
 *       {@code INPUT_KIND_NOT_A_MOD} 记一行：我们没认出来，不是它坏了；</li>
 *   <li><b>恶意/畸形输入（路径穿越、解压炸弹、嵌套过深）显式拒绝并给码</b>，不让它进任何目录。</li>
 * </ol>
 *
 * <h2>搬文件这件事是「不删」的</h2>
 *
 * <p>目标目录已有同名文件时，新来的加 {@code -2}、{@code -3} 后缀，<b>永不覆盖</b>：玩家的资源包与我们
 * 搬来的重名，是两件事，不该互相吞掉。
 */
public final class InputSorting {

    /**
     * 记一条拒绝：本档唯一的失败汇。码一律引用常量（裸串在报表聚合里会被算成「未登记码」）。
     *
     * <p>拒绝行与事实行一起进启动摘要：这一档没有「静默少做」的形态——要么搬了（事实行）、
     * 要么没搬且有码（拒绝行）。
     */
    private static void reportDefect(List<String> refusals, String code, String detail) {
        refusals.add(code + " " + detail);
    }

    /** 一次分拣的结果：留下的模组、逐条事实行、逐条拒绝。 */
    public record Sorted(List<Path> modJars, List<String> lines, List<String> refusals) {
        public Sorted {
            modJars = List.copyOf(modJars);
            lines = List.copyOf(lines);
            refusals = List.copyOf(refusals);
        }
    }

    /**
     * 限额：四条都是「超出即拒绝并给码」，不给静默兜底。
     *
     * <p>为什么做成参数而不是常量：用例要把每一条限额单独压到能触发的量级（否则测解压炸弹要先造几百 MB）。
     * 生产路径只用 {@link #DEFAULT_LIMITS}。
     *
     * @param maxExportBytes        单个导出物允许写出的字节上限
     * @param maxNestedUncompressed 嵌套包<b>声明</b>的解压总量上限（解压炸弹的正面判据）
     * @param maxCompressionRatio   压缩比上限
     * @param maxDepth              递归导出深度上限（顶层算第 1 层）
     */
    public record Limits(long maxExportBytes, long maxNestedUncompressed, int maxCompressionRatio, int maxDepth) {}

    /** 生产用的限额。 */
    public static final Limits DEFAULT_LIMITS = new Limits(256L * 1024 * 1024, 512L * 1024 * 1024, 200, 2);

    /** 归档被限额挡下：带码抛出，让调用点把码原样写进拒绝行，不折成「读不了」。 */
    static final class ArchiveRefused extends IOException {

        private static final long serialVersionUID = 1L;

        private final String code;

        ArchiveRefused(String code, String detail) {
            super(detail);
            this.code = code;
        }
    }

    private InputSorting() {}

    /**
     * 分拣 {@code mods/} 下的一批文件。
     *
     * @param gameDir  实例根（目标目录都相对它）
     * @param candidates {@code mods/} 下找到的文件（按名排序由调用方保证）
     */
    public static Sorted sort(Path gameDir, List<Path> candidates) {
        return sort(gameDir, candidates, DEFAULT_LIMITS);
    }

    /** 指定限额的分拣（用例用；生产用 {@link #DEFAULT_LIMITS}）。 */
    public static Sorted sort(Path gameDir, List<Path> candidates, Limits limits) {
        List<Path> kept = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        List<String> refusals = new ArrayList<>();
        for (Path candidate : candidates) {
            sortOne(gameDir, candidate, limits, kept, lines, refusals);
        }
        return new Sorted(kept, lines, refusals);
    }

    private static void sortOne(Path gameDir, Path candidate, Limits limits,
            List<Path> kept, List<String> lines, List<String> refusals) {
        String artifact = String.valueOf(candidate.getFileName());
        InputKind.Verdict verdict;
        try {
            verdict = InputKind.classify(candidate);
        } catch (IOException | RuntimeException unreadable) {
            // 读不了不等于「不是模组」：留在原地，如实说我们没读到。
            kept.add(candidate);
            reportDefect(refusals, dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code(),
                    "unreadable artifact=" + artifact + " detail="
                    + unreadable.getClass().getSimpleName() + ":" + unreadable.getMessage()
                    + "；原样留在 mods/，本次不装载");
            return;
        }
        switch (verdict.kind()) {
            case MOD -> kept.add(candidate);
            case RESOURCE_PACK, RESOURCE_AND_DATA -> movePack(gameDir, candidate, "resourcepacks",
                    verdict, lines, refusals);
            case DATA_PACK -> movePack(gameDir, candidate, "datapacks", verdict, lines, refusals);
            case SHADER_PACK -> movePack(gameDir, candidate, "shaderpacks", verdict, lines, refusals);
            case COMPOSITE -> exportComposite(gameDir, candidate, limits, verdict, 1, lines, refusals);
            case UNKNOWN -> {
                kept.add(candidate);
                lines.add("input kind=UNKNOWN artifact=" + artifact + " code="
                        + dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code()
                        + " note=" + verdict.evidence() + "；原样留在 mods/，本加载器不装载它");
            }
        }
    }

    /** 把一个包搬进它该去的目录，记一行「已搬到 X，本加载器不加载它」。 */
    private static void movePack(Path gameDir, Path candidate, String directory,
            InputKind.Verdict verdict, List<String> lines, List<String> refusals) {
        String artifact = String.valueOf(candidate.getFileName());
        Path target;
        try {
            Path folder = Files.createDirectories(gameDir.resolve(directory));
            target = uniqueTarget(folder, artifact);
            Files.move(candidate, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failed) {
            reportDefect(refusals, dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code(),
                    "move-failed artifact=" + artifact + " to=" + directory
                    + " detail=" + failed.getClass().getSimpleName() + ":" + failed.getMessage());
            return;
        }
        lines.add("input kind=" + verdict.kind() + " artifact=" + artifact + " code="
                + dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code()
                + " moved=" + directory + "/" + target.getFileName()
                + " note=" + noteFor(verdict.kind()));
    }

    /** 各类包搬过去之后，玩家需要知道的那句话。 */
    private static String noteFor(InputKind.Kind kind) {
        return switch (kind) {
            case RESOURCE_PACK -> "已搬到资源包目录，本加载器不加载它；要生效由玩家在原版资源包界面里选";
            case DATA_PACK -> "已搬到数据包目录，本加载器不自动应用；要生效由玩家放进存档的 datapacks/ 并启用";
            case RESOURCE_AND_DATA -> "已搬到资源包目录（它同时带 data/ 部分），本加载器不加载它；"
                    + "资源侧由玩家在原版资源包界面里选，数据侧放进存档的 datapacks/ 才生效";
            case SHADER_PACK -> "已搬到 shaderpacks/，需要 Iris/OptiFine 这类光影加载器读取；本加载器不加载光影";
            default -> "本加载器不加载它";
        };
    }

    /**
     * 复合包：逐个递归判型 + 逐个导出到它该去的目录。
     *
     * <p>「一个复合包里有几份不同类型的包」是常态，所以这里既不只看第一层，也不只挑一类：
     * 每个嵌套容器各自判型、各自落地、各自一行。
     */
    private static void exportComposite(Path gameDir, Path archive, Limits limits, InputKind.Verdict verdict,
            int depth, List<String> lines, List<String> refusals) {
        String artifact = String.valueOf(archive.getFileName());
        if (depth > limits.maxDepth()) {
            reportDefect(refusals, dev.unimute.failure.CapabilityGapCodes.Code.NESTED_DEPTH_LIMIT_EXCEEDED.code(),
                    "artifact=" + artifact + " depth=" + depth
                    + " limit=" + limits.maxDepth() + " detail=" + verdict.evidence());
            return;
        }
        List<String> nestedNames;
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            nestedNames = zip.stream().filter(entry -> !entry.isDirectory())
                    .map(ZipEntry::getName)
                    .filter(InputKind::isNestedContainer)
                    .sorted(Comparator.naturalOrder())
                    .toList();
            for (String nestedName : nestedNames) {
                exportNested(gameDir, archive, zip, nestedName, limits, lines, refusals);
            }
        } catch (IOException unreadable) {
            reportDefect(refusals, dev.unimute.failure.Refusals.MOD_ARCHIVE_UNREADABLE, "artifact=" + artifact + " detail="
                    + unreadable.getClass().getSimpleName() + ":" + unreadable.getMessage());
            return;
        }
        if (nestedNames.isEmpty()) {
            lines.add("input kind=COMPOSITE artifact=" + artifact + " note=" + verdict.evidence()
                    + "；但本次一个可导出的嵌套包都没读到");
        }
    }

    /** 导出一个嵌套容器：先判型，再按类型搬；路径穿越与解压炸弹在这里被挡下。 */
    private static void exportNested(Path gameDir, Path archive, ZipFile zip, String nestedName, Limits limits,
            List<String> lines, List<String> refusals) {
        String artifact = String.valueOf(archive.getFileName());
        if (escapes(nestedName)) {
            reportDefect(refusals, dev.unimute.failure.Refusals.MOD_ARCHIVE_PATH_TRAVERSAL,
                    "artifact=" + artifact + " entry=" + nestedName
                    + " detail=嵌套条目名带 .. 或绝对路径，拒绝导出（不写任何字节到目标目录之外）");
            return;
        }
        Optional<InputKind.Kind> kind;
        byte[] bytes;
        try {
            ZipEntry entry = zip.getEntry(nestedName);
            bytes = readBounded(zip.getInputStream(entry), entry.getSize(), entry.getCompressedSize(), limits);
            kind = classifyBytes(bytes, limits);
        } catch (ArchiveRefused refused) {
            reportDefect(refusals, refused.code, "artifact=" + artifact + " entry=" + nestedName
                    + " detail=" + refused.getMessage());
            return;
        } catch (IOException | RuntimeException refused) {
            reportDefect(refusals, dev.unimute.failure.Refusals.MOD_ARCHIVE_UNREADABLE,
                    "artifact=" + artifact + " entry=" + nestedName
                    + " detail=" + refused.getClass().getSimpleName() + ":" + refused.getMessage());
            return;
        }
        if (kind.isEmpty() || kind.get() == InputKind.Kind.UNKNOWN || kind.get() == InputKind.Kind.MOD) {
            lines.add("input kind=COMPOSITE artifact=" + artifact + " entry=" + nestedName
                    + " note=" + (kind.isEmpty() ? "读不出内层形态" : "内层是 " + kind.get())
                    + "；未导出（只导出认得的包）");
            return;
        }
        String directory = switch (kind.get()) {
            case RESOURCE_PACK, RESOURCE_AND_DATA -> "resourcepacks";
            case DATA_PACK -> "datapacks";
            case SHADER_PACK -> "shaderpacks";
            // 上面已经挡掉 MOD/UNKNOWN；到这里只可能是包，别的一律不静默跳过。
            default -> throw new IllegalStateException("不是包却被当成包导出: " + kind.get());
        };
        String baseName = baseNameOf(nestedName);
        try {
            Path folder = Files.createDirectories(gameDir.resolve(directory));
            Path target = uniqueTarget(folder, baseName);
            Files.write(target, bytes);
            lines.add("input kind=COMPOSITE artifact=" + artifact + " entry=" + nestedName
                    + " exported=" + directory + "/" + target.getFileName()
                    + " inner=" + kind.get() + " code="
                    + dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code()
                    + " note=" + noteFor(kind.get()));
        } catch (IOException failed) {
            reportDefect(refusals, dev.unimute.failure.CapabilityGapCodes.Code.INPUT_KIND_NOT_A_MOD.code(),
                    "move-failed artifact=" + artifact + " entry=" + nestedName
                    + " to=" + directory + " detail=" + failed.getClass().getSimpleName() + ":" + failed.getMessage());
        }
    }

    /** 只读这么多字节：超出上限按解压炸弹拒绝，压缩比超限同样拒绝（威胁模型第一条）。 */
    private static byte[] readBounded(InputStream raw, long declaredSize, long compressedSize, Limits limits)
            throws IOException {
        if (declaredSize > limits.maxExportBytes()) {
            throw new ArchiveRefused(dev.unimute.failure.Refusals.ARTIFACT_ARCHIVE_LIMIT_EXCEEDED, "声明的解压大小 " + declaredSize + " 超过上限 " + limits.maxExportBytes());
        }
        try (InputStream in = raw) {
            byte[] bytes = in.readNBytes((int) Math.min(limits.maxExportBytes() + 1, Integer.MAX_VALUE));
            if (bytes.length > limits.maxExportBytes()) {
                throw new ArchiveRefused(dev.unimute.failure.Refusals.ARTIFACT_ARCHIVE_LIMIT_EXCEEDED, "实际读到的字节超过上限 " + limits.maxExportBytes() + "（声明 " + declaredSize + "）");
            }
            if (compressedSize > 0 && bytes.length / compressedSize > limits.maxCompressionRatio()) {
                throw new ArchiveRefused(dev.unimute.failure.Refusals.ARTIFACT_COMPRESSION_RATIO_EXCEEDED, "压缩比 " + (bytes.length / compressedSize) + " 超过上限 "
                        + limits.maxCompressionRatio());
            }
            return bytes;
        }
    }

    /** 就着内存里的字节判型（不落地、不解压到临时目录）。 */
    private static Optional<InputKind.Kind> classifyBytes(byte[] bytes, Limits limits) throws IOException {
        try (java.util.zip.ZipInputStream zip =
                new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
            List<String> entries = new ArrayList<>();
            long total = 0;
            byte[] sink = new byte[8192];
            ZipEntry entry = zip.getNextEntry();
            while (entry != null && entries.size() < 4096) {
                entries.add(entry.getName().replace(java.io.File.separatorChar, '/'));
                // 解压炸弹的正面判据：**实读**的字节总数。ZipInputStream 读不到中央目录，
                // entry.getSize() 恒为 -1，靠它判等于没判——这里按实际读到的字节累加。
                int read = zip.read(sink);
                while (read >= 0) {
                    total += read;
                    if (total > limits.maxNestedUncompressed()) {
                        throw new ArchiveRefused(dev.unimute.failure.Refusals.ARTIFACT_ARCHIVE_LIMIT_EXCEEDED,
                                "内层解压出的字节总数 " + total + " 超过上限 " + limits.maxNestedUncompressed());
                    }
                    read = zip.read(sink);
                }
                entry = zip.getNextEntry();
            }
            if (entries.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(InputKind.classify(entries).kind());
        }
    }

    /** 条目名会不会写到目标目录之外（{@code ..} 段、绝对路径、盘符）。 */
    static boolean escapes(String entryName) {
        String normalized = entryName.replace('\\', '/');
        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            return true;
        }
        for (String segment : normalized.split("/")) {
            if ("..".equals(segment)) {
                return true;
            }
        }
        return false;
    }

    /** 嵌套条目的落地文件名：取它的文件名部分，前面拼上外层 jar 的名字以免两份包同名。 */
    static String baseNameOf(String nestedName) {
        String file = nestedName.replace('\\', '/');
        int slash = file.lastIndexOf('/');
        if (slash >= 0) {
            file = file.substring(slash + 1);
        }
        return file.toLowerCase(Locale.ROOT).endsWith(".zip") || file.toLowerCase(Locale.ROOT).endsWith(".jar")
                ? file
                : file + ".zip";
    }

    /** 目标目录里的同名文件：加 {@code -2}/{@code -3} 后缀，永不覆盖玩家已有的东西。 */
    static Path uniqueTarget(Path folder, String fileName) {
        Path target = folder.resolve(fileName);
        int suffix = 2;
        while (Files.exists(target)) {
            int dot = fileName.lastIndexOf('.');
            String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
            String extension = dot > 0 ? fileName.substring(dot) : "";
            target = folder.resolve(stem + "-" + suffix + extension);
            suffix++;
        }
        return target;
    }

    /** 给启动摘要用的逐条行（{@code lines} 与 {@code refusals} 一起）。 */
    public static List<String> summaryLines(Sorted sorted) {
        List<String> all = new ArrayList<>(sorted.lines());
        all.addAll(sorted.refusals());
        return all;
    }

    /** 一份输入是不是普通文件（{@code mods/} 下的目录、符号链接不当输入读）。 */
    public static boolean isCandidate(Path path) {
        return Files.isRegularFile(path) && !Files.isSymbolicLink(path);
    }

    /** 目录不存在就是零份输入，不是错误。 */
    public static List<Path> candidatesIn(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(InputSorting::isCandidate)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .toList();
        }
    }
}
