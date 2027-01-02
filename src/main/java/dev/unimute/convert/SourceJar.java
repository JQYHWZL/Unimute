package dev.unimute.convert;

import dev.unimute.failure.Attribution;
import dev.unimute.failure.FailureClassifier;
import dev.unimute.failure.LoadRefusal;
import dev.unimute.failure.Refusals;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipFile;

/**
 * 只读的模组制品视图：全部条目读入内存（模组制品很小），并提供确定性摘要。
 * 缺失条目一律抛出，不返回 null——避免调用方悄悄降级。
 *
 * <p>制品是不可信输入，因此展开前先做两遍判定，任何一遍不通过都以拒绝记录收尾（CLS-006），
 * 不做“先解压再说”的猜测：
 *
 * <ol>
 *   <li><b>中央目录元数据</b>：条目数、每个条目声明的解压尺寸与压缩尺寸、声明解压总量，全部只看
 *       中央目录；路径卫生也在这里判定。这一步不需要解压任何字节，所以压缩炸弹在展开前就被拦下。</li>
 *   <li><b>按配额流式读</b>：声明值可以撒谎，因此展开时按实际读到的字节数复算单条目与整包配额，
 *       超过配额立即停止，内存占用不会超过单条目上限。</li>
 * </ol>
 *
 * <p>整包不经过 {@code Files.readAllBytes}：摘要按流计算，条目按条目读。
 *
 * <p>配额（条目数 / 单条目 / 整包 / 压缩比）是本加载器的策略上限，不是 JAR 规范要求，因此配额拒绝
 * 一律归 {@code LOADER_DEFECT} 并在 detail 里写明“本加载器限额”；只有路径逃逸这类制品自身的规范违规
 * 才归 {@code MOD_DEFECT}。
 */
public final class SourceJar {

    /**
     * 单条目解压上限 32 MiB。真实语料里最大的单条目 3.88 MiB（create-fabric），素材包留足余量。
     */
    public static final int MAX_ENTRY_UNCOMPRESSED_BYTES = 32 * 1024 * 1024;

    /** 整包解压总量上限 256 MiB。真实语料里最大的整包 52.4 MiB（女仆），一个数量级的余量。 */
    public static final long MAX_ARCHIVE_UNCOMPRESSED_BYTES = 256L * 1024 * 1024;

    /** 中央目录条目数上限 40000。真实语料里最大的 24524 条（Steam n Rails）。 */
    public static final int MAX_ENTRY_COUNT = 40000;

    /** 单条目压缩比上限：解压后字节数 / 压缩后字节数。 */
    public static final long MAX_COMPRESSION_RATIO = 200;

    /**
     * 压缩比只对解压后达到这个体量的条目生效。小条目（图标、单行配置）的压缩比天然可以远超 200，
     * 对它们判压缩比属于误杀；压缩炸弹的杀伤力全部来自“小输入换大输出”的大条目。
     */
    public static final int COMPRESSION_RATIO_FLOOR_BYTES = 8 * 1024 * 1024;

    public static final String CODE_ENTRY_COUNT_EXCEEDED = dev.unimute.failure.Refusals.ARTIFACT_ENTRY_COUNT_EXCEEDED;
    public static final String CODE_ENTRY_TOO_LARGE = dev.unimute.failure.Refusals.ARTIFACT_ENTRY_TOO_LARGE;
    public static final String CODE_ARCHIVE_LIMIT_EXCEEDED = dev.unimute.failure.Refusals.ARTIFACT_ARCHIVE_LIMIT_EXCEEDED;
    public static final String CODE_COMPRESSION_RATIO_EXCEEDED = dev.unimute.failure.Refusals.ARTIFACT_COMPRESSION_RATIO_EXCEEDED;
    public static final String CODE_ENTRY_PATH_ESCAPES = dev.unimute.failure.Refusals.MOD_ARCHIVE_PATH_TRAVERSAL;

    /**
     * 制品读不出来：不是 ZIP 容器，或 ZIP 结构本身损坏（半截包、中央目录不可解析）。
     *
     * <p>这两种情形都不能按「零条目」呈现——零条目会让下游报 {@code MOD_METADATA_MISSING}
     * （「这个模组没写 fabric.mod.json」），那是把「我们没读到」说成「模组没写」的假阳性。
     * 与配额不同：配额超限是我们不收，这里是制品自身不是合法容器，因此归 {@code MOD_DEFECT}。
     *
     * <p><b>这是 {@code Refusals.MOD_ARCHIVE_UNREADABLE} 的别名，不是第二个字面量。</b>
     * 原来这里写的是裸串 {@code "ARTIFACT_UNREADABLE"}，同一个事实于是有两个名字：报表上分成两行，
     * 而其中一行还是「未登记码」。名字保留是为了日志与交接件里的老引用不必改口，值必须只有一个。
     */
    public static final String CODE_ARTIFACT_UNREADABLE = dev.unimute.failure.Refusals.MOD_ARCHIVE_UNREADABLE;

    /** 嵌套 jar 展开深度超限：同样是本加载器的策略上限，归 LOADER_DEFECT。 */
    public static final String CODE_NESTED_TOO_DEEP = dev.unimute.failure.Refusals.ARTIFACT_NESTED_TOO_DEEP;

    /**
     * 内嵌模块的<b>展开</b>层数上限（外层制品算第 0 层，直接子 jar 算第 1 层）。
     *
     * <p>这个数是「我们只做到这么深」的策略边界，不是容器的能力：超过它的层由
     * {@code NestedModules} 带码留痕后跳过，<b>不拒绝整件制品</b>。
     *
     * <p>8 层的依据：真实语料实测最深 3 层（{@code create-fabric-6.0.8.1} 的 jar-in-jar 再套一层，
     * 连内层共 123 个载荷层），放到 8 层是给真制品两个数量级的余量；它挡的是自相似无限嵌套这类
     * 病态输入，不是正常打包。
     */
    public static final int MAX_MODULE_DEPTH = 8;

