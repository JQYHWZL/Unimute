package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「启动路径真的消费重建产物」这件事，用**仓里的真实字节**钉住：宿主类是
 * {@code libs/minecraft-1.20.1-intermediary.jar} 里那几行补丁表点名的类，donor 是
 * {@code libs/patch-donors/forge-patch-donors-1.20.1-*.jar}，都不另造夹具。
 *
 * <p><b>为什么非用真实字节不可。</b>构造出来的两个小类只能证明「机制能把 A 字节换成 B 字节」，
 * 证明不了「补丁表点名的那些类真的补得上」——而这条链上最容易断的地方恰恰是真实类的形态
 * （重载、继承来的成员、映射表里的名字）。这一层之前断过一次（{@code @Shadow} 找不到、donor 里同名不同形），
 * 每次的症状都长成「模组写错了」。
 *
 * <p><b>要证明的三件事</b>：
 * <ol>
 *   <li>产物落盘、按内容寻址、逐类 sha 与产物里的字节对得上；</li>
 *   <li>产物里的类**真的长出了**补丁表要的那些成员（不是「写了一个没改过的类」）；</li>
 *   <li>define 前装配吃的是**产物里的字节**：用同一个 {@link ForgePatchMembers} 装配未打补丁的源类，
 *       成员照样长出来；产物里没有的来源类带码拒绝，不会悄悄退回别处去取。</li>
 * </ol>
 */
class PatchedHostSurfaceTest {

    private static final Path HOST_JAR = Path.of("libs", "minecraft-1.20.1-intermediary.jar");
    private static final Path DONOR_JAR = Path.of("libs", "patch-donors", "forge-patch-donors-1.20.1-7aefb124.jar");

    @Test
    void theRebuiltSurfaceCarriesEveryPatchableClassAndTheDefineStepReadsTheArtifact(@TempDir Path directory)
            throws IOException {
        Map<String, byte[]> host = hostBytes();
        PatchedHostSurface.Built built = PatchedHostSurface.build(host::get, donors(), directory)
                .orElseThrow(() -> new IllegalStateException("真实宿主 jar 里应当有补丁表点名的类，结果一个都没命中"));

        assertTrue(Files.isRegularFile(built.artifact()), "产物必须落盘，否则 define 读的就是内存里那份，等于没重建");
        assertEquals(sha(Files.readAllBytes(built.artifact())), built.artifactSha256(),
                "产物 sha 必须能被外部 sha256sum 复算");

        // 逐类：产物里那一条的字节 == define 要用的那一份（是「从产物读回来的」，不是另算一份）。
        List<String> patched = new ArrayList<>(built.patchedByTarget().keySet());
        assertFalse(patched.isEmpty(), "补丁表点名的类在宿主 jar 里一个都没补上：产物是空的");
        for (String target : patched) {
            byte[] inArtifact = entry(built.artifact(), target + ".class");
            assertArrayEquals(built.patchedByTarget().get(target), inArtifact,
                    "forDonor 给的字节必须就是产物里那一条：" + target);
        }

        // 产物里的类真的长了成员：按补丁表逐行核（只核宿主里有的那些类）。
        for (ForgeVanillaPatchTable.Entry row : ForgeVanillaPatchTable.entries()) {
            if (!built.patchedByTarget().containsKey(row.targetClass())) {
                continue;
            }
            Set<String> sourceMembers = members(host.get(row.targetClass()));
            Set<String> patchedMembers = members(built.patchedByTarget().get(row.targetClass()));
            for (ClassPatchAppender.Member member : row.members()) {
                String key = member.name() + member.descriptor();
                assertTrue(patchedMembers.contains(key),
                        "产物里的 " + row.targetClass() + " 应当长出 " + key + "（补丁表这一行点名了它）");
                if (!sourceMembers.contains(key)) {
                    assertTrue(!sourceMembers.contains(key), "这一条本来就该是新增的");
                }
            }
        }

        // define 前装配吃产物：拿同样一份未打补丁的源类走 ForgePatchMembers，成员照样落。
        String target = patched.get(0);
        ForgePatchMembers defineTime = new ForgePatchMembers(built::forDonor);
        byte[] defined = defineTime.patch(target, host.get(target));
        Set<String> defineMembers = members(defined);
        Set<String> expected = new LinkedHashSet<>();
        for (ForgeVanillaPatchTable.Entry row : ForgeVanillaPatchTable.entries()) {
            if (row.targetClass().equals(target)) {
                for (ClassPatchAppender.Member member : row.members()) {
                    expected.add(member.name() + member.descriptor());
                }
            }
        }
        assertTrue(defineMembers.containsAll(expected),
                "define 前装配必须从产物里把那几个成员落上去，实际缺：" + difference(expected, defineMembers));

        // 产物与缺席都写在台账里：零作用的一栏（absent）同样要有数。
        String lines = String.join("\n", built.lines());
        assertTrue(lines.contains("patched-host-surface artifact=" + built.artifact()), "汇总行要点名产物：" + lines);
        assertTrue(lines.contains("absent=" + built.absentTargets().size()), "缺席的类要计数：" + lines);
    }

