import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 规范化 jar：**同内容 ⇒ 同字节**，与打包顺序、条目时间戳、压缩实现、平台、时区都无关。
 *
 * 为什么要它：本机出包、云端沙箱测试这条路的前提是「本机包能自证它等于云端从同一棵树编出来的东西」。
 * 判据只能是逐字节相等（`dist-verify-source.sh`），而 `jar` 工具的产物**不天然**逐字节相等：
 *
 * <ul>
 *   <li>条目顺序取自目录遍历顺序（NTFS 与 ext4 给的不是同一个序）；
 *   <li>条目 mtime 默认取打包时刻，`jar --date=…` 读的是本地时区，两台机器不同时区就不同字节；
 *   <li>压缩用的是 zlib，且版本随 JDK 走——同一个 JDK 大版本不同补丁也可能给出不同字节。
 * </ul>
 *
 * 三条决定，都是为了让「相等」这件事只取决于**内容**：
 *
 * <ol>
 *   <li>{@code META-INF/MANIFEST.MF} 恒定第一条（否则 jar 不是可执行 jar），其余按条目名排序；
 *   <li>时间戳一律用 UTC 的 {@code SOURCE_DATE_EPOCH} 写成 <b>本地时间字段</b>（{@code setTimeLocal}），
 *       这样同一秒在任何时区上写出的两个字节相同；
 *   <li>一律 STORED（不压缩）。压缩字节取决于 zlib 实现，那不是我们想钉进判据里的变量；
 *       这个包是**测试输入**，不是给玩家下载的发行件，体积换确定性是划算的。
 * </ol>
 *
 * 用法：
 * <pre>
 *   java scripts/dist-canonical/CanonicalJar.java pack &lt;in.jar&gt; &lt;out.jar&gt; &lt;epochSeconds&gt;
 *   java scripts/dist-canonical/CanonicalJar.java list &lt;jar&gt;
 * </pre>
 *
 * `list` 输出 {@code <sha256>\t<bytes>\t<name>}，按 pack 的同一个顺序。两份包的清单逐行 diff
 * 就是「哪几个条目不一样」——比只报一句「sha 不同」有用得多（那是本仓最贵的一类观测缺失）。
 *
 * 退出码：0 成功；2 参数错；3 判据失败（读不出的 jar、空 jar、写不出）。失败行形如
 * {@code CANONICAL_FAILED kind=… detail=…}。
 */
public final class CanonicalJar {

    private static final String MANIFEST = "META-INF/MANIFEST.MF";
    private static final HexFormat HEX = HexFormat.of();

    public static void main(String[] args) {
        try {
            run(args);
        } catch (Failure f) {
            System.err.println("CANONICAL_FAILED kind=" + f.kind + " detail=" + f.detail);
            System.exit(3);
        } catch (IOException e) {
            System.err.println("CANONICAL_FAILED kind=io detail=" + e);
            System.exit(3);
        }
    }

    private static void run(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
            return;
        }
        switch (args[0]) {
            case "pack" -> {
                if (args.length != 4) {
                    usage();
                    return;
                }
                long epoch;
                try {
                    epoch = Long.parseLong(args[3]);
                } catch (NumberFormatException e) {
                    throw new Failure("epoch", "不是整数秒：'" + args[3] + "'（时间戳不许回落到墙钟）");
                }
                pack(Path.of(args[1]), Path.of(args[2]), epoch);
            }
            case "list" -> {
                if (args.length != 2) {
                    usage();
                    return;
                }
                list(Path.of(args[1]));
            }
            default -> usage();
        }
    }

    private static void usage() {
        System.err.println("CANONICAL_USAGE pack <in.jar> <out.jar> <epochSeconds> | list <jar>");
        System.exit(2);
    }

    private static void pack(Path in, Path out, long epoch) throws IOException {
        Map<String, byte[]> entries = read(in);
        if (!entries.containsKey(MANIFEST)) {
            // 没有清单的 jar 装不进「可执行 jar」这一格；而「能跑」正是这份包的唯一用途。
            throw new Failure("manifest-absent", "输入 jar 里没有 " + MANIFEST + "：" + in);
        }
        LocalDateTime stamp = LocalDateTime.ofEpochSecond(epoch, 0, ZoneOffset.UTC);
        MessageDigest digest = sha256();
        long bytes;
        try (OutputStream file = Files.newOutputStream(out);
             DigestOutputStream hashed = new DigestOutputStream(new BufferedOutputStream(file), digest);
             ZipOutputStream zip = new ZipOutputStream(hashed)) {
            writeEntry(zip, MANIFEST, entries.get(MANIFEST), stamp);
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                if (e.getKey().equals(MANIFEST)) {
                    continue;
                }
                writeEntry(zip, e.getKey(), e.getValue(), stamp);
            }
            zip.finish();
            bytes = Files.size(out);
        }
        System.out.println("CANONICAL_PACK in=" + in + " out=" + out
                + " entries=" + entries.size()
                + " bytes=" + bytes
                + " method=stored"
                + " epoch=" + epoch
                + " sha256=" + HEX.formatHex(digest.digest()));
    }

    private static void list(Path jar) throws IOException {
        Map<String, byte[]> entries = read(jar);
        if (entries.containsKey(MANIFEST)) {
            printLine(MANIFEST, entries.get(MANIFEST));
        }
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (e.getKey().equals(MANIFEST)) {
                continue;
            }
            printLine(e.getKey(), e.getValue());
        }
    }

    private static void printLine(String name, byte[] body) {
        System.out.println(HEX.formatHex(sha256().digest(body)) + "\t" + body.length + "\t" + name);
    }

    /** 读全部条目：跳过目录条目（规范化后不保留它们），按名字排序返回（清单由调用方先写）。 */
    private static Map<String, byte[]> read(Path jar) throws IOException {
        Map<String, byte[]> entries = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var it = zip.entries();
            while (it.hasMoreElements()) {
                ZipEntry entry = it.nextElement();
                String name = entry.getName();
                if (name.endsWith("/")) {
                    continue;
                }
                // 越界条目不许被「规范化」成一份看着正常的包：这条判据与 loader-dist 里那条同源。
                if (name.startsWith("/") || name.contains("../") || name.equals("..")) {
                    throw new Failure("entry-unsafe", "jar 里有越界条目：" + name + "（" + jar + "）");
                }
                try (InputStream body = zip.getInputStream(entry)) {
                    entries.put(name, body.readAllBytes());
                }
            }
        }
        if (entries.isEmpty()) {
            throw new Failure("empty", "jar 里一个文件条目都没有：" + jar);
        }
        return entries;
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] body, LocalDateTime stamp)
            throws IOException {
        CRC32 crc = new CRC32();
        crc.update(body);
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(body.length);
        entry.setCompressedSize(body.length);
        entry.setCrc(crc.getValue());
        entry.setTimeLocal(stamp);
        entry.setExtra(null);
        entry.setComment(null);
        zip.putNextEntry(entry);
        zip.write(body);
        zip.closeEntry();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 没有 SHA-256", e);
        }
    }

    private static final class Failure extends RuntimeException {
        final String kind;
        final String detail;

        Failure(String kind, String detail) {
            super(kind + ": " + detail);
            this.kind = kind;
            this.detail = detail;
        }
    }
}