    /**
     * 嵌套容器的<b>读取</b>层数上限（外层制品本身的条目算第 0 层，直接子 jar 算第 1 层）。
     *
     * <p><b>它必须明显大于 {@link #MAX_MODULE_DEPTH}，否则超深制品在读的那一刻就被整件拒</b>——
     * 我们连「第 9 层超过展开上限」这句话都来不及说，而玩家的感受是「加载器拒了我的模组」。
     * 这个数只挡「读都读不完」的病态输入：真正的兜底是共享的整包字节配额（{@link #MAX_ARCHIVE_UNCOMPRESSED_BYTES}），
     * 自相似的容器每多一层就把同一批字节再记一遍配额，几次之内就会撞上限。
     *
     * <p>两条同源的消费方：{@code host/LoadClassSet} 下钻容器时按这个数停，
     * {@code convert/NestedModules} 按 {@link #MAX_MODULE_DEPTH} 停——两者引用同一族常量，不各自设数。
     */
    public static final int MAX_NESTED_DEPTH = 2 * MAX_MODULE_DEPTH;

    private static final String[] NESTED_JAR_ROOTS = {"META-INF/jars/", "META-INF/jarjar/"};
    private static final String NESTED_SEPARATOR = "!/";

    /**
     * 四条配额的上限值是我们自己的策略，不是 JAR 规范要求：超过它们的是“本加载器不收”，
     * 不是“这个制品坏了”。因此配额拒绝一律归 LOADER_DEFECT（CLS-004），与路径穿越那种制品自身问题区分开。
     */
    private static final String QUOTA_COMPONENT = "artifact-quota-policy";
    private static final String QUOTA_INVARIANT = "制品展开配额（条目数 " + MAX_ENTRY_COUNT + " / 单条目 "
            + MAX_ENTRY_UNCOMPRESSED_BYTES + " 字节 / 整包 " + MAX_ARCHIVE_UNCOMPRESSED_BYTES + " 字节 / 压缩比 "
            + MAX_COMPRESSION_RATIO + " 且仅对解压后 ≥ " + COMPRESSION_RATIO_FLOOR_BYTES
            + " 字节的条目）是本加载器的策略上限；JAR 规范不设这些上限，超限只说明本加载器限额不允许它";

    private static final byte[] ZIP_LOCAL_FILE_HEADER = {0x50, 0x4B, 0x03, 0x04};
    private static final byte[] ZIP_EMPTY_ARCHIVE_HEADER = {0x50, 0x4B, 0x05, 0x06};

    private static final String ARTIFACT_SPEC = "JAR (ZIP) 容器规范";
    private static final String REFUSAL_CLAUSE = "CLS-006";
    private static final int READ_CHUNK = 64 * 1024;

    private final String fileName;
    private final long sizeBytes;
    private final String sha256;
    private final String sha1;
    private final Map<String, byte[]> entries;

    /**
     * 条目表只放**叶子条目**（以及目录外的普通文件）；嵌套容器本体不再把原始 jar 字节再放一份，
     * 只留 {@link #containers} 的身份。嵌套容器名需要重读原始字节时（{@link #requireEntry(String)}
     * 命中容器名）按需从原制品路径重新读那一条，不常驻 28 MiB 的副本。
     */
    private final Path sourcePath;

    /** 视图的条目名前缀：根视图为空串，嵌套视图为 {@code 外层!/内层!/}。 */
    private final String base;

    /** 所有嵌套容器的身份（按制品内完整路径），各视图共享。 */
    private final Map<String, ContainerIdentity> containers;

    private SourceJar(
            String fileName,
            long sizeBytes,
            String sha256,
            String sha1,
            Map<String, byte[]> entries,
            Path sourcePath,
            String base,
            Map<String, ContainerIdentity> containers) {
        this.fileName = fileName;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.sha1 = sha1;
        this.entries = entries;
        this.sourcePath = sourcePath;
        this.base = base;
        this.containers = containers;
    }

    /** 读取结果：要么是制品视图，要么是一条结构化拒绝记录。 */
    public sealed interface Outcome {
        record Opened(SourceJar jar) implements Outcome {}

        record Refused(LoadRefusal refusal) implements Outcome {}
    }

    /** 配额或路径卫生判定失败时的异常形态，供只接受 {@link SourceJar} 的既有调用方使用。 */
    public static final class ArtifactRefusal extends IOException {

        private static final long serialVersionUID = 1L;

        private final transient LoadRefusal refusal;

        ArtifactRefusal(LoadRefusal refusal) {
            super(refusal.toString());
            this.refusal = refusal;
        }

        public LoadRefusal refusal() {
            return refusal;
        }
    }

    /**
     * 按配额与路径卫生读取制品：拒绝时不抛异常，返回携带拒绝码的记录。
     *
     * <p>两种「读不出来」都走结构化拒绝而不是异常或空条目：
     * <ul>
     *   <li>头部不是 ZIP 容器 → {@link #CODE_ARTIFACT_UNREADABLE}；
     *   <li>ZIP 结构损坏（半截包、中央目录或条目不可解析）→ 同样 {@link #CODE_ARTIFACT_UNREADABLE}。
     * </ul>
     * 制品不存在、无权限这类环境问题仍然抛 {@link IOException}：那是环境故障，不该记成制品缺陷。
     *
     * @throws IOException 制品不存在或无法读取（环境故障）
     */
    public static Outcome read(Path jarPath) throws IOException {
        String fileName = jarPath.getFileName().toString();
        long sizeBytes = Files.size(jarPath);
        FileTime modified = Files.getLastModifiedTime(jarPath);
        // 分段计时的读取量：一件制品算一个文件、按它的体积计字节（解压后的类字节在别处另计）。
        dev.unimute.host.timings.PhaseTimings.noteIo(1, sizeBytes);
        Optional<SourceJar> live = liveSnapshot(jarPath, sizeBytes, modified);
        if (live.isPresent()) {
            return new Outcome.Opened(live.get());
        }
        if (!isZipContainer(jarPath)) {
            return new Outcome.Refused(refuseUnreadable(
                    fileName,
                    "制品头部不是 ZIP 容器（本地文件头 50 4B 03 04 与空包头 50 4B 05 06 均不匹配），没有任何条目可展开"));
        }
        try {
            Outcome outcome = readZip(jarPath, fileName, sizeBytes);
            if (outcome instanceof Outcome.Opened opened) {
                rememberSnapshot(jarPath, sizeBytes, modified, opened.jar());
            }
            return outcome;
        } catch (ZipException e) {
            return new Outcome.Refused(refuseUnreadable(
                    fileName,
                    "ZIP 结构损坏，中央目录或条目不可解析（" + e.getMessage() + "）：半截 / 截断的制品不按零条目处理"));
        }
    }

