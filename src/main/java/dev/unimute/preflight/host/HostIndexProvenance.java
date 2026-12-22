package dev.unimute.preflight.host;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class HostIndexProvenance {

    private HostIndexProvenance() {}



    /**
     * 把产物里的**来源身份**改写成真正的客户端 jar。
     *
     * <p>为什么需要这一步：并库时投影器的输入是「客户端 jar + 各库合成出来的一个源」，
     * 而 provenance 的 {@code source.jar} / {@code source.jar.sha256} 会如实记下那份**合成源**——
     * 消费方拿真 client jar 的 sha 去比必然不一致（`scripts/host-index.sh` 的 provenance 自证就会红，
     * 这次正是它抓到的）。来源身份必须是**我们实际拿来当 client 的那份字节**，不是合成源、更不是任何库。
     *
     * <p>写完立刻回读核对：写入点与读取点必须同一份输入自证，只写一次数不核对等于没写。
     */
    public static void rewriteSourceIdentity(Path artifact, Path clientJar) throws IOException {
        Objects.requireNonNull(artifact, "artifact");
        Map<String, String> entries = sourceIdentityEntries(clientJar);
        writeProvenanceEntries(artifact, entries);
        Map<String, String> check = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("改写后读不回 provenance: " + artifact.getFileName()));
        if (!entries.get("source.jar").equals(check.get("source.jar"))
                || !entries.get("source.jar.sha256").equals(check.get("source.jar.sha256"))) {
            throw new IllegalStateException("来源身份写回后与客户端 jar 不一致（读到的 "
                    + check.get("source.jar") + " / " + check.get("source.jar.sha256")
                    + "，期望 " + entries.get("source.jar") + " / " + entries.get("source.jar.sha256") + "）");
        }
    }


    /**
     * 来源身份两键：{@code source.jar}（文件名，不含路径——路径换机器就变）与 {@code source.jar.sha256}。
     *
     * <p>这两键<b>只有一个产出方</b>：按内容寻址那条路把它们当额外键在**命名之前**写进临时产物
     * （{@link #projectAddressed(IndexSource, Path, HostNameMappings, List, HostSrgMappings, HostNameMappings, HostNameMappings, Path, Path, Map)}），
     * 显式文件名那条路在写完之后覆盖（名字由调用方给，覆盖不会让名字失真）。两条路共用这一份构造，
     * 免得「按内容寻址时说的来源」与「写完之后改的来源」是两个值。
     */
    public static Map<String, String> sourceIdentityEntries(Path clientJar) throws IOException {
        Path file = HostIndexJarBuilder.requireFile(clientJar, "clientJar");
        return Map.of(
                "source.jar", file.getFileName().toString(),
                "source.jar.sha256", HostIndexJarBuilder.sha256(file));
    }


    /**
     * 把几条 provenance 写进**已产出**的索引 jar，写完立刻回读核对。
     *
     * <p>与 {@link #rewriteSourceIdentity} 同一套做法（同一个写入点 {@link #rewriteProvenance}、同一种
     * 「写完读回」）。只写一次不核对等于没写：{@code mapping.table.sha256} 这种键的全部价值在于
     * 消费方能拿它跟表自己的自述对撞，写进去的若不是我们要写的值，那一撞就是个哑炮。
     *
     * @param artifact 索引 jar（必须有 provenance，否则抛：没有清单的 jar 里塞这三行是凭空造身份）
     * @param entries  要写/覆盖的键值；键与值都不许为空——空值会让消费方把「我们没记」读成「本来没有」
     */
    public static void writeProvenanceEntries(Path artifact, Map<String, String> entries) throws IOException {
        Objects.requireNonNull(artifact, "artifact");
        Objects.requireNonNull(entries, "entries");
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue().isBlank()) {
                throw new IllegalArgumentException("provenance 条目的键与值都不许为空：" + entry.getKey() + "=" + entry.getValue());
            }
        }
        Map<String, String> properties = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("产物里没有 provenance，写不进额外身份: " + artifact.getFileName()));
        Map<String, String> updated = new java.util.LinkedHashMap<>(properties);
        updated.putAll(entries);
        rewriteProvenance(artifact, updated);
        Map<String, String> check = provenanceIfPresent(artifact).orElseThrow(() ->
                new IllegalStateException("改写后读不回 provenance: " + artifact.getFileName()));
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!entry.getValue().equals(check.get(entry.getKey()))) {
                throw new IllegalStateException("provenance 的 " + entry.getKey() + " 写回后读到的不是写进去的值（读到 "
                        + check.get(entry.getKey()) + "，期望 " + entry.getValue() + "）：读不回就不许说这份产物出自哪张表");
            }
        }
    }


    /** 覆盖写回 provenance 条目（其余条目原样保留，顺序不变）。 */
    private static void rewriteProvenance(Path artifact, Map<String, String> properties) throws IOException {
        List<String> lines = new java.util.ArrayList<>();
        lines.add("# 宿主类结构索引投影：只含类名、父类、声明方法/字段, 不是可运行宿主 jar");
        for (Map.Entry<String, String> entry : new java.util.TreeMap<>(properties).entrySet()) {
            lines.add(entry.getKey() + "=" + entry.getValue());
        }
        // 换行一律 '\n'，不用平台默认：用 System.lineSeparator() 时，同一份输入在 Windows 与 Linux 上
        // 产出的索引字节不同、sha 不同、内容寻址的名字也不同——「同一输入两次生成」跨平台就不再成立。
        byte[] body = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
        Path temp = Files.createTempFile(artifact.getParent(), "index-provenance-", ".tmp");
        try (ZipFile in = new ZipFile(artifact.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(temp))) {
            for (ZipEntry entry : java.util.Collections.list(in.entries())) {
                // 条目时间必须照抄原条目的：`new ZipEntry(name)` 会把时间设成**当前时刻**，
                // 于是同一个输入两次改写得到两个 sha——而这类产物的全部意义是「内容即身份」。
                // 实测：改写后 sha 每次都变，文件名里的 sha8 与内容对不上（2026-12-19 抓到的）。
                ZipEntry copy = new ZipEntry(entry.getName());
                copy.setTime(entry.getTime());
                out.putNextEntry(copy);
                if (HostIndexFormat.PROVENANCE_ENTRY.equals(entry.getName())) {
                    out.write(body);
                } else {
                    try (InputStream input = in.getInputStream(entry)) {
                        out.write(input.readAllBytes());
                    }
                }
                out.closeEntry();
            }
        }
        Files.move(temp, artifact, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }


    /**
     * 把库清单两格写进**已产出**的索引 jar。
     *
     * <p><b>这只属于「调用方指定文件名」那条路</b>：名字不是内容算出来的，所以写完再算 sha 不会让名字失真。
     * 按内容寻址那条路必须先写、再算 sha、再命名，用
     * {@link #projectAddressed(IndexSource, Path, HostNameMappings, List, HostSrgMappings, HostNameMappings, HostNameMappings, Path, Path, Map)}
     * 的额外键参数传进去（键值同样来自 {@link #libraryInventoryEntries}）。
     *
     * @param declared 版本清单声明的库条数
     * @param resolved 实际并进索引的库条数（{@code 0 <= resolved <= declared}）
     */
    public static void writeLibraryInventory(Path jar, int declared, int resolved) throws IOException {
        writeProvenanceEntries(HostIndexJarBuilder.requireFile(jar, "jar"), libraryInventoryEntries(declared, resolved));
    }


    /**
     * 库清单两键的**唯一产出方**：按内容寻址那条路在命名之前把它们当额外键写进临时产物，
     * 显式文件名那条路在写完之后覆盖。两条路共用这一份构造与同一条「0 <= resolved <= declared」判据。
     */
    public static Map<String, String> libraryInventoryEntries(int declared, int resolved) {
        if (declared < 0 || resolved < 0 || resolved > declared) {
            throw new IllegalArgumentException("库清单数不成立：declared=" + declared + " resolved=" + resolved
                    + "（要求 0 <= resolved <= declared）；声称并全了必须有据");
        }
        return Map.of(
                HostIndexJarBuilder.LIBRARIES_DECLARED, Integer.toString(declared),
                HostIndexJarBuilder.LIBRARIES_RESOLVED, Integer.toString(resolved));
    }


    public static java.util.Optional<Map<String, String>> provenanceIfPresent(Path jar) throws IOException {
        Path file = HostIndexJarBuilder.requireFile(jar, "jar");
        Map<String, String> properties = new LinkedHashMap<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry(HostIndexFormat.PROVENANCE_ENTRY);
            if (entry == null) {
                return java.util.Optional.empty();
            }
            try (InputStream raw = zip.getInputStream(entry)) {
                for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String text = line.trim();
                    if (text.isEmpty() || text.startsWith("#") || !text.contains("=")) {
                        continue;
                    }
                    int eq = text.indexOf('=');
                    properties.put(text.substring(0, eq), text.substring(eq + 1));
                }
            }
        }
        return java.util.Optional.of(Map.copyOf(properties));
    }


    /**
     * 这份 provenance 的三条自证轴：格式、生成器指纹、来源版本。
     *
     * <p>前两条回答「按哪版判据读」，第三条回答「读的是哪一版的字节」。上一次真实事故（1.21.1 索引喂 1.20.1
     * 判据，未解析构造器 4 → 24，结论集体指向模组）正好落在第三条上：只核生成器时它就是全对。
     */
    public static List<HostIndexJarBuilder.ProvenanceCheck> provenanceChecks(Map<String, String> properties) throws IOException {
        java.util.Objects.requireNonNull(properties, "provenance");
        return List.of(
                new HostIndexJarBuilder.ProvenanceCheck("format", HostIndexFormat.INDEX_FORMAT, properties.get("format")),
                new HostIndexJarBuilder.ProvenanceCheck(
                        "generator.class.sha256", HostIndexJarBuilder.generatorFingerprint(), properties.get("generator.class.sha256")),
                new HostIndexJarBuilder.ProvenanceCheck(
                        HostIndexFormat.SOURCE_MINECRAFT_VERSION,
                        dev.unimute.versions.Versions.minecraft(),
                        properties.get(HostIndexFormat.SOURCE_MINECRAFT_VERSION)));
    }


    /** provenance 里缺了哪些必填项：缺项与「值不一样」是两件事，读的人要分得开。 */
    public static List<String> missingProvenanceKeys(Map<String, String> properties) {
        java.util.Objects.requireNonNull(properties, "provenance");
        List<String> missing = new java.util.ArrayList<>();
        for (String key : HostIndexFormat.PROVENANCE_KEYS) {
            if (!properties.containsKey(key)) {
                missing.add(key);
            }
        }
        return List.copyOf(missing);
    }


    /**
     * 读产物的 provenance，核对「这份产物能不能被消费」：必填项必须齐全，且格式、生成器指纹、来源版本
     * **三项都对得上**。
     *
     * <p>按内容寻址命名时文件名已经钉住内容，这一步是给**没有按内容命名**的旧产物兜底。任何一项不符都说明
     * 它不能当基准——拿它得出的结论会集体指向模组，而模组是对的。
     */
    public static Map<String, String> verifyProvenance(Path jar) throws IOException {
        Path file = HostIndexJarBuilder.requireFile(jar, "jar");
        Map<String, String> properties = provenanceIfPresent(file)
                .orElseThrow(() -> new IllegalStateException(
                        "索引 jar 里没有 " + HostIndexFormat.PROVENANCE_ENTRY + "，无法自证来源: " + file));
        List<String> missing = missingProvenanceKeys(properties);
        if (!missing.isEmpty()) {
            throw new IllegalStateException("索引 jar 的 provenance 缺 " + String.join(", ", missing)
                    + "，无法分辨「接口本来没字段」与「加载器写漏了」，也证明不了它是按哪一版建的: " + file);
        }
        List<HostIndexJarBuilder.ProvenanceCheck> refused = provenanceChecks(properties).stream()
                .filter(HostIndexJarBuilder.ProvenanceCheck::refuses)
                .toList();
        if (!refused.isEmpty()) {
            throw new IllegalStateException("索引 jar 与本版判据不符（"
                    + refused.stream().map(HostIndexJarBuilder.ProvenanceCheck::describe).collect(java.util.stream.Collectors.joining("; "))
                    + "）：拿它当基准会得出「模组声明不存在」的假缺口，拒绝消费 " + file);
        }
        return Map.copyOf(properties);
    }


    /**
     * 产物里的垫片类清单（点分）；没有这张表时是空集合（老格式产物，消费方据此按 COVER 处理）。
     *
     * <p><b>读不出来抛 {@link java.io.UncheckedIOException}，不是返回空集合。</b>两个结局必须分开：
     * 「这张表本来就没有」（老格式产物）是一个事实，返回空集合；「表在、读不动」是我们的数据问题，
     * 返回空集合会让调用方把垫片类当宿主原文——那是归因错误的老路。
     *
     * <p>为什么是**非受检**：调用点之一 `HostClassIndex.mergeSource` 跑在并行流的 consumer 里，
     * 那里本来就不能抛受检异常（`1c96ddc48` 把它改成 static 时丢掉了 `throws`，编译当场红）。
     */
    public static java.util.Set<String> verifiedShimClassesOf(Path jar) {
        try {
            return tsvNamesOf(HostIndexJarBuilder.requireFile(jar, "jar"), HostIndexFormat.SHIM_COMPLETE_ENTRY);
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException("读不动 " + jar + " 里的 " + HostIndexFormat.SHIM_COMPLETE_ENTRY
                    + "：" + unreadable.getMessage() + "；读不到垫片名单等于把垫片类当宿主原文，不许当空集合放过去",
                    unreadable);
        }
    }


    /** 读一只 jar 里的点名表（一行一个、忽略空行与 {@code #} 注释）；没有这张表就是空集合。 */
    static Set<String> tsvNamesOf(Path jar, String entryName) throws IOException {
        Set<String> names = new TreeSet<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry != null) {
                try (InputStream raw = zip.getInputStream(entry)) {
                    for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                        String text = line.trim();
                        if (!text.isEmpty() && !text.startsWith("#")) {
                            names.add(text);
                        }
                    }
                }
            }
        }
        return Set.copyOf(names);
    }


    /**
     * 产物里的垫片类清单（点分）；没有这张表时是空集合（老格式产物）。
     *
     * <p>与 {@link #verifiedShimClassesOf(Path)} 同一条口径：**表本来没有** → 空集合；
     * **表在、读不动** → 抛 {@link java.io.UncheckedIOException}。理由与那条一样：读不到名单时返回空集合，
     * 会让调用方把垫片类当成宿主原文，归因从「我们没承载」翻成「模组声明不存在」。
     */
    public static java.util.Set<String> shimClassesOf(Path jar) {
        // HostIndexJarBuilder.requireFile 自己就把「文件不在」抛成 IllegalArgumentException（不返回空、不猜），所以这里不接它。
        Path file = HostIndexJarBuilder.requireFile(jar, "jar");
        java.util.Set<String> names = new java.util.TreeSet<>();
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry(HostIndexFormat.SHIM_ENTRY);
            // 没有这张表就是空集合（老格式产物）：这是「选项缺席」，不是被守卫住然后静默返回的空分支。
            if (entry != null) {
                try (InputStream raw = zip.getInputStream(entry)) {
                    for (String line : new String(raw.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                        String text = line.trim();
                        if (!text.isEmpty() && !text.startsWith("#")) {
                            names.add(text);
                        }
                    }
                }
            }
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException("读不动 " + file + " 里的 " + HostIndexFormat.SHIM_ENTRY + "："
                    + unreadable.getMessage() + "；读不到垫片名单等于把垫片类当宿主原文，不许当空集合放过去",
                    unreadable);
        }
        return java.util.Set.copyOf(names);
    }


    /**
     * 这份 jar 的 provenance 处于哪一态。<b>全仓只此一份判断</b>，消费方（注册表、{@code --alias} 刷新）都按它说。
     *
     * <p>与 {@link #verifyProvenance} 共用同一份解析（{@link #provenanceIfPresent}）与同一份必填清单
     * （{@link HostIndexFormat#HostIndexFormat.PROVENANCE_KEYS}）：一个答「能不能消费」，一个答「处于哪一态」，判据不许分成两套。
     *
     * <p><b>有清单却缺必填项，归 {@link HostIndexJarBuilder.ProvenanceState#FOREIGN} 而不是 {@code ABSENT}</b>：
     * 那份 jar 自称是我们的产物，只是证明不了是哪一版生成的。把它印成 {@code none}，等于把「过期索引」
     * 藏进一行看起来正常的归因里——而「过期索引 + 我们的判据」得出的结论会集体指向模组。
     */
    public static HostIndexJarBuilder.ProvenanceState provenanceState(Path jar) throws IOException {
        java.util.Optional<Map<String, String>> claimed = provenanceIfPresent(HostIndexJarBuilder.requireFile(jar, "jar"));
        if (claimed.isEmpty()) {
            return HostIndexJarBuilder.ProvenanceState.ABSENT;
        }
        Map<String, String> properties = claimed.get();
        if (!missingProvenanceKeys(properties).isEmpty()) {
            return HostIndexJarBuilder.ProvenanceState.FOREIGN;
        }
        // 三条轴（格式 / 生成器指纹 / 来源版本）由 provenanceChecks 一处判：这里挑着比几个键，
        // 迟早出现「STATE 说 present、消费方按另一维拒掉」——两份判据并存时谁也说不清哪边错。
        boolean anyRefused = provenanceChecks(properties).stream().anyMatch(HostIndexJarBuilder.ProvenanceCheck::refuses);
        return anyRefused ? HostIndexJarBuilder.ProvenanceState.FOREIGN : HostIndexJarBuilder.ProvenanceState.PRESENT;
    }
}
