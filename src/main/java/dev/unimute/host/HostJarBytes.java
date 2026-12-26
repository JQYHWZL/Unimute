package dev.unimute.host;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * 一次启动里同一个 jar 的类字节**只解压一次**：按**内容 sha256** 记账，索引段与装配段共用同一份字节。
 *
 * <h2>它修的是什么</h2>
 *
 * <p>零模组启动里同一个宿主 jar 被读四遍、每个库 jar 被读两遍：索引段读一遍建类事实，
 * 装配段读一遍建类表，定义段再读一遍建加载器，{@code IntermediaryNames.load} 还顺带读一遍建类结构。
 * 四遍读的是**同一批字节**，而基线报告（{@code docs/performance/baseline-428f3397b.md}）里这些段
 * 合计约 120 秒，占零模组启动的九成。这里省掉的是**解压与分配**：命中时交还的是同一个 {@code byte[]}，
 * 不再 inflate 一遍。（读盘省不掉——每次取用都要重算文件 sha 才能证明「内容没变」，见下。）
 *
 * <h2>判据：跳过必须以「内容没变」为唯一依据</h2>
 *
 * <p>键是**内容 sha256**，不是路径、不是大小、不是修改时间：同一路径换了一份内容时 sha 变、命中失效。
 * 每次取用都重新算一遍文件 sha（100 个 jar 合计 88 MB，顺序读，成本远低于解压）。**路径完全不参与判据**——
 * 内容相同但路径不同的 jar（去重落出来的临时 jar、重建的临时目录）照样命中。
 *
 * <h2>可关</h2>
 *
 * <p>{@code -Dunimute.perf.shareHostBytes=0} 或环境变量 {@value #ENV}=0 关掉之后，
 * {@link HostClassLoader#readClasses(Path)} 与 {@link HostClassLoader#readExclusiveLibraryClasses(List)}
 * 走的是**改动前那段流式代码**（逐条 inflate、逐条计上限），一个字都没缓存——这是真正的退路，
 * 不是「少缓存一点」。
 *
 * <h2>读的上限仍然是读的上限</h2>
 *
 * <p>{@link #of(Path, long)} 的字节上限在**解压途中**逐条累加、超了立刻抛 {@link IOException}，
 * 与改动前 {@code readClasses} 里那条判据同一句话同一时机。整份读完再判上限等于把压缩炸弹的结局
 * 从「带码拒绝」换成「OOM」。
 *
 * <h2>谁在用</h2>
 *
 * <p>装配段的两个入口：{@link HostClassLoader#readClasses(Path)}（宿主 jar，只要 {@code .class}）与
 * {@link HostClassLoader#readExclusiveLibraryClasses(List)}（库 jar，只要独占包前缀的类）。
 * 两者在本次启动里会对同一个 jar 各取一次，共用同一份字节，第二次不再解压。
 *
 * <p>索引段（{@code HostClassIndex}）**不走这里**：它走的是流式解析，字节不落袋；
 * 它省的是「同一份内容重复解 ASM」，用的是它自己的解析结果缓存（内容 sha + 解析口径戳为键）。
 * 两条路各管一段，键都是内容而不是路径，互不依赖。
 */
public final class HostJarBytes {

    /** 系统属性：{@code 0} 关掉。 */
    public static final String PROPERTY = "unimute.perf.shareHostBytes";

    /** 环境变量：{@code 0} 关掉（与系统属性同一个开关，任一为 0 即关）。 */
    public static final String ENV = "UNIMUTE_SHARE_HOST_BYTES";

    /** 缓存上限：按 jar 常驻的字节总量算（解压后的类字节 + 内嵌 jar 字节）。 */
    static final long BUDGET_BYTES = 384L * 1024 * 1024;

    private static final String CLASS_SUFFIX = ".class";
    private static final String META_INF = "META-INF/";
    private static final String JAR_SUFFIX = ".jar";

    /** 内容 sha → 那一份字节。插入序即淘汰序（见 {@link #remember}）。 */
    private static final Map<String, Contents> BY_SHA = new LinkedHashMap<>();

    private static long retainedBytes;

    private HostJarBytes() {}

    /** 一个 jar 里我们要的两类条目之一：普通类，或 {@code META-INF/} 下的内嵌 jar。 */
    public record Entry(String entryName, boolean nestedJar, byte[] bytes) {
        public Entry {
            java.util.Objects.requireNonNull(entryName, "entryName");
            java.util.Objects.requireNonNull(bytes, "bytes");
        }
    }

    /**
     * 一份 jar 的类字节。
     *
     * <p>{@code items} 保持 jar 内的**原始顺序**（索引段的「先到者胜」与邻里次序判据都读它）；
     * {@code classes} 是内部名 → 字节的排序表（装配段读它，跳过整个 {@code META-INF/}）。
     * <b>这两个表里的值都是共享的只读数组</b>：取用方不许就地改写（要改就 clone 之后再改），
     * 否则同一份内容在第二段里会读到被上一段改过的字节。
     *
     * @param readFromDisk 这一次取用真的解压了吗？{@code false} = 命中（分段计时按它记）
     */
    public record Contents(
            String sha256,
            long fileBytes,
            long classBytes,
            long retainedBytes,
            List<Entry> items,
            Map<String, byte[]> classes,
            boolean readFromDisk) {

        public Contents {
            java.util.Objects.requireNonNull(sha256, "sha256");
            items = List.copyOf(items);
            classes = java.util.Collections.unmodifiableMap(classes);
        }
    }

    /** 本次进程是否在共用字节。关着时调用方走它们自己的旧实现（本类不参与）。 */
    public static boolean enabled() {
        String property = System.getProperty(PROPERTY);
        if (property != null) {
            return !"0".equals(property.trim());
        }
        String environment = System.getenv(ENV);
        if (environment != null) {
            return !"0".equals(environment.trim());
        }
        return true;
    }

    /**
     * 取一个 jar 的类字节：命中就交还上次那一份（同一个 sha），否则读一次并记账。
     *
     * <p>并发：命中判定与入表在一个短临界区里，哈希与解压都在临界区外——索引段的并行解析
     * （{@code Parallelism}）不许因为这个缓存退化成串行。
     *
     * @throws IOException 读不动（不是 zip、条目被截断）。{@link ZipException}、{@link java.io.EOFException}
     *     原样抛出，由调用方按它自己的口径折算（装配段折 {@code UnusableJarException}，索引段折带码拒绝）
     */
    public static Contents of(Path jar) throws IOException {
        return of(jar, Long.MAX_VALUE);
    }

    /**
     * 同 {@link #of(Path)}，另外带一个**解压途中**生效的类字节上限。
     *
     * @param maxClassBytes 类字节总量上限；超过就在解压该条时抛 {@link IOException}（不等到读完整份）
     */
    public static Contents of(Path jar, long maxClassBytes) throws IOException {
        java.util.Objects.requireNonNull(jar, "jar");
        String sha = sha256OfFile(jar);
        long fileBytes = Files.size(jar);
        synchronized (BY_SHA) {
            Contents hit = BY_SHA.get(sha);
            if (hit != null && hit.classBytes() > maxClassBytes) {
                // 上一次以更大的上限读过同一份内容：这一次的上限照样要生效，不能因命中绕过。
                throw new IOException("宿主 jar 的类字节总量超过上限 " + maxClassBytes + " 字节: "
                        + jar.getFileName());
            }
            if (hit != null) {
                // 读盘省不掉（上面刚算过 sha），省掉的是这一份的解压与分配。
                count(true, fileBytes, hit.classBytes());
                return new Contents(hit.sha256(), hit.fileBytes(), hit.classBytes(), hit.retainedBytes(),
                        hit.items(), hit.classes(), false);
            }
        }
        Contents fresh = read(jar, sha, maxClassBytes);
        remember(fresh);
        count(false, fileBytes, 0);
        return fresh;
    }

    /** 清空（用例之间互不影响：同一份内容在两次用例里必须重新读一次）。 */
    public static void reset() {
        synchronized (BY_SHA) {
            BY_SHA.clear();
            retainedBytes = 0;
        }
    }

    private static void remember(Contents contents) {
        synchronized (BY_SHA) {
            if (BY_SHA.get(contents.sha256()) != null) {
                return;
            }
            // 超预算时按插入序淘汰（最早的先走）。淘汰只在「模组 jar 也进了缓存」那种情形下发生，
            // 而那时宿主与库那两段早就被下游取完了——再要它们只会重读一次，不会读到旧内容。
            while (!BY_SHA.isEmpty() && retainedBytes + contents.retainedBytes() > BUDGET_BYTES) {
                Map.Entry<String, Contents> oldest = BY_SHA.entrySet().iterator().next();
                retainedBytes -= oldest.getValue().retainedBytes();
                BY_SHA.remove(oldest.getKey());
            }
            if (contents.retainedBytes() > BUDGET_BYTES) {
                return;
            }
            BY_SHA.put(contents.sha256(), contents);
            retainedBytes += contents.retainedBytes();
        }
    }

    private static void count(boolean hit, long fileBytes, long savedClassBytes) {
        // 读数只有一处归宿：分段计时的 `timings cache kind=… hits=… files-read=… bytes-read=… bytes-saved=…`。
        // `bytes-read` 记的是**真的碰过的盘**（命中那一次也要通读一遍算 sha），`bytes-saved` 记的是
        // 省下来的解压字节。两个数分开写，读者才不会把「读盘省了」与「解压省了」混成一笔。
        dev.unimute.host.timings.PhaseTimings.noteCache("host-bytes", hit, 1, fileBytes, savedClassBytes);
    }

    /**
     * 真读一遍：类条目与内嵌 jar 条目各按 jar 内顺序收下，其余（资源、签名、multi-release 类）一律不读。
     *
     * <p>条目集合必须与改动前的两条路径**一模一样**：
     * <ul>
     *   <li>类：{@code name.endsWith(".class") && !name.startsWith("META-INF/")}（旧 {@code readClasses} 同句）；</li>
     *   <li>内嵌 jar：{@code name.startsWith("META-INF/") && name.endsWith(".jar")}（旧 {@code indexJarStream} 的
     *       {@code JAR_METADATA_PREFIX + NESTED_JAR_SUFFIX} 同句）——**不是**只认 {@code META-INF/jars/}：
     *       Forge/NeoForge 的 JiJ 在 {@code META-INF/jarjar/} 下，收窄一族就是「子模块的类进了不索引」。</li>
     * </ul>
     */
    private static Contents read(Path jar, String sha, long maxClassBytes) throws IOException {
        List<Entry> items = new ArrayList<>();
        Map<String, byte[]> classes = new TreeMap<>();
        long classBytes = 0;
        long nestedBytes = 0;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (name.startsWith(META_INF) && name.endsWith(JAR_SUFFIX)) {
                    byte[] nested = readAll(zip.getInputStream(entry));
                    items.add(new Entry(name, true, nested));
                    nestedBytes += nested.length;
                } else if (name.endsWith(CLASS_SUFFIX) && !name.startsWith(META_INF)) {
                    byte[] bytes = readAll(zip.getInputStream(entry));
                    classBytes += bytes.length;
                    // 上限在这里逐条生效：整份读完再判等于让压缩炸弹先吃掉内存。
                    if (classBytes > maxClassBytes) {
                        throw new IOException("宿主 jar 的类字节总量超过上限 " + maxClassBytes
                                + " 字节: " + jar.getFileName());
                    }
                    String internal = name.substring(0, name.length() - CLASS_SUFFIX.length());
                    classes.put(internal, bytes);
                    items.add(new Entry(name, false, bytes));
                }
            }
        }
        return new Contents(sha, Files.size(jar), classBytes, classBytes + nestedBytes, items,
                new LinkedHashMap<>(classes), true);
    }

    /** 文件内容的 sha256（十六进制小写）。 */
    private static String sha256OfFile(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            // JDK 必须提供 SHA-256；取不到说明运行时被裁过，那不是「没有内容指纹」而是「这个 JVM 不能用」。
            throw new IllegalStateException("运行时没有 SHA-256：内容寻址的缓存无法成立", missing);
        }
        try (java.io.InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static byte[] readAll(java.io.InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[16 * 1024];
        int read;
        while ((read = input.read(chunk)) >= 0) {
            if (read > 0) {
                buffer.write(chunk, 0, read);
            }
        }
        return buffer.toByteArray();
    }
}
