package dev.unimute.host.patch;

import dev.unimute.cache.CacheKey;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;

/**
 * 补丁面的宿主重建：把一批「补丁后的类字节」落进一份宿主 jar，**要么整份换上去，要么目标路径一个字节都不变**。
 *
 * <p><b>为什么自己实现，而不是用上游的 patcher。</b>上游那套的停止条件是错误的：它把输出流开在目标路径上，
 * 逐条补丁边算边写，校验和对不上时抛 {@code IOException}——此时流里已经有半份补丁后的类，
 * 目标路径上留下的是一份「看起来生成了、实际混着新旧字节」的 jar。消费方读它不会报错，
 * 症状要到游戏里链接期才出现，而那时谁都不记得这份 jar 是怎么来的。这里的三条硬判据就是对着那个形态写的：
 *
 * <ol>
 *   <li><b>先写临时文件再原子改名</b>：临时文件与目标同目录（同一文件系统，改名才是原子的），
 *       任何一步失败都只删临时文件，目标路径要么是上一份完整产物、要么根本不存在；</li>
 *   <li><b>逐类 sha 自证</b>：每个被补的类给出补丁前后的 sha256，写进临时 jar 之后**再读回来**与写进去的值比对，
 *       比的是「消费方打开这份 jar 会拿到的字节」，不是「内存里那一段」（{@link Attestation#lines()} 每一行可外部复算）；</li>
 *   <li><b>失败必指三样</b>：{@link #HOST_REBUILD_FAILED} 后面必须带是哪一条补丁（{@code patch=}）、
 *       哪个类（{@code class=}）、哪一步（{@code step=}）。只有「抛异常了」不算证据。</li>
 * </ol>
 *
 * <p><b>补丁载荷是最终的类字节，不是二进制差分。</b>补丁面由本仓自己的派生流程产出（donor 产物已经是补丁后的类），
 * 差分格式在这里没有产出方、只会多出第二套需要验证的字节格式；上游那一套差分是为「只发布补丁、不发布整个类」省流量，
 * 与本仓的分发形态（donor 随入口 jar 一起发）不是一回事。判据照样成立：前置 sha 不符就拒、补出来的 sha 不符就拒。
 *
 * <p><b>两个入口，一个核心。</b>{@link #rebuild} 吃一份现有 jar（资源、清单原样搬过去）；
 * {@link #rebuildClasses} 吃内存里的一批类字节（启动路径就是这一档：宿主类字节已经在手上，
 * 不必为了重建再落一份临时源 jar）。两条路共用同一个「计划 → 写临时文件 → 读回自证 → 原子改名」核心，
 * 不各写一份判据。
 *
 * <p><b>运行期只用 JDK 与 ASM。</b>{@code java.util.zip} 读写 jar，ASM 只读类头核「这段字节是不是它自称的那个类」，
 * 不引任何上游 patcher 进 classpath。
 *
 * <p><b>零作用不许当成功。</b>空计划、改 0 字节的补丁（声明前后同一个 sha）、同一条补丁声明同一个类两次、
 * 目标与源是同一个文件，都按 {@code step=plan} 拒——它们一个字节都没产生，成功返回等于让调用方以为重建过。
 * 一次成功重建一定说得出三件事：补了几个类、原样搬了几个条目、产出 jar 的 sha。
 */
public final class HostRebuild {

    /**
     * 重建失败的唯一码。
     *
     * <p>值只在 {@code failure/HostCodes} 定义一次，这里引用它——两处各写一份同值字面量会被
     * {@code staticCheck} 的 SC009 判成「登记与产出分处两地」。
     */
    public static final String HOST_REBUILD_FAILED = dev.unimute.failure.HostCodes.HOST_REBUILD_FAILED;

    /** 一条补丁：哪条规则、补哪个类、补之前必须是哪份字节、补成了什么、补出来必须是哪份字节。 */
    public record ClassPatch(
            String patchId,
            String classInternalName,
            String expectedSourceSha256,
            byte[] patchedBytes,
            String expectedPatchedSha256) {

        public ClassPatch {
            Objects.requireNonNull(patchId, "patchId");
            Objects.requireNonNull(classInternalName, "classInternalName");
            Objects.requireNonNull(expectedSourceSha256, "expectedSourceSha256");
            Objects.requireNonNull(patchedBytes, "patchedBytes");
            Objects.requireNonNull(expectedPatchedSha256, "expectedPatchedSha256");
            patchedBytes = patchedBytes.clone();
        }

        /** 数组分量按值取，避免调用方改到自己已经交出去的字节。 */
        @Override
        public byte[] patchedBytes() {
            return patchedBytes.clone();
        }

        String entryName() {
            return classInternalName + ".class";
        }
    }

