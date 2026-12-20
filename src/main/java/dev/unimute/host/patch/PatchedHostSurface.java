package dev.unimute.host.patch;

import dev.unimute.cache.CacheKey;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 补丁面的宿主重建：启动路径上真的走的那一步——**先把补丁后的宿主类落成一份 jar，再从那份 jar 里读回来给 define 用**。
 *
 * <p><b>为什么不能「内存里补完就丢掉」。</b>define 前现算的字节有三个问题：算完没有任何地方留得下「补的是哪些类、
 * 补成什么样」；失败时只有一条栈；两次启动之间没有任何可对比的痕迹。把补丁后的类落成一份按内容寻址的产物、
 * 逐类写清补丁前后 sha，再**从产物里把字节读回来**交给 define，这三件事一起就有了：产物可外部 `sha256sum` 复核、
 * 失败有码有点名、下一次启动能看到上一份产物是什么。
 *
 * <p><b>为什么产物只装补丁面的那几个类，而不是整份客户端 jar。</b>整份客户端 jar 的重写视图（intermediary 命名、
 * 全量类）是另一条产线（{@code preflight/host/HostIndexJarBuilder}，按内容寻址）在管，这里再产一份就是两个产出方
 * 写同一件事；而且本仓的启动面按「原版 jar + 装载时重写」工作，把整份 jar 换成重写后的形态等于换掉命名空间，
 * 那是另一笔的范围。补丁面这几个类的字节本来就是我们生成的，产物也只装它们。
 *
 * <p><b>产物目录</b>：{@code -Dunimute.hostRebuildDir=<目录>} 优先，否则 {@code <java.io.tmpdir>/unimute-host-rebuild}。
 * 文件名按内容寻址（{@code host-patch-surface-<sha8>.jar}）：同一批输入重跑落到同一个名字，产物本身就是「这次补了什么」
 * 的证据；不同输入不会互相覆盖。
 *
 * <p><b>缺席的类要说出来。</b>宿主 jar 里没有某个目标类（服务端制品就是这种形态）时，这一条不进产物、也不当成功：
 * 逐类印一行 {@code state=absent-from-host}，并计入汇总行的 {@code absent=}。全部缺席时返回空——调用方据此不装补丁，
 * 而不是拿一份空产物去装。
 */
public final class PatchedHostSurface {

    /** 产物目录的系统属性（见类注释的取舍）。 */
    public static final String DIRECTORY_PROPERTY = "unimute.hostRebuildDir";

    /** 产物文件名的前缀；名字里的 sha 是输入摘要，按内容寻址。 */
    static final String FILE_PREFIX = "host-patch-surface-";