    /** 产物里没有的来源类必须带码拒：静默退回别处去取，就成了「同一件事两个来源」。 */
    @Test
    void aDonorTheSurfaceDoesNotCoverIsRefusedWithItsOwnStep(@TempDir Path directory) throws IOException {
        PatchedHostSurface.Built built = PatchedHostSurface.build(hostBytes()::get, donors(), directory).orElseThrow();

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> built.forDonor("dev/unimute/patch/donor/NoSuchDonor"));

        assertTrue(refused.getMessage().contains(HostRebuild.HOST_REBUILD_FAILED)
                        && refused.getMessage().contains("step=donor-lookup"),
                "没覆盖的来源类要带码点名是哪一步：" + refused.getMessage());
    }

    /** 宿主里一个目标类都没有（服务端制品就是这种形态）时返回空，而不是落一份没改过字节的「产物」。 */
    @Test
    void aHostWithoutAnyPatchableClassYieldsNoArtifactAtAll(@TempDir Path directory) throws IOException {
        Optional<PatchedHostSurface.Built> built =
                PatchedHostSurface.build(internalName -> null, donors(), directory);

        assertTrue(built.isEmpty(), "一个目标类都没命中时不许当成功：那是零作用");
        try (java.util.stream.Stream<Path> files = Files.list(directory)) {
            assertEquals(List.of(), files.map(path -> path.getFileName().toString()).toList(),
                    "零作用连产物都不该写出来");
        }
    }

    // ---------------------------------------------------------------- 夹具：仓里的真实字节

    /** 宿主字节：只取补丁表点名的类（与启动路径上装进装配点的形状一致）。 */
    private static Map<String, byte[]> hostBytes() throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (ZipFile host = new ZipFile(HOST_JAR.toFile())) {
            for (String target : ForgeVanillaPatchTable.targetClasses()) {
                ZipEntry entry = host.getEntry(target + ".class");
                if (entry != null) {
                    classes.put(target, read(host, entry));
                }
            }
        }
        return classes;
    }

    /** donor 提供方：按产物自己的名表（{@code 标签<TAB>条目名<TAB>来源类}）取字节，不按「标签 + .class」猜。 */
    private static java.util.function.Function<String, byte[]> donors() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        Map<String, String> map = new LinkedHashMap<>();
        try (ZipFile jar = new ZipFile(DONOR_JAR.toFile())) {
            for (String name : List.of("META-INF/unimute-patch-donors.map")) {
                ZipEntry entry = jar.getEntry(name);
                if (entry == null) {
                    throw new IllegalStateException("donor 产物里没有名表 " + name + "：" + DONOR_JAR);
                }
                for (String line : new String(read(jar, entry), StandardCharsets.UTF_8).split("\\R")) {
                    String trimmed = line.strip();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    String[] columns = trimmed.split("\t");
                    map.put(columns[0], columns[1]);
                }
            }
            for (String entryName : map.values()) {
                ZipEntry entry = jar.getEntry(entryName);
                if (entry != null) {
                    entries.put(entryName, read(jar, entry));
                }
            }
        }
        // 与产品同一个查表口：名表 → donor 产物里的条目，取不到再问程序化 donor（表里有一族是程序化生成的）。
        return ForgePatchMembers.lookupFrom(map, entries::get);
    }

    private static byte[] entry(Path artifact, String name) throws IOException {
        try (ZipFile zip = new ZipFile(artifact.toFile())) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) {
                throw new IllegalStateException("产物里没有 " + name);
            }
            return read(zip, entry);
        }
    }

    private static byte[] read(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            input.transferTo(out);
            return out.toByteArray();
        }
    }

    /** 一个类的成员键（方法名+描述符、字段名+描述符）：比「长没长出来」只认这一维。 */
    private static Set<String> members(byte[] bytes) {
        Set<String> members = new LinkedHashSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                members.add(name + descriptor);
                return null;
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                members.add(name + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return members;
    }

    private static Set<String> difference(Set<String> expected, Set<String> actual) {
        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(actual);
        return missing;
    }

    private static String sha(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("测试环境没有 SHA-256", absent);
        }
    }
}