    /** 一个类的自证：补丁前后两份 sha256 与字节数。{@code before} 是源里那条条目的哈希，`after` 是写进去的。 */
    public record ClassAttestation(
            String patchId, String className, String sourceSha256, String patchedSha256, int sourceBytes, int patchedBytes) {}

    /**
     * 一次重建的台账。
     *
     * @param source 这次重建吃的是什么（jar 路径，或 {@code classes=N}），只给人读
     * @param sourceSha256 输入内容的 sha256（jar 是文件哈希；内存里的类是按「条目名 + 字节」求的摘要）
     * @param atomicMove 目标是否由一次原子改名换上去。文件系统不支持原子改名时会退回同目录改名（主流文件系统上
     *        同样是文件名原子替换，但这一点本进程无法自证），此时这里是 {@code false}——**不许静默**，
     *        台账里就写着 {@code atomic=false}。
     * @param copiedEntries 原样搬过去的条目数（资源、清单、不需要补的类）。零作用时这里必须是 0 而不是省掉。
     */
    public record Attestation(
            String source,
            String sourceSha256,
            Path targetJar,
            String targetSha256,
            long targetBytes,
            boolean atomicMove,
            List<ClassAttestation> patched,
            int copiedEntries) {

        public Attestation {
            patched = List.copyOf(patched);
        }

        /** 台账行：先逐类，最后一行汇总。每一行都能被外部用 sha256sum 复算。 */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            for (ClassAttestation one : patched) {
                lines.add("host-rebuild class=" + one.className() + " patch=" + one.patchId()
                        + " before=" + one.sourceSha256() + " after=" + one.patchedSha256()
                        + " bytes=" + one.sourceBytes() + "->" + one.patchedBytes());
            }
            lines.add("host-rebuild source=" + source + " sha256=" + sourceSha256
                    + " target=" + targetJar + " sha256=" + targetSha256 + " bytes=" + targetBytes
                    + " atomic=" + atomicMove + " patched=" + patched.size() + " copied=" + copiedEntries);
            return List.copyOf(lines);
        }
    }

    /** 内部名：斜杠分段、段首不许是数字、不带 {@code .class}。 */
    private static final Pattern INTERNAL_NAME = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(/[A-Za-z_$][A-Za-z0-9_$]*)*");

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");

    private HostRebuild() {}

    /**
     * 重建一份宿主 jar：源 jar 的每个条目原样搬过去，被点名的类换成补丁后的字节。
     *
     * @param sourceJar 要重建的宿主 jar（只读，本方法不写它）
     * @param targetJar 产出路径；成功时它是一份完整产物，失败时它保持原样（存在则逐字节不变，不存在则仍不存在）
     * @param patches 要落的补丁；空计划按零作用拒绝，不做「什么都不改也算重建」
     * @throws IllegalStateException 码 {@link #HOST_REBUILD_FAILED}，消息里带 {@code patch=}（哪条补丁）、
     *         {@code class=}（哪个类）、{@code step=}（哪一步）
     */
    public static Attestation rebuild(Path sourceJar, Path targetJar, List<ClassPatch> patches) {
        Objects.requireNonNull(sourceJar, "sourceJar");
        Map<String, ClassPatch> planned = plan(targetJar, patches);
        if (sameFile(sourceJar, targetJar)) {
            throw failure("-", "-", "plan",
                    "target 与 source 是同一个文件：" + targetJar + "，原子改名会覆盖输入，原始宿主 jar 将不可复得");
        }
        return rebuildEntries(sourceJar.toString(), readEntries(sourceJar), targetJar, planned);
    }

    /**
     * 重建一份只含类的宿主 jar：输入是内存里的一批类字节，产出是一份 jar。
     *
     * <p>启动路径就走这一档：宿主类字节在装载器手里已经是重写后的那一份，重建直接吃它们，
     * 不再为了「有个源 jar」把同样的字节写到盘上再读回来。
     *
     * @param targetJar 产出路径
     * @param classes 类内部名 → 字节；被补丁点名的类必须在这里，否则按 {@code step=read-source} 拒
     * @param patches 要落的补丁
     */
    public static Attestation rebuildClasses(Path targetJar, Map<String, byte[]> classes, List<ClassPatch> patches) {
        Objects.requireNonNull(classes, "classes");
        Map<String, ClassPatch> planned = plan(targetJar, patches);
        Map<String, byte[]> entries = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
            entries.put(entry.getKey() + ".class", entry.getValue().clone());
        }
        return rebuildEntries("classes=" + classes.size(), entries, targetJar, planned);
    }

    /** 计划这一步只做判定，不碰任何文件：能在这里判死的，绝不带到写完半份之后。 */
    private static Map<String, ClassPatch> plan(Path targetJar, List<ClassPatch> patches) {
        Objects.requireNonNull(targetJar, "targetJar");
        Objects.requireNonNull(patches, "patches");
        if (patches.isEmpty()) {
            throw failure("-", "-", "plan", "没有一条补丁要落：patches=0，重建出来的 jar 与输入逐字节相同，不是一次重建");
        }
        Map<String, ClassPatch> planned = new LinkedHashMap<>();
        for (ClassPatch patch : patches) {
            requireWellFormed(patch);
            String entryName = patch.entryName();
            ClassPatch previous = planned.putIfAbsent(entryName, patch);
            if (previous != null) {
                throw failure(patch.patchId(), patch.classInternalName(), "plan",
                        "同一个类被两条补丁声明：" + previous.patchId() + " 与 " + patch.patchId() + "（一次定义只能补一次）");
            }
        }
        return planned;
    }

    private static void requireWellFormed(ClassPatch patch) {
        String name = patch.classInternalName();
        if (!INTERNAL_NAME.matcher(name).matches()) {
            throw failure(patch.patchId(), name, "plan", "类名不是内部名（应形如 net/minecraft/class_1，不带 .class 与点号）");
        }
        if (!SHA256.matcher(patch.expectedSourceSha256()).matches()) {
            throw failure(patch.patchId(), name, "plan",
                    "expectedSourceSha256 不是 64 位小写十六进制：" + patch.expectedSourceSha256());
        }
        if (!SHA256.matcher(patch.expectedPatchedSha256()).matches()) {
            throw failure(patch.patchId(), name, "plan",
                    "expectedPatchedSha256 不是 64 位小写十六进制：" + patch.expectedPatchedSha256());
        }
        if (patch.expectedSourceSha256().equals(patch.expectedPatchedSha256())) {
            throw failure(patch.patchId(), name, "plan",
                    "补丁声明的补丁前后是同一个 sha：" + patch.expectedSourceSha256() + "，这条补丁改 0 字节");
        }
        String actual = CacheKey.sha256Hex(patch.patchedBytes());
        if (!actual.equals(patch.expectedPatchedSha256())) {
            throw failure(patch.patchId(), name, "verify-after",
                    "补出来的字节 sha 与声明不符 expected=" + patch.expectedPatchedSha256() + " actual=" + actual);
        }
        String declared;
        try {
            declared = new ClassReader(patch.patchedBytes()).getClassName();
        } catch (RuntimeException unreadable) {
            throw failure(patch.patchId(), name, "verify-shape",
                    "补出来的字节读不成类文件：" + describe(unreadable), unreadable);
        }
        if (!name.equals(declared)) {
            throw failure(patch.patchId(), name, "verify-shape", "补出来的字节是另一个类：" + declared);
        }
    }

    /** 核心：计划在手之后，写临时文件 → 读回自证 → 原子改名；任何一步失败只删临时文件。 */
    private static Attestation rebuildEntries(
            String sourceLabel, Map<String, byte[]> entries, Path targetJar, Map<String, ClassPatch> planned) {
        Path temporary = createTemporary(targetJar);
        try {
            Written written = write(entries, temporary, planned);
            verifyReadBack(temporary, written);
            String targetSha = sha256OfFile(temporary);
            long targetBytes = Files.size(temporary);
            boolean atomic = commit(temporary, targetJar);
            Attestation attestation = new Attestation(sourceLabel, digest(entries), targetJar, targetSha, targetBytes,
                    atomic, written.patched(), written.copiedEntries());
            attestation.lines().forEach(System.out::println);
            return attestation;
        } catch (IOException trouble) {
            throw cleanup(temporary, failure("-", "-", "attest", "算产出 sha 时读文件失败：" + describe(trouble), trouble));
        } catch (RuntimeException trouble) {
            throw cleanup(temporary, trouble);
        }
    }

    /** 源 jar 的全部条目，保持 jar 里的顺序（重建产出的条目顺序因此与输入一致，可对比）。 */
    private static Map<String, byte[]> readEntries(Path sourceJar) {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipFile source = new ZipFile(sourceJar.toFile())) {
            Enumeration<? extends ZipEntry> names = source.entries();
            while (names.hasMoreElements()) {
                ZipEntry entry = names.nextElement();
                try (InputStream input = source.getInputStream(entry)) {
                    entries.put(entry.getName(), input.readAllBytes());
                }
            }
        } catch (IOException unreadable) {
            throw failure("-", "-", "read-source", "读不出源 jar：" + describe(unreadable) + " jar=" + sourceJar, unreadable);
        }
        return entries;
    }

    /** 目标存在时用 {@code isSameFile} 判（硬链接、大小写不敏感的文件系统上都成立），判不了就拒绝，不猜。 */
    private static boolean sameFile(Path source, Path target) {
        Path absoluteSource = source.toAbsolutePath().normalize();
        Path absoluteTarget = target.toAbsolutePath().normalize();
        if (absoluteSource.equals(absoluteTarget)) {
            return true;
        }
        if (!Files.exists(absoluteTarget)) {
            return false;
        }
        try {
            return Files.isSameFile(absoluteSource, absoluteTarget);
        } catch (IOException cannot) {
            throw failure("-", "-", "plan",
                    "target 存在，但与 source 是不是同一个文件判不了：" + describe(cannot), cannot);
        }
    }

    /** 临时文件必须与目标同目录：跨文件系统的「改名」不是改名，是复制，原子性当场丢掉。 */
    private static Path createTemporary(Path targetJar) {
        Path parent = Objects.requireNonNull(targetJar.toAbsolutePath().getParent(),
                "target 必须是文件路径（根目录不能当产出文件）：" + targetJar);
        try {
            Files.createDirectories(parent);
            return Files.createTempFile(parent, ".host-rebuild-", ".tmp");
        } catch (IOException cannot) {
            throw failure("-", "-", "create-temp", "临时文件建不出来：" + describe(cannot), cannot);
        }
    }

    private record Written(List<ClassAttestation> patched, int copiedEntries) {}

    /**
     * 写临时 jar：按输入条目的顺序走一遍，命中的类先验前置 sha 再换字节，其余原样搬过去。
     *
     * <p>顺序就是判据的一部分：第二条补丁失败时，第一条的字节已经写进临时文件——这正是上游留下半个 jar 的那个时刻，
     * 也是反例用例要证明「临时文件被删、目标路径一个字节都没变」的那个时刻。
     */
    private static Written write(Map<String, byte[]> entries, Path temporary, Map<String, ClassPatch> planned) {
        List<ClassAttestation> patched = new ArrayList<>();
        Set<String> applied = new LinkedHashSet<>();
        int copied = 0;
        try (ZipOutputStream sink = new ZipOutputStream(Files.newOutputStream(temporary))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                if (planned.containsKey(entry.getKey())) {
                    ClassPatch patch = planned.get(entry.getKey());
                    byte[] before = entry.getValue();
                    String beforeSha = CacheKey.sha256Hex(before);
                    if (!beforeSha.equals(patch.expectedSourceSha256())) {
                        throw failure(patch.patchId(), patch.classInternalName(), "verify-before",
                                "宿主类的 sha 与补丁声明的前置不符 expected=" + patch.expectedSourceSha256()
                                        + " actual=" + beforeSha + " entry=" + entry.getKey()
                                        + "（已写入 " + applied.size() + " 条）");
                    }
                    byte[] after = patch.patchedBytes();
                    putEntry(sink, entry.getKey(), after);
                    applied.add(entry.getKey());
                    patched.add(new ClassAttestation(patch.patchId(), patch.classInternalName(), beforeSha,
                            CacheKey.sha256Hex(after), before.length, after.length));
                } else {
                    putEntry(sink, entry.getKey(), entry.getValue());
                    copied++;
                }
            }
        } catch (IOException trouble) {
            throw failure("-", "-", "write", "写临时 jar 时失败：" + describe(trouble) + "（目标路径未被触碰）", trouble);
        }
        return requireEveryPatchLanded(new Written(List.copyOf(patched), copied), planned, applied);
    }

    /**
     * 计划里有、源里没有的那种补丁，必须在提交前点名。少补一个类与「这条规则本来不用补」症状相同，
     * 但修法相反：前者是宿主 jar 选错了版本，后者是补丁表多了一行。
     */
    private static Written requireEveryPatchLanded(Written written, Map<String, ClassPatch> planned, Set<String> applied) {
        if (applied.size() == planned.size()) {
            return written;
        }
        for (Map.Entry<String, ClassPatch> each : planned.entrySet()) {
            if (!applied.contains(each.getKey())) {
                ClassPatch missing = each.getValue();
                throw failure(missing.patchId(), missing.classInternalName(), "read-source",
                        "源里没有这个类的条目：" + each.getKey() + "（声明 " + planned.size() + " 条，命中 "
                                + applied.size() + " 条，缺 " + (planned.size() - applied.size()) + " 条）");
            }
        }
        throw failure("-", "-", "read-source",
                "命中数与声明数不等，但逐条找不出缺的那一条：applied=" + applied + " planned=" + planned.keySet());
    }

    private static void putEntry(ZipOutputStream sink, String name, byte[] bytes) throws IOException {
        // 条目时间固定为 0：同一份输入重跑两次，产出 jar 的 sha 才稳定（对比的是内容，不是这一次跑了多久）。
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0L);
        sink.putNextEntry(entry);
        sink.write(bytes);
        sink.closeEntry();
    }

    /** 读回来再算一遍：验的是「消费方打开这份 jar 会拿到的字节」，不是内存里那一段。 */
    private static void verifyReadBack(Path temporary, Written written) {
        try (ZipFile rebuilt = new ZipFile(temporary.toFile())) {
            for (ClassAttestation attested : written.patched()) {
                ZipEntry entry = rebuilt.getEntry(attested.className() + ".class");
                if (entry == null) {
                    throw failure(attested.patchId(), attested.className(), "read-back",
                            "重建后的 jar 里没有这个类的条目");
                }
                String sha;
                try (InputStream input = rebuilt.getInputStream(entry)) {
                    sha = CacheKey.sha256Hex(input.readAllBytes());
                }
                if (!sha.equals(attested.patchedSha256())) {
                    throw failure(attested.patchId(), attested.className(), "read-back",
                            "从重建后的 jar 读回来的字节 sha 与写进去的不符 expected=" + attested.patchedSha256()
                                    + " actual=" + sha);
                }
            }
        } catch (IOException trouble) {
            throw failure("-", "-", "read-back", "读回产出的临时 jar 时失败：" + describe(trouble), trouble);
        }
    }

    /** 提交：一次改名。原子改名不被文件系统支持时退回同目录改名，并把 {@code atomic=false} 交给台账。 */
    private static boolean commit(Path temporary, Path target) {
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (AtomicMoveNotSupportedException unsupported) {
            try {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                return false;
            } catch (IOException cannot) {
                throw failure("-", "-", "commit",
                        "文件系统不支持原子改名，退回同目录改名也失败：" + describe(cannot) + "（目标路径未被触碰）", cannot);
            }
        } catch (IOException cannot) {
            throw failure("-", "-", "commit",
                    "原子改名失败：" + describe(cannot) + "（临时文件会被清理，目标路径未被触碰）", cannot);
        }
    }

    /**
     * 失败路径的清理：临时文件必须删掉，删不掉要作为**第二条事实**说出来，不许让它顶掉原始失败。
     *
     * <p>两份错误都进同一条消息（原始失败在 {@code |} 之前、清理失败在之后，且互为 cause/suppressed），
     * 因为「补丁为什么失败」与「现场为什么没清干净」是两个人要处理的两种事。
     */
    private static RuntimeException cleanup(Path temporary, RuntimeException failure) {
        try {
            Files.deleteIfExists(temporary);
            return failure;
        } catch (IOException cannot) {
            IllegalStateException both = new IllegalStateException(failure.getMessage() + " | " + HOST_REBUILD_FAILED
                    + " step=cleanup temp=" + temporary + " detail=临时文件删不掉：" + describe(cannot), cannot);
            both.addSuppressed(failure);
            throw both;
        }
    }

    /** 输入内容的摘要（条目名 + 字节，按条目名排序）：同一批输入重算必然相同，可外部复算。 */
    private static String digest(Map<String, byte[]> entries) {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException("运行环境没有 SHA-256：重建没法给输入求摘要", absent);
        }
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(entries).entrySet()) {
            sha.update(entry.getKey().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            sha.update((byte) 0);
            sha.update(entry.getValue());
            sha.update((byte) 0);
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    private static String sha256OfFile(Path file) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException absent) {
            throw new IllegalStateException("运行环境没有 SHA-256：重建没法给产出 jar 求哈希", absent);
        }
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read = input.read(buffer);
            while (read >= 0) {
                sha.update(buffer, 0, read);
                read = input.read(buffer);
            }
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    private static IllegalStateException failure(String patchId, String className, String step, String detail) {
        return new IllegalStateException(HOST_REBUILD_FAILED + " patch=" + patchId + " class=" + className
                + " step=" + step + " detail=" + detail);
    }

    private static IllegalStateException failure(String patchId, String className, String step, String detail, Throwable cause) {
        IllegalStateException coded = failure(patchId, className, step, detail);
        coded.initCause(cause);
        return coded;
    }

    private static String describe(Throwable trouble) {
        return trouble.getClass().getSimpleName() + ": " + trouble.getMessage();
    }
}