    /**
     * 同进程内同一份制品（路径 + 体积 + 修改时间都一致、且上一份快照仍然被调用方持有）直接复用同一份
     * {@link SourceJar} 快照：展开一次约 68 MiB 的叶子条目不该在「转换 → 嵌套展开 → 资源加载」里各展开一遍。
     * 缓存只持弱引用（不延长快照寿命），并只在快照仍存活时命中；文件变化（大小或 mtime 不同）即不命中。
     */
    private static final int SNAPSHOT_CACHE_LIMIT = 8;
    private static final java.util.ArrayDeque<Snapshot> SNAPSHOTS = new java.util.ArrayDeque<>();
    private static final Object SNAPSHOT_LOCK = new Object();

    private record Snapshot(Path key, long sizeBytes, FileTime modified, java.lang.ref.WeakReference<SourceJar> jar) {}

    private static Optional<SourceJar> liveSnapshot(Path jarPath, long sizeBytes, FileTime modified) {
        Path key = snapshotKey(jarPath);
        SourceJar found = null;
        synchronized (SNAPSHOT_LOCK) {
            java.util.Iterator<Snapshot> iterator = SNAPSHOTS.iterator();
            while (iterator.hasNext()) {
                Snapshot entry = iterator.next();
                SourceJar candidate = entry.jar().get();
                if (candidate == null) {
                    iterator.remove();
                } else if (entry.key().equals(key)
                        && entry.sizeBytes() == sizeBytes
                        && entry.modified().equals(modified)) {
                    found = candidate;
                    break;
                }
            }
        }
        return Optional.ofNullable(found);
    }

    private static void rememberSnapshot(Path jarPath, long sizeBytes, FileTime modified, SourceJar jar) {
        Snapshot snapshot = new Snapshot(
                snapshotKey(jarPath), sizeBytes, modified, new java.lang.ref.WeakReference<>(jar));
        synchronized (SNAPSHOT_LOCK) {
            SNAPSHOTS.removeIf(entry -> entry.key().equals(snapshot.key()));
            SNAPSHOTS.addFirst(snapshot);
            while (SNAPSHOTS.size() > SNAPSHOT_CACHE_LIMIT) {
                SNAPSHOTS.removeLast();
            }
        }
    }

    private static Path snapshotKey(Path jarPath) {
        return jarPath.toAbsolutePath().normalize();
    }

