package dev.unimute.cache;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import dev.unimute.host.HostJournal;

/**
 * 按内容指纹寻址的阶段缓存：把「输入字节一模一样、产物就一模一样」的昂贵中间结果落到磁盘，
 * 未变不重算，任一分量变了就重算。
 *
 * <h2>为什么键是内容指纹而不是路径 / mtime</h2>
 *
 * <p>这台机器上的映射表被并发换过、库 jar 也被换过；用路径或 mtime 当键会把旧产物喂给新输入。
 * 键由所有输入文件的 SHA-256（流式读取）+ 显式版本串组成，输入内容或代码版本任一变化都会得到新键。
 *
 * <h2>可关</h2>
 *
 * <p>环境变量 {@value #ENV}=0/false/off 或系统属性 {@value #PROPERTY}=0/false/off 关闭缓存；
 * 关闭时直接走原计算路径，一行命中记录都不打。缓存只是加速器，不是判决依据：坏记录、过期、键不符
 * 一律按未命中继续并留一行带码说明，不改变任何判决。
 *
 * <h2>命中记录</h2>
 *
 * <p>每次查询产出一行 {@code cache stage=… part=… status=hit|miss|disabled|corrupt …}：
 * 「未变不重算」在日志上必须看得见，否则没人能区分「缓存命中了」与「计算本来就快」。
 */
public final class StageFingerprintCache {

    /** 环境变量：{@code 0}/{@code false}/{@code off} 关闭阶段缓存。 */
    public static final String ENV = "UNIMUTE_STAGE_CACHE";

    /** 系统属性：与 {@link #ENV} 同义，任一关闭即关闭。 */
    public static final String PROPERTY = "unimute.stageCache";

    /** 缓存根目录的覆盖键（测试与调试用）：默认是 {@code ~/.unimute/cache/loads/stages}。 */
    public static final String ROOT_PROPERTY = "unimute.stagecache.dir";

    /** 格式版本：条目布局或指纹算法变化时递增，旧目录自然不再被命中。 */
    public static final String FORMAT = "unimute-stage-cache/1";

    private static final int MAGIC = 0x554D5343;

    private StageFingerprintCache() {}

    /** 本次进程是否启用阶段缓存。 */
    public static boolean enabled() {
        String property = System.getProperty(PROPERTY, "").trim();
        if (isOff(property)) {
            return false;
        }
        String environment = System.getenv(ENV);
        return !isOff(environment == null ? "" : environment.trim());
    }

    private static boolean isOff(String value) {
        return "0".equals(value) || "false".equalsIgnoreCase(value) || "off".equalsIgnoreCase(value);
    }

    /** 缓存根目录：默认挂在加载缓存根下，清理加载缓存时一并清掉。 */
    public static Path root() {
        String override = System.getProperty(ROOT_PROPERTY, "").trim();
        if (!override.isEmpty()) {
            return Path.of(override);
        }
        return LoadCache.defaultRoot().resolve("stages");
    }

    /**
     * 取一份 {@code Map<String, byte[]>} 阶段产物；未命中则计算并写盘。
     *
     * @param stage 阶段名（用于落盘布局与日志）
     * @param part  阶段内子部件名（同一阶段可以有多个缓存点）
     * @param files 所有参与计算的文件：内容任何一字节变化都会得到新指纹
     * @param tokens 不进文件的版本分量（代码版本 / 算法版本 / 清单摘要）
     * @param compute 未命中时的原计算路径
     */
    public static Map<String, byte[]> mapOrCompute(
            String stage,
            String part,
            List<Path> files,
            List<String> tokens,
            java.util.function.Supplier<Map<String, byte[]>> compute) {
        Map<String, byte[]> computed = null;
        if (!enabled()) {
            record(stage, part, "disabled", "-", 0, 0, "code=" + CacheCodes.CACHE_DISABLED);
            return compute.get();
        }
        String fingerprint;
        try {
            fingerprint = fingerprint(files, tokens);
        } catch (IOException unreadable) {
            reportDefect(CacheCodes.CACHE_ENTRY_UNREADABLE,
                    "stage=" + stage + " part=" + part + " reason=input-unreadable detail=" + unreadable);
            return compute.get();
        }
        Optional<Map<String, byte[]>> loaded = loadMap(stage, part, fingerprint);
        if (loaded.isPresent()) {
            Map<String, byte[]> value = loaded.get();
            record(stage, part, "hit", fingerprint, value.size(), byteSize(value), "");
            return value;
        }
        computed = compute.get();
        storeMap(stage, part, fingerprint, computed);
        record(stage, part, "miss", fingerprint, computed.size(), byteSize(computed), "");
        return computed;
    }