    /**
     * 一次重建的产物。
     *
     * @param artifact 落盘的产物 jar（含全部补丁后的宿主类）
     * @param artifactSha256 产物文件本身的 sha256
     * @param patchedByTarget 目标类内部名 → **从产物里读回来**的字节（define 用的就是它，不是内存里那份）
     * @param donorToTarget 补丁表的来源类 → 目标类（define 时按来源类取字节）
     * @param absentTargets 补丁表点名、宿主 jar 里却没有的类
     */
    public record Built(
            Path artifact,
            String artifactSha256,
            Map<String, byte[]> patchedByTarget,
            Map<String, String> donorToTarget,
            List<String> absentTargets) {

        public Built {
            patchedByTarget = Map.copyOf(patchedByTarget);
            donorToTarget = Map.copyOf(donorToTarget);
            absentTargets = List.copyOf(absentTargets);
        }

        /**
         * define 前装配要的「来源类字节」：**从产物里读回来的那份**。
         *
         * <p>取不到就带码抛，不返回 null：返回 null 会让追加器给出 {@code CLIENT_RENDER_TYPE_PATCH_ABSENT}，
         * 而那条说的是「donor 里没有这个成员」，与「这根线接错了」是两件事。
         */
        public byte[] forDonor(String donorClass) {
            String target = donorToTarget.get(donorClass);
            if (target == null) {
                throw new IllegalStateException(HostRebuild.HOST_REBUILD_FAILED + " patch=" + donorClass
                        + " class=- step=donor-lookup detail=补丁表里没有这个来源类，"
                        + "产物只装了表里点名的类：" + new TreeMap<>(donorToTarget).keySet());
            }
            byte[] patched = patchedByTarget.get(target);
            if (patched == null) {
                throw new IllegalStateException(HostRebuild.HOST_REBUILD_FAILED + " patch=" + donorClass
                        + " class=" + target + " step=donor-lookup detail=产物里没有这个目标类的字节");
            }
            return patched.clone();
        }

        /** 逐类自证行（与 {@link HostRebuild.Attestation#lines()} 同一套字段），外加产物与缺席汇总结尾。 */
        public List<String> lines() {
            List<String> lines = new ArrayList<>();
            for (String target : new TreeMap<>(patchedByTarget).keySet()) {
                lines.add("patched-host-surface class=" + target + " sha256="
                        + CacheKey.sha256Hex(patchedByTarget.get(target)) + " bytes=" + patchedByTarget.get(target).length);
            }
            for (String target : absentTargets) {
                lines.add("patched-host-surface class=" + target + " state=absent-from-host");
            }
            lines.add("patched-host-surface artifact=" + artifact + " sha256=" + artifactSha256
                    + " classes=" + patchedByTarget.size() + " absent=" + absentTargets.size()
                    + " table-rows=" + ForgeVanillaPatchTable.entries().size());
            return List.copyOf(lines);
        }
    }

    private PatchedHostSurface() {}