    private static Outcome readZip(Path jarPath, String fileName, long sizeBytes) throws IOException {
        try (ZipFile zip = new ZipFile(jarPath.toFile(), StandardCharsets.UTF_8)) {
            List<ZipEntry> stored = new ArrayList<>();
            Enumeration<? extends ZipEntry> enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                stored.add(enumeration.nextElement());
            }
            Optional<LoadRefusal> budget = metadataRefusal(fileName, stored);
            if (budget.isPresent()) {
                return new Outcome.Refused(budget.get());
            }
            Digests digests = digestsOfFile(jarPath);
            String sha256 = digests.sha256();
            Map<String, byte[]> contents = new LinkedHashMap<>();
            OpenBudget open = new OpenBudget();
            Optional<LoadRefusal> refusal = unpackEntries(fileName, zip, "", stored, contents, open);
            if (refusal.isPresent()) {
                return new Outcome.Refused(refusal.get());
            }
            return new Outcome.Opened(
                    new SourceJar(fileName, sizeBytes, sha256, digests.sha1(), contents, snapshotKey(jarPath), "", open.containers));
        }
    }

    /** 展开过程中的共享预算：嵌套层与外层用同一份，嵌套 jar 的内容一样计进条目数与总字节数。 */
    private static final class OpenBudget {
        private long readTotal;
        private int entryCount;

        /** 整个展开过程复用同一块读缓冲（各层读流不并发），避免每个条目各分配 64 KiB。 */
        private final byte[] chunk = new byte[READ_CHUNK];

        /**
         * 嵌套容器的身份（解压后字节数 + 摘要）。容器本身不留在 contents 里：它的内容已经被展开成
         * 独立条目，再留一份既把同一批字节记两次配额，也白占一倍内存。
         */
        private final Map<String, ContainerIdentity> containers = new LinkedHashMap<>();
    }

    /** 嵌套容器的身份：视图要用它报 sizeBytes / sha256。 */
    private record ContainerIdentity(long sizeBytes, String sha256, String sha1) {}

    /** 展开一层容器的条目；遇到嵌套 jar 时递归展开，预算与路径前缀一起带下去。 */
    private static Optional<LoadRefusal> unpackEntries(
            String fileName,
            ZipFile zip,
            String prefix,
            List<ZipEntry> stored,
            Map<String, byte[]> contents,
            OpenBudget open)
            throws IOException {
        for (ZipEntry entry : stored) {
            if (entry.isDirectory()) {
                continue;
            }
            EntryBuffer buffer = new EntryBuffer(entry.getSize());
            long entryBytes = 0;
            try (InputStream in = zip.getInputStream(entry)) {
                int count = in.read(open.chunk);
                while (count != -1) {
                    entryBytes += count;
                    if (entryBytes > MAX_ENTRY_UNCOMPRESSED_BYTES) {
                        return Optional.of(refuseQuota(
                                fileName,
                                CODE_ENTRY_TOO_LARGE,
                                prefix + entry.getName(),
                                "条目 " + prefix + entry.getName() + " 实际解压已超过 " + entryBytes
                                        + " 字节，超过本加载器限额 " + MAX_ENTRY_UNCOMPRESSED_BYTES
                                        + " 字节，中央目录声明值不可信"));
                    }
                    if (open.readTotal + entryBytes > MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                        return Optional.of(refuseQuota(
                                fileName,
                                CODE_ARCHIVE_LIMIT_EXCEEDED,
                                prefix + entry.getName(),
                                "解压到这里已累计 " + (open.readTotal + entryBytes) + " 字节，超过本加载器限额 "
                                        + MAX_ARCHIVE_UNCOMPRESSED_BYTES + " 字节，拒绝继续展开"));
                    }
                    buffer.write(open.chunk, 0, count);
                    count = in.read(open.chunk);
                }
            }
            byte[] content = buffer.toByteArray();
            open.entryCount++;
            if (open.entryCount > MAX_ENTRY_COUNT) {
                return Optional.of(refuseQuota(
                        fileName,
                        CODE_ENTRY_COUNT_EXCEEDED,
                        prefix + entry.getName(),
                        "展开到 " + prefix + entry.getName() + " 时中央目录条目数已超过本加载器限额 " + MAX_ENTRY_COUNT
                                + "，拒绝继续展开"));
            }
            if (isNestedJar(entry.getName())) {
                // 原始嵌套 jar 字节只在本层展开期间临时持有：它的内容已经展开成带前缀的叶子条目，
                // 再放进 entries 会白占一份内存（create-fabric 约 28 MiB）且让同一条目名同时代表两种东西。
                // has/entryNames/nestedJars/sub 仍认得容器名（见 containers），requireEntry 命中容器名时按需重读。
                open.containers.put(prefix + entry.getName(), new ContainerIdentity(content.length, sha256Of(content), sha1Of(content)));
                Optional<LoadRefusal> nested =
                        unpackNestedJar(fileName, prefix + entry.getName(), content, contents, open, 1);
                if (nested.isPresent()) {
                    return nested;
                }
            } else {
                contents.put(prefix + entry.getName(), content);
                open.readTotal += entryBytes;
            }
        }
        return Optional.empty();
    }

    /**
     * 展开一个嵌套 jar。与外层同一套配额：条目数、单条目字节、总字节都记在同一条预算上，
     * 因此「外层小、内层大」的压缩炸弹同样在超限处被拦下。
     */
    private static Optional<LoadRefusal> unpackNestedJar(
            String fileName,
            String nestedPath,
            byte[] bytes,
            Map<String, byte[]> contents,
            OpenBudget open,
            int depth) {
        String prefix = nestedPath + NESTED_SEPARATOR;
        int entriesSeen = 0;
        if (!looksLikeZip(bytes)) {
            return Optional.of(refuseUnreadable(
                    fileName,
                    "嵌套 jar " + nestedPath + " 的头部不是 ZIP 容器（本地文件头 50 4B 03 04 与空包头 50 4B 05 06 均不匹配），"
                            + "没有任何条目可展开"));
        }
        try (ZipInputStream nested = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = nested.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (escapesArtifactRoot(name)) {
                    return Optional.of(refuse(
                            fileName,
                            CODE_ENTRY_PATH_ESCAPES,
                            prefix + name,
                            "嵌套 jar 的条目 " + prefix + name
                                    + " 可以逃出制品根目录（../、绝对路径、盘符或反斜杠），拒绝展开"));
                }
                EntryBuffer buffer = new EntryBuffer(entry.getSize());
                long entryBytes = 0;
                byte[] chunk = open.chunk;
                int count = nested.read(chunk);
                while (count != -1) {
                    entryBytes += count;
                    if (entryBytes > MAX_ENTRY_UNCOMPRESSED_BYTES) {
                        return Optional.of(refuseQuota(
                                fileName,
                                CODE_ENTRY_TOO_LARGE,
                                prefix + name,
                                "嵌套条目 " + prefix + name + " 实际解压已超过 " + entryBytes
                                        + " 字节，超过本加载器限额 " + MAX_ENTRY_UNCOMPRESSED_BYTES + " 字节"));
                    }
                    if (open.readTotal + entryBytes > MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                        return Optional.of(refuseQuota(
                                fileName,
                                CODE_ARCHIVE_LIMIT_EXCEEDED,
                                prefix + name,
                                "含嵌套 jar 在内已累计解压 " + (open.readTotal + entryBytes)
                                        + " 字节，超过本加载器限额 " + MAX_ARCHIVE_UNCOMPRESSED_BYTES
                                        + " 字节，拒绝继续展开"));
                    }
                    buffer.write(chunk, 0, count);
                    count = nested.read(chunk);
                }
                byte[] content = buffer.toByteArray();
                entriesSeen++;
                if (entriesSeen > MAX_ENTRY_COUNT) {
                    return Optional.of(refuseQuota(
                            fileName,
                            CODE_ENTRY_COUNT_EXCEEDED,
                            prefix + name,
                            "嵌套容器 " + nestedPath + " 的中央目录条目数已超过本加载器限额 " + MAX_ENTRY_COUNT
                                    + "，拒绝继续展开"));
                }
                if (isNestedJar(name)) {
                    if (depth + 1 > MAX_NESTED_DEPTH) {
                        return Optional.of(refuseQuota(
                                fileName,
                                CODE_NESTED_TOO_DEEP,
                                prefix + name,
                                "嵌套 jar 已展开到第 " + (depth + 1) + " 层，超过本加载器限额 " + MAX_NESTED_DEPTH + " 层"));
                    }
                    open.containers.put(prefix + name, new ContainerIdentity(content.length, sha256Of(content), sha1Of(content)));
                    Optional<LoadRefusal> deeper =
                            unpackNestedJar(fileName, prefix + name, content, contents, open, depth + 1);
                    if (deeper.isPresent()) {
                        return deeper;
                    }
                } else {
                    contents.put(prefix + name, content);
                    open.readTotal += entryBytes;
                }
            }
        } catch (ZipException e) {
            return Optional.of(refuseUnreadable(
                    fileName, "嵌套 jar " + nestedPath + " 结构损坏，不是可解析的 ZIP（" + e.getMessage() + "）"));
        } catch (IOException e) {
            return Optional.of(refuseUnreadable(fileName, "嵌套 jar " + nestedPath + " 无法读取（" + e.getMessage() + "）"));
        }
        return Optional.empty();
    }

    /**
     * 单条目解压缓冲：中央目录给了声明体积时按声明值一次分配（正常条目零拷贝、零扩容），
     * 只有声明缺失或撒谎时才几何扩容并在收尾裁到实际长度——替代 `new ByteArrayOutputStream()`
     * 的 32 字节起步 + 反复扩容 + `toByteArray()` 必拷贝（后两者对每个条目都多占一份瞬时峰值）。
     */
    private static final class EntryBuffer {
        private byte[] data;
        private int length;

        EntryBuffer(long declaredBytes) {
            int initial = declaredBytes > 0 && declaredBytes <= MAX_ENTRY_UNCOMPRESSED_BYTES
                    ? (int) declaredBytes
                    : 0;
            this.data = new byte[initial];
        }

        void write(byte[] source, int offset, int count) {
            int needed = length + count;
            if (needed > data.length) {
                int grown = Math.max(needed, data.length == 0 ? count : data.length * 2);
                if (grown > MAX_ENTRY_UNCOMPRESSED_BYTES) {
                    grown = MAX_ENTRY_UNCOMPRESSED_BYTES;
                }
                if (grown < needed) {
                    grown = needed;
                }
                data = Arrays.copyOf(data, grown);
            }
            System.arraycopy(source, offset, data, length, count);
            length = needed;
        }

        byte[] toByteArray() {
            return length == data.length ? data : Arrays.copyOf(data, length);
        }
    }

    /** ZIP 魔数判定：与 {@link #isZipContainer(Path)} 同一套头，作用于内存里的字节。 */
    private static boolean looksLikeZip(byte[] bytes) {
        if (bytes.length < ZIP_LOCAL_FILE_HEADER.length) {
            return false;
        }
        boolean localHeader = true;
        for (int index = 0; index < ZIP_LOCAL_FILE_HEADER.length; index++) {
            if (bytes[index] != ZIP_LOCAL_FILE_HEADER[index]) {
                localHeader = false;
                break;
            }
        }
        if (localHeader) {
            return true;
        }
        if (bytes.length < ZIP_EMPTY_ARCHIVE_HEADER.length) {
            return false;
        }
        for (int index = 0; index < ZIP_EMPTY_ARCHIVE_HEADER.length; index++) {
            if (bytes[index] != ZIP_EMPTY_ARCHIVE_HEADER[index]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isNestedJar(String name) {
        if (!name.endsWith(".jar")) {
            return false;
        }
        for (String root : NESTED_JAR_ROOTS) {
            if (name.startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 既有调用方的入口：与 {@link #read(Path)} 判定完全一致，拒绝时抛出携带拒绝记录的异常。
     */
    public static SourceJar open(Path jarPath) throws IOException {
        Outcome outcome = read(jarPath);
        if (outcome instanceof Outcome.Opened opened) {
            return opened.jar();
        }
        if (outcome instanceof Outcome.Refused refused) {
            throw new ArtifactRefusal(refused.refusal());
        }
        throw new IllegalStateException("制品读取只能返回 Opened 或 Refused，实际 " + outcome);
    }

    /** 只看中央目录的判定：条目数、路径卫生、声明尺寸、声明压缩比、声明解压总量。 */
    private static Optional<LoadRefusal> metadataRefusal(String fileName, List<ZipEntry> stored) {
        if (stored.size() > MAX_ENTRY_COUNT) {
            return Optional.of(refuseQuota(
                    fileName,
                    CODE_ENTRY_COUNT_EXCEEDED,
                    "中央目录条目数 " + stored.size(),
                    "中央目录条目数 " + stored.size() + " 超过本加载器限额 " + MAX_ENTRY_COUNT + "，拒绝按整包展开"));
        }
        long declaredTotal = 0;
        for (ZipEntry entry : stored) {
            if (escapesArtifactRoot(entry.getName())) {
                return Optional.of(refuse(
                        fileName,
                        CODE_ENTRY_PATH_ESCAPES,
                        entry.getName(),
                        "条目路径 " + entry.getName() + " 可以逃出制品根目录（../、绝对路径、盘符或反斜杠），拒绝展开"));
            }
            if (entry.isDirectory()) {
                continue;
            }
            long declared = entry.getSize();
            if (declared > MAX_ENTRY_UNCOMPRESSED_BYTES) {
                return Optional.of(refuseQuota(
                        fileName,
                        CODE_ENTRY_TOO_LARGE,
                        entry.getName(),
                        "条目 " + entry.getName() + " 声明解压后 " + declared + " 字节，超过本加载器限额 "
                                + MAX_ENTRY_UNCOMPRESSED_BYTES + " 字节"));
            }
            if (compressionRatioExceeded(declared, entry.getCompressedSize())) {
                return Optional.of(refuseQuota(
                        fileName,
                        CODE_COMPRESSION_RATIO_EXCEEDED,
                        entry.getName(),
                        "条目 " + entry.getName() + " 解压 " + declared + " 字节只占压缩后 " + entry.getCompressedSize()
                                + " 字节，超过本加载器限额（压缩比 " + MAX_COMPRESSION_RATIO + "，对解压后 ≥ "
                                + COMPRESSION_RATIO_FLOOR_BYTES + " 字节的条目生效）"));
            }
            if (declared > 0) {
                declaredTotal += declared;
            }
            if (declaredTotal > MAX_ARCHIVE_UNCOMPRESSED_BYTES) {
                return Optional.of(refuseQuota(
                        fileName,
                        CODE_ARCHIVE_LIMIT_EXCEEDED,
                        "中央目录声明解压总量",
                        "中央目录声明解压总量已累计 " + declaredTotal + " 字节，超过本加载器限额 "
                                + MAX_ARCHIVE_UNCOMPRESSED_BYTES + " 字节"));
            }
        }
        return Optional.empty();
    }

    /**
     * 内容是否 ZIP 容器。只读四个字节的本地文件头：{@link #ZIP_LOCAL_FILE_HEADER} 与
     * {@link #ZIP_EMPTY_ARCHIVE_HEADER} 之外的一律判「不是容器」，由 {@link #read(Path)} 以
     * {@link #CODE_ARTIFACT_UNREADABLE} 结构化拒绝，不再按零条目呈现。
     */
    private static boolean isZipContainer(Path jarPath) throws IOException {
        byte[] header = new byte[ZIP_LOCAL_FILE_HEADER.length];
        try (InputStream in = Files.newInputStream(jarPath)) {
            if (in.readNBytes(header, 0, header.length) < header.length) {
                return false;
            }
        }
        return Arrays.equals(header, ZIP_LOCAL_FILE_HEADER) || Arrays.equals(header, ZIP_EMPTY_ARCHIVE_HEADER);
    }

    /** 条目名指向制品之外：绝对路径、盘符、反斜杠或 {@code ..} 段。 */
    private static boolean escapesArtifactRoot(String name) {
        if (name.isEmpty()) {
            return false;
        }
        if (name.startsWith("/") || name.indexOf('\\') >= 0) {
            return true;
        }
        if (name.length() >= 2 && Character.isLetter(name.charAt(0)) && name.charAt(1) == ':') {
            return true;
        }
        for (String segment : name.split("/", -1)) {
            if (segment.equals("..")) {
                return true;
            }
        }
        return false;
    }

    private static boolean compressionRatioExceeded(long uncompressed, long compressed) {
        if (uncompressed < COMPRESSION_RATIO_FLOOR_BYTES) {
            return false;
        }
        if (compressed <= 0) {
            return true;
        }
        return uncompressed > MAX_COMPRESSION_RATIO * compressed;
    }

    /**
     * 制品自身不是可解析的容器：证据指向制品，归 MOD_DEFECT，归因严格性同路径逃逸。
     * detail 里不出现「本加载器限额」，因为这不是我们的策略上限问题。
     */
    private static LoadRefusal refuseUnreadable(String fileName, String detail) {
        return refuse(fileName, CODE_ARTIFACT_UNREADABLE, fileName, detail);
    }

    /** 制品自身的问题（路径逃逸）：定位到制品内部，归 MOD_DEFECT。 */
    private static LoadRefusal refuse(String fileName, String code, String location, String detail) {
        return Refusals.refuse(new FailureClassifier.Draft(
                code,
                fileName,
                REFUSAL_CLAUSE,
                detail,
                new Attribution.SingleModArtifact(fileName, ARTIFACT_SPEC, List.of(location))));
    }

    /**
     * 配额超限：上限值是我们定的，制品本身没有违反 JAR 规范，因此归 LOADER_DEFECT，
     * 与“这个制品坏了”分开记；detail 里明写“本加载器限额”，审计者不必回读常量。
     */
    private static LoadRefusal refuseQuota(String fileName, String code, String location, String detail) {
        return Refusals.refuse(new FailureClassifier.Draft(
                code,
                fileName,
                REFUSAL_CLAUSE,
                detail + "（本加载器限额，不是 JAR 规范要求）",
                new Attribution.LoaderInternal(QUOTA_COMPONENT, QUOTA_INVARIANT, true)));
    }

    /** 嵌套容器的摘要：它的字节已经在内存里（外层展开时读入过），直接算。 */
    private static String sha256Of(byte[] bytes) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("运行环境缺少 SHA-256 实现", e);
        }
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    /** 嵌套容器的 SHA-1：与外层同一份字节，只是另一种摘要。 */
    private static String sha1Of(byte[] bytes) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("运行环境缺少 SHA-1 实现", e);
        }
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    /** 一份字节的两种摘要。 */
    private record Digests(String sha256, String sha1) {}

    /** 摘要按流计算，不把整包读进内存；一趟读同时算两种，避免为了 sha1 再读一遍文件。 */
    private static Digests digestsOfFile(Path jarPath) throws IOException {
        MessageDigest sha256;
        MessageDigest sha1;
        try {
            sha256 = MessageDigest.getInstance("SHA-256");
            sha1 = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("运行环境缺少 SHA-256/SHA-1 实现", e);
        }
        try (InputStream in = Files.newInputStream(jarPath)) {
            byte[] buffer = new byte[READ_CHUNK];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                if (read == 0) {
                    continue;
                }
                sha256.update(buffer, 0, read);
                sha1.update(buffer, 0, read);
            }
        }
        return new Digests(HexFormat.of().formatHex(sha256.digest()), HexFormat.of().formatHex(sha1.digest()));
    }

    public String fileName() {
        return fileName;
    }

    public long sizeBytes() {
        return sizeBytes;
    }

    public String sha256() {
        return sha256;
    }

    /**
     * 同一份字节的 SHA-1。
     *
     * <p>为什么必须两个都有：Modrinth 的反查接口只收 {@code sha1}/{@code sha512}，CS 与 MrPack 清单里
     * 也只放 sha1。只算 sha256 的后果不是「少一个字段」，而是每件都查不到——而「查不到」与「社区里没有
     * 这一件」在报表上是同一个样子，这类说不清的债比缺口更贵。
     */
    public String sha1() {
        return sha1;
    }

    /**
     * 这个视图里有没有这个条目——**包括嵌套 jar 里的条目**。
     *
     * <p>判据分两步：先试精确条目（本层中央目录里的那条），再试「任一层嵌套 + 内层」的组合。
     * 此前只有第一步，而嵌套内容在条目表里带 {@code <nested>!/} 前缀，于是「制品里有没有这个条目」
     * 对嵌套内容**从上线起永远答 false**：{@code fabric-api} 一个制品就有 53 个嵌套模块，
     * 按这条判据会被整批误判成「我们没找到」。这种错法最贵的地方是它看起来是制品的问题。
     *
     * <p>第二步用后缀匹配而不是子串：{@code endsWith("!/" + entry)} 只接受「某一层嵌套之下恰好是这个条目」，
     * 不会把 {@code a!/b/Foo.class} 当成 {@code Foo.class}（那是另一个条目）。
     *
     * @param entry 相对当前视图的条目名，如 {@code com/example/Foo.class}
     */
    public boolean has(String entry) {
        // 空/空白不是「制品里没有这个条目」，而是「调用方给了一个查不了的名字」。用 Optional 表达这种缺席，
        // 而不是一个返回默认值的早退分支：分支写法会把「查不了」与「查到了没有」压成同一个 false。
        return java.util.Optional.ofNullable(entry)
                .filter(name -> !name.isBlank())
                .map(this::present)
                .orElse(false);
    }

    /** {@link #has(String)} 的实体：名字已确认非空，只看制品里有没有。 */
    private boolean present(String entry) {
        return findPath(entry).isPresent();
    }

    /**
     * 在整个制品（外层制品与全部嵌套模块）里按<b>相对条目名</b>找一份文件：不看当前视图的 {@code base}。
     *
     * <p>为什么需要这一条：Mixin 配置的 {@code parent} 写的是**整场加载全局的配置 id**
     * （c2me 的 14 个嵌套模块全写 {@code "parent": "c2me.mixins.json"}，而那份父配置在外层制品的顶层）。
     * 子模块视图的 {@code has} 只认自己 {@code base} 之下的条目，于是既有判据把它读成
     * 「父配置不属于本模块」并记一条缺口——那是我们的视图口径，不是制品的形态。
     *
     * <p>多个模块同名条目时按条目全名排序取第一个（确定性：同一份输入永远给同一份字节）。
     */
    public java.util.Optional<byte[]> artifactEntry(String entry) {
        if (entry == null || entry.isBlank()) {
            return java.util.Optional.empty();
        }
        String underNested = NESTED_SEPARATOR + entry;
        return java.util.stream.Stream.concat(entries.keySet().stream(), containers.keySet().stream())
                .filter(name -> name.equals(entry) || name.endsWith(underNested))
                .min(java.util.Comparator.naturalOrder())
                .map(path -> java.util.Optional.ofNullable(entries.get(path))
                        .orElseGet(() -> loadContainerBytes(path)));
    }

    /**
     * 唯一条目查找：<b>{@link #has(String)} 与 {@link #requireEntry(String)} 共用这一份</b>。
     *
     * <p>为什么必须共用：{@code has} 认可嵌套条目（{@code <nested>!/entry}），而 {@code requireEntry}
     * 只查本层。于是「先 has 再 require」的闸门（{@code FabricConverter} 里多处）在「条目只在嵌套 jar 里」
     * 时通过前半段、炸在后半段——抛的是**未捕获**的 {@link NoSuchElementException}，既没有拒绝码也没有
     * 一行人话。两份查找各写一次，就等于让「有没有」与「拿不拿得到」来自两张表。
     *
     * <p>多个嵌套容器都有同名条目时按条目全名排序取第一个（确定性；同一份输入永远给同一份字节）。
     * 不按容器声明顺序：那个顺序来自中央目录，与谁先被写进制品绑定，复算时不可重现。
     *
     * <p>候选同时来自叶子条目表与嵌套容器身份表：嵌套容器原始字节不再常驻 entries，但它的名字
     * 仍然是一个可命中的条目（{@code has}/{@code requireEntry}/{@code entryNames} 的既有语义）。
     */
    private Optional<String> findPath(String entry) {
        // 名字已确认非空（has 用 Optional 链表达缺席），这里只管查。
        String exact = base + entry;
        if (entries.containsKey(exact) || containers.containsKey(exact)) {
            return Optional.of(exact);
        }
        String underSomeNested = NESTED_SEPARATOR + entry;
        Optional<String> fromEntries = entries.keySet().stream()
                .filter(name -> name.startsWith(base) && name.endsWith(underSomeNested))
                .min(java.util.Comparator.naturalOrder());
        Optional<String> fromContainers = containers.keySet().stream()
                .filter(name -> name.startsWith(base) && name.endsWith(underSomeNested))
                .min(java.util.Comparator.naturalOrder());
        return java.util.stream.Stream.of(fromEntries, fromContainers)
                .flatMap(Optional::stream)
                .min(java.util.Comparator.naturalOrder());
    }

    /**
     * 缺失即抛出：调用方必须把它转成拒绝记录，不能当成“空内容”。
     *
     * <p>与 {@link #has(String)} 用同一份查找（见 {@link #findPath(String)}）：{@code has} 说有的条目，
     * 这里一定拿得到；嵌套条目返回的是嵌套容器里那一条的字节。
     *
     * <p>命中嵌套容器名本身时，原始 jar 字节不再常驻内存（见 {@link #entries} 注释），
     * 改为按需从 {@link #sourcePath} 重读那一条；结果与展开时读到的同一份字节一致。
     */
    public byte[] requireEntry(String entry) {
        String path = findPath(entry).orElseThrow(() -> new NoSuchElementException(
                "制品 " + fileName + " 缺少条目: " + entry));
        return Optional.ofNullable(entries.get(path))
                .orElseGet(() -> loadContainerBytes(path));
    }

    /**
     * 按需重读一个嵌套容器的原始字节：路径段用 {@code !/} 分开，每段是上一层容器里的条目名。
     * 只在调用方直接要求容器本体字节时走这里（元数据/类/资源查找命中的都是叶子条目）。
     */
    private byte[] loadContainerBytes(String containerPath) {
        String[] segments = containerPath.split(NESTED_SEPARATOR, -1);
        try (ZipFile zip = new ZipFile(sourcePath.toFile(), StandardCharsets.UTF_8)) {
            byte[] current = readZipEntryBytes(zip, segments[0]);
            for (int index = 1; index < segments.length; index++) {
                current = readNestedEntryBytes(current, segments[index]);
            }
            return current;
        } catch (IOException unreadable) {
            throw new IllegalStateException(
                    "从制品重读嵌套容器 " + containerPath + " 失败: " + unreadable, unreadable);
        }
    }

    private static byte[] readZipEntryBytes(ZipFile zip, String entryName) throws IOException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            throw new IllegalStateException("制品 " + zip.getName() + " 里没有嵌套容器条目: " + entryName);
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    private static byte[] readNestedEntryBytes(byte[] containerBytes, String entryName) {
        return readEntry(containerBytes, entryName)
                .orElseThrow(() -> new IllegalStateException("嵌套容器里没有条目: " + entryName));
    }

    /** 从内存里的 jar 字节读一个条目（用于按需重读嵌套容器链，不碰展开配额）。 */
    private static Optional<byte[]> readEntry(byte[] jarBytes, String entryPath) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jarBytes), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory() && entryPath.equals(entry.getName())) {
                    return Optional.of(zip.readAllBytes());
                }
            }
            return Optional.empty();
        } catch (IOException unreadable) {
            throw new IllegalStateException(
                    "从容器字节里读条目失败: " + entryPath + " → " + unreadable, unreadable);
        }
    }

    /**
     * 当前视图自己的条目名（不含目录，也不含嵌套容器的内部条目）。嵌套内容的入口是
     * {@link #nestedJars()} 加 {@link #sub(String)}：两层混在一张表里会让「这个制品有多少条目」
     * 随嵌套层数变化，那既不是制品的中央目录事实，也不是本视图的事实。
     *
     * <p>嵌套容器名本身计入（与中央目录里的非目录条目一一对应），但它们不再占一份原始字节。
     */
    public Set<String> entryNames() {
        // 两个「不满足就跳过」的条件写成过滤链，而不是两个 continue 分支：跳过条件是可枚举的过滤谓词，
        // 写成分支会让「这里静默少了多少条」只能靠读代码才知道（lint 的 NULL-GUARD-DEFAULT 抓的就是这个形状）。
        return java.util.stream.Stream.concat(entries.keySet().stream(), containers.keySet().stream())
                .filter(name -> name.startsWith(base))
                .map(name -> name.substring(base.length()))
                .filter(relative -> !relative.contains(NESTED_SEPARATOR))
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
    }

    /**
     * 制品里出现的嵌套 jar 全名（相对当前视图，按字典序）。只报容器本身，不报它内部的条目。
     * 调用方据此逐个 {@link #sub(String)} 出视图，再判断它到底是不是一个模组。
     */
    public List<String> nestedJars() {
        List<String> found = new ArrayList<>();
        collectNestedJarNames(entries.keySet(), found);
        collectNestedJarNames(containers.keySet(), found);
        found.sort(java.util.Comparator.naturalOrder());
        return List.copyOf(found);
    }

    private void collectNestedJarNames(Set<String> names, List<String> found) {
        for (String name : names) {
            if (!name.startsWith(base)) {
                continue;
            }
            String relative = name.substring(base.length());
            if (relative.contains(NESTED_SEPARATOR)) {
                continue;
            }
            if (isNestedJar(relative)) {
                found.add(relative);
            }
        }
    }

    /**
     * 以某个嵌套 jar 为根的视图：条目名去掉容器前缀，既有转换器逻辑原样可用；
     * {@code fileName} 保留容器路径（{@code outer.jar!/nested.jar}），拒绝记录与证据才指得准。
     */
    public Optional<SourceJar> sub(String nestedJarPath) {
        String container = base + nestedJarPath + NESTED_SEPARATOR;
        boolean present = false;
        for (String name : entries.keySet()) {
            if (name.startsWith(container)) {
                present = true;
                break;
            }
        }
        if (!present) {
            for (String name : containers.keySet()) {
                if (name.startsWith(container)) {
                    present = true;
                    break;
                }
            }
        }
        if (!present) {
            return Optional.empty();
        }
        ContainerIdentity identity = containers.get(base + nestedJarPath);
        long nestedSize = identity == null ? sizeBytes : identity.sizeBytes();
        String nestedSha = identity == null ? sha256 : identity.sha256();
        String nestedSha1 = identity == null ? sha1 : identity.sha1();
        return Optional.of(new SourceJar(
                fileName + NESTED_SEPARATOR + nestedJarPath,
                nestedSize,
                nestedSha,
                nestedSha1,
                entries,
                sourcePath,
                container,
                containers));
    }

    /** 视图内条目名 → 制品内完整路径（嵌套层用 {@code !/} 连接）。 */
    public String qualify(String entry) {
        return base + entry;
    }
}