    /** 由输入文件内容与版本分量算出定长指纹（SHA-256 十六进制）。 */
    public static String fingerprint(List<Path> files, List<String> tokens) throws IOException {
        MessageDigest digest = sha256();
        digest.update(FORMAT.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) '\n');
        for (String token : tokens) {
            digest.update(token.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
        }
        for (Path file : files) {
            digest.update(file.getFileName().toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update((byte) '\n');
            digest.update(fileFingerprint(file).getBytes(StandardCharsets.UTF_8));
            digest.update((byte) '\n');
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /**
     * 代码版本分量：把参与计算的实现类自身的字节哈希化。
     *
     * <p>{@link dev.unimute.boot.BuildStamp#version()} 在未打包资源时是 {@code unknown}，
     * 只靠它会让「代码改了、缓存键没变」成立。类字节变了键就变，这是「变化必重算」在这一层的落实。
     */
    public static String classFingerprint(Class<?>... classes) {
        MessageDigest digest = sha256();
        for (Class<?> type : classes) {
            String resource = "/" + type.getName().replace('.', '/') + ".class";
            try (java.io.InputStream input = type.getResourceAsStream(resource)) {
                if (input == null) {
                    digest.update(("absent:" + type.getName()).getBytes(StandardCharsets.UTF_8));
                    continue;
                }
                byte[] buffer = new byte[1 << 16];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    digest.update(buffer, 0, read);
                }
            } catch (IOException unreadable) {
                reportDefect(CacheCodes.CACHE_ENTRY_UNREADABLE,
                        "stage=classload part=class-fingerprint reason=class-unreadable detail=" + unreadable);
                digest.update(("unreadable:" + type.getName() + ":" + unreadable)
                        .getBytes(StandardCharsets.UTF_8));
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String fileFingerprint(Path file) throws IOException {
        MessageDigest digest = sha256();
        try (java.io.InputStream input = new BufferedInputStream(Files.newInputStream(file))) {
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** 一条缓存记录的目录：{@code <root>/<stage>/<part>/<fingerprint>}。 */
    static Path entryDirectory(String stage, String part, String fingerprint) {
        return root().resolve(stage).resolve(part).resolve(fingerprint);
    }

    private static Optional<Map<String, byte[]>> loadMap(String stage, String part, String fingerprint) {
        Path directory = entryDirectory(stage, part, fingerprint);
        Path payload = directory.resolve("payload.bin");
        Path manifest = directory.resolve("manifest.txt");
        if (!Files.isRegularFile(payload) || !Files.isRegularFile(manifest)) {
            return Optional.empty();
        }
        try {
            String expected = Files.readString(manifest, StandardCharsets.UTF_8).trim();
            byte[] bytes = Files.readAllBytes(payload);
            String actual = CacheKey.sha256Hex(bytes);
            if (!actual.equals(expected)) {
                discard(directory, "manifest-mismatch");
                return Optional.empty();
            }
            Map<String, byte[]> parsed = parse(bytes);
            if (!fingerprint.equals(parsedFingerprint(bytes))) {
                discard(directory, "fingerprint-mismatch");
                return Optional.empty();
            }
            return Optional.of(parsed);
        } catch (IOException | RuntimeException corrupt) {
            reportDefect(CacheCodes.CACHE_ENTRY_CORRUPT,
                    "stage=" + stage + " part=" + part + " reason=unreadable detail=" + corrupt);
            discard(directory, "unreadable=" + corrupt.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static String parsedFingerprint(byte[] bytes) {
        try (DataInputStream input = new DataInputStream(new java.io.ByteArrayInputStream(bytes))) {
            if (input.readInt() != MAGIC) {
                return "";
            }
            return input.readUTF();
        } catch (IOException malformed) {
            reportDefect(CacheCodes.CACHE_ENTRY_CORRUPT,
                    "stage=classload part=parsed-fingerprint reason=unreadable detail=" + malformed);
            return "";
        }
    }

    private static Map<String, byte[]> parse(byte[] bytes) throws IOException {
        try (DataInputStream input = new DataInputStream(new java.io.ByteArrayInputStream(bytes))) {
            if (input.readInt() != MAGIC) {
                throw new IOException("magic 不符");
            }
            input.readUTF();
            int entries = input.readInt();
            Map<String, byte[]> map = new TreeMap<>();
            for (int index = 0; index < entries; index++) {
                String name = input.readUTF();
                int length = input.readInt();
                byte[] payload = new byte[length];
                input.readFully(payload);
                map.put(name, payload);
            }
            if (input.available() != 0) {
                throw new IOException("尾部多出 " + input.available() + " 字节");
            }
            return map;
        }
    }

    private static void storeMap(String stage, String part, String fingerprint, Map<String, byte[]> map) {
        Path directory = entryDirectory(stage, part, fingerprint);
        Path temporary = null;
        try {
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "payload-", ".tmp");
            MessageDigest digest = sha256();
            byte[] bytes;
            try (OutputStream file = new DigestOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(temporary)), digest)) {
                try (DataOutputStream output = new DataOutputStream(file)) {
                    output.writeInt(MAGIC);
                    output.writeUTF(fingerprint);
                    output.writeInt(map.size());
                    for (Map.Entry<String, byte[]> entry : new TreeMap<>(map).entrySet()) {
                        output.writeUTF(entry.getKey());
                        output.writeInt(entry.getValue().length);
                        output.write(entry.getValue());
                    }
                }
            }
            bytes = Files.readAllBytes(temporary);
            String checksum = CacheKey.sha256Hex(bytes);
            Files.writeString(directory.resolve("manifest.txt"), checksum + "\n", StandardCharsets.UTF_8);
            Path payload = directory.resolve("payload.bin");
            try {
                Files.move(temporary, payload, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException atomic) {
                Files.move(temporary, payload, StandardCopyOption.REPLACE_EXISTING);
                reportDefect(CacheCodes.CACHE_MOVE_FALLBACK,
                        "stage=" + stage + " part=" + part + " detail=" + atomic.getMessage());
            }
            temporary = null;
        } catch (IOException failed) {
            reportDefect(CacheCodes.CACHE_WRITE_FAILED,
                    "stage=" + stage + " part=" + part + " detail=" + failed);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanup) {
                    reportDefect(CacheCodes.CACHE_DELETE_FAILED,
                            "stage=" + stage + " part=" + part + " detail=" + cleanup);
                }
            }
        }
    }

    private static void discard(Path directory, String reason) {
        try {
            Files.deleteIfExists(directory.resolve("payload.bin"));
            Files.deleteIfExists(directory.resolve("manifest.txt"));
        } catch (IOException deleteFailed) {
            reportDefect(CacheCodes.CACHE_DELETE_FAILED,
                    "stage=cache part=discard reason=" + reason + " detail=" + deleteFailed);
            return;
        }
        record("cache", "discard", "corrupt", "-", 0, 0, "code=" + CacheCodes.CACHE_ENTRY_CORRUPT + " reason=" + reason);
    }

    private static long byteSize(Map<String, byte[]> map) {
        long total = 0;
        for (byte[] value : map.values()) {
            total += value.length;
        }
        return total;
    }

    /** 缓存降级 / 读坏 / 写失败的公开出口：catch 里的处置必须从这里出声，不许静默。 */
    public static void reportDefect(String code, String detail) {
        HostJournal.out().println("cache degraded code=" + code + " " + detail);
    }

    private static void record(String stage, String part, String status, String fingerprint,
            int entries, long bytes, String extra) {
        StringBuilder line = new StringBuilder();
        line.append("cache stage=").append(stage)
                .append(" part=").append(part)
                .append(" status=").append(status)
                .append(" fingerprint=").append(fingerprint.length() > 16 ? fingerprint.substring(0, 16) : fingerprint)
                .append(" entries=").append(entries)
                .append(" bytes=").append(bytes);
        if (!extra.isBlank()) {
            line.append(' ').append(extra);
        }
        HostJournal.out().println(line);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("运行环境没有 SHA-256：无法做内容指纹缓存", absent);
        }
    }
}