    /** 产物目录：系统属性优先，否则 tmp 下一个固定名字的目录。 */
    public static Path defaultDirectory() {
        String configured = System.getProperty(DIRECTORY_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        return Path.of(System.getProperty("java.io.tmpdir"), "unimute-host-rebuild");
    }

    /**
     * 把补丁表点名、且宿主里真的有的那些类补完并落成产物。
     *
     * @param hostClassBytes 宿主类字节的查表口（内部名 → 字节；intermediary 命名，装载时定义的就是这一份）；
     *        这份 jar 里没有某个类时返回 null——缺席要能被数出来，所以不用「空数组」冒充
     * @param donors 补丁表那一行要的来源类字节；取不到返回 null（由补丁表判成带码拒绝）
     * @param directory 产物目录
     * @return 产物；补丁表点名的类一个都不在宿主里时返回空（调用方据此不装补丁，并自己印一行说明）
     */
    public static Optional<Built> build(
            Function<String, byte[]> hostClassBytes, Function<String, byte[]> donors, Path directory) {
        Objects.requireNonNull(hostClassBytes, "hostClassBytes");
        Objects.requireNonNull(donors, "donors");
        Objects.requireNonNull(directory, "directory");
        Map<String, byte[]> present = new LinkedHashMap<>();
        List<String> absent = new ArrayList<>();
        Map<String, String> donorToTarget = new LinkedHashMap<>();
        for (ForgeVanillaPatchTable.Entry row : ForgeVanillaPatchTable.entries()) {
            donorToTarget.putIfAbsent(row.donorClass(), row.targetClass());
            byte[] source = hostClassBytes.apply(row.targetClass());
            if (source == null) {
                if (!absent.contains(row.targetClass())) {
                    absent.add(row.targetClass());
                }
            } else {
                present.putIfAbsent(row.targetClass(), source);
            }
        }
        if (present.isEmpty()) {
            return Optional.empty();
        }
        List<HostRebuild.ClassPatch> patches = new ArrayList<>();
        for (String target : new TreeMap<>(present).keySet()) {
            byte[] source = present.get(target);
            byte[] patched = ForgePatchMembers.patchedBytes(target, source, donors);
            patches.add(new HostRebuild.ClassPatch(
                    patchIdOf(target), target, CacheKey.sha256Hex(source), patched, CacheKey.sha256Hex(patched)));
        }
        Path artifact = directory.resolve(FILE_PREFIX + digest8(present, patches) + ".jar");
        HostRebuild.Attestation attestation = HostRebuild.rebuildClasses(artifact, present, patches);
        Map<String, byte[]> readBack = readBack(attestation);
        Built built = new Built(artifact, attestation.targetSha256(), readBack, donorToTarget, absent);
        built.lines().forEach(System.out::println);
        return Optional.of(built);
    }

    /** 产物里逐个类读回来：define 用的是这一份，不是内存里那份——「产物被消费」在这里变成可检查的事实。 */
    private static Map<String, byte[]> readBack(HostRebuild.Attestation attestation) {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (ZipFile artifact = new ZipFile(attestation.targetJar().toFile())) {
            for (HostRebuild.ClassAttestation patched : attestation.patched()) {
                ZipEntry entry = artifact.getEntry(patched.className() + ".class");
                if (entry == null) {
                    throw new IllegalStateException(HostRebuild.HOST_REBUILD_FAILED + " patch=" + patched.patchId()
                            + " class=" + patched.className()
                            + " step=read-back detail=产物里没有这个类的条目（重建刚说写进去了）");
                }
                try (InputStream input = artifact.getInputStream(entry)) {
                    classes.put(patched.className(), input.readAllBytes());
                }
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException(HostRebuild.HOST_REBUILD_FAILED + " patch=- class=- step=read-back"
                    + " detail=产物读不回来：" + unreadable.getClass().getSimpleName() + ": " + unreadable.getMessage()
                    + " artifact=" + attestation.targetJar(), unreadable);
        }
        return classes;
    }

    /** 一条补丁的名字：表里为这个目标类出成员的那些来源类，按表顺序用 {@code +} 连起来（读的人据此回表）。 */
    private static String patchIdOf(String target) {
        Set<String> donors = new LinkedHashSet<>();
        for (ForgeVanillaPatchTable.Entry row : ForgeVanillaPatchTable.entries()) {
            if (row.targetClass().equals(target)) {
                donors.add(row.donorClass().substring(row.donorClass().lastIndexOf('/') + 1));
            }
        }
        return String.join("+", donors);
    }

    /** 输入摘要（前 8 位）：目标类、补丁前后 sha 按目标类排序后拼起来——同一批输入落到同一个文件名。 */
    private static String digest8(Map<String, byte[]> present, List<HostRebuild.ClassPatch> patches) {
        StringBuilder material = new StringBuilder();
        for (String target : new TreeMap<>(present).keySet()) {
            material.append(target).append('\0');
        }
        for (HostRebuild.ClassPatch patch : patches) {
            material.append(patch.patchId()).append('\0')
                    .append(patch.classInternalName()).append('\0')
                    .append(patch.expectedSourceSha256()).append('\0')
                    .append(patch.expectedPatchedSha256()).append('\n');
        }
        return CacheKey.sha256Hex(material.toString().getBytes(StandardCharsets.UTF_8)).substring(0, 8);
    }

    /** 一次性把产物读成字节流（自检入口与用例用）：不写盘、不判内容。 */
    public static byte[] readArtifactEntry(Path artifact, String internalName) {
        try (ZipFile zip = new ZipFile(artifact.toFile())) {
            ZipEntry entry = zip.getEntry(internalName + ".class");
            if (entry == null) {
                throw new IllegalStateException("产物里没有 " + internalName + "：" + names(zip));
            }
            try (InputStream input = zip.getInputStream(entry)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                input.transferTo(out);
                return out.toByteArray();
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("读不出产物 " + artifact + "：" + unreadable, unreadable);
        }
    }

    private static List<String> names(ZipFile zip) {
        List<String> names = new ArrayList<>();
        zip.stream().map(ZipEntry::getName).sorted().forEach(names::add);
        return names;
    }

    /** 产物在不在（自检与用例用；不建目录、不写盘）。 */
    public static boolean exists(Path artifact) {
        return Files.isRegularFile(artifact);
    }
}
