package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.Refusals;
import dev.unimute.ir.UmIr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 一个 mod id 只对应一个容器：同 id 多件单元在装配入口按 payload 分档，整批不许因此崩。
 *
 * <p>真实形态：整批 20 件一起装时，{@code fabric-api} 的内嵌模块与另一件制品的内嵌副本都叫
 * {@code fabric-api-base}。装配在 {@code HostLauncher#assemble} 里给同一个 id 建容器，第二件把
 * {@code ModContainer#declareMetadata} 调第二次 → 垫片抛「元数据已经声明过了」→ 整批 {@code DID_NOT_RUN}。
 * 逐件面同一批 20 件都是 {@code PARTIAL_LOAD}，所以这不是某一件的错，是装配入口没有归类。
 *
 * <p>分档判据先看「原件还是内嵌副本」，再看 payload：不同 id → 原样通过；同 id 同 payload → 去重继续并留一行；
 * 同 id 不同 payload 且两件以上都是<b>原件</b> → 带码拒绝（{@code MOD_ID_DECLARED_TWICE}，跨容器撞 id，
 * 谁生效无法决定）；同 id 不同 payload 而分歧里有<b>内嵌副本</b> → 合并成一份装载并留一行（JiJ 把公共库
 * 拆成多份打进内嵌 jar 是正常形态，各次打包的字节只因 zip 元数据不同而不同，判成重复声明会把正常模组判死）。
 * 每个方向都有用例：原件撞车的正例与反例、内嵌副本合并的 note 断言、不同 id 一条。
 */
class HostRunnerContainerPlanTest {

    private static final String SHARED_ID = "sharedlib";

    /** 同 id 同 payload：留一份、打一行 note，其余跳过。 */
    @Test
    void theSamePayloadFromTwoParentsIsDeduplicatedWithANote() {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64));
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "a".repeat(64));

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(alpha, beta));

        assertEquals(1, plan.keep().size(), "同 id 同 payload 只该留一份: " + plan.keep());
        assertEquals("alpha.jar", plan.keep().get(0).artifact().fileName(), "按制品名字典序取第一个，确定性去重");
        assertEquals(1, plan.notes().size(), "去重必须留痕，不许静默: " + plan.notes());
        String note = plan.notes().get(0);
        assertTrue(note.contains("同 id 同 payload，已去重"), "note 要点明这是去重: " + note);
        assertTrue(note.contains("kept=alpha.jar") && note.contains("dropped=beta.jar"),
                "note 要写清留了谁、丢了谁: " + note);
        assertTrue(note.contains("a".repeat(64)), "note 要带上 payload 指纹，可复核: " + note);
    }

    /** 同 id 不同 payload：容器只有一个、谁生效无法决定 → 带码拒绝，不选一份。 */
    @Test
    void differentPayloadsUnderOneIdAreRefusedWithACode() {
        UmIr.Mod alpha = unit("alpha.jar", SHARED_ID, "a".repeat(64));
        UmIr.Mod beta = unit("beta.jar", SHARED_ID, "b".repeat(64));

        HostRunner.DuplicateModIdUnits refused = assertThrows(HostRunner.DuplicateModIdUnits.class,
                () -> HostRunner.containerPlan(List.of(alpha, beta)));

        assertEquals(Refusals.MOD_ID_DECLARED_TWICE, refused.code(), "拒绝要带登记过的码，不是裸串");
        assertTrue(refused.getMessage().contains(SHARED_ID), refused.getMessage());
        assertTrue(refused.getMessage().contains("alpha.jar") && refused.getMessage().contains("beta.jar"),
                "两件来源都要点名: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("a".repeat(12)) && refused.getMessage().contains("b".repeat(12)),
                "两边的 payload 指纹都要贴出来，读者才判得出该删哪份: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("不做先到者胜"), "要说清我们没替玩家挑一份: " + refused.getMessage());
    }

    /**
     * 原件与内嵌副本同时在场：按原件装载，副本进 note。
     *
     * <p>这是上游 JarJar 的口径（外层已经装上了，就跳过内嵌的那一份），也是「谁生效」唯一有证据可判的一种：
     * 原件就是玩家这次装进来的那个模组，副本是它随包带的一份。
     */
    @Test
    void anOriginalWinsOverItsBundledCopy() {
        String inside = "!/META-INF/jars/" + SHARED_ID + ".jar";
        UmIr.Mod original = unit("alpha.jar", SHARED_ID, "a".repeat(64));
        UmIr.Mod bundled = unit("beta.jar" + inside, SHARED_ID, "b".repeat(64));

        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(original, bundled));

        assertEquals(1, plan.keep().size(), "原件 + 副本只该留一份: " + plan.keep());
        assertEquals("alpha.jar", plan.keep().get(0).artifact().fileName(), "原件胜，不许被副本顶替: " + plan.keep());
        assertEquals(1, plan.notes().size(), "换掉哪一份必须留痕: " + plan.notes());
        String note = plan.notes().get(0);
        assertTrue(note.contains("同 id 原件与内嵌副本同时在场"), "note 要点明这是原件与副本的分歧: " + note);
        assertTrue(note.contains("alpha.jar") && note.contains("beta.jar" + inside), "两份都要点名: " + note);
        assertTrue(note.contains("a".repeat(64)) && note.contains("b".repeat(64)),
                "两边的 payload 指纹都要贴出来: " + note);
    }

    /** 不同 id 不受影响：两件都留下，也没有 note。 */
    @Test
    void distinctIdsPassThroughUntouched() {
        HostRunner.ContainerPlan plan = HostRunner.containerPlan(List.of(
                unit("alpha.jar", "alpha", "a".repeat(64)),
                unit("beta.jar", "beta", "b".repeat(64))));

        assertEquals(2, plan.keep().size(), "不同 id 不该被去重: " + plan.keep());
        assertTrue(plan.notes().isEmpty(), "没有重复就没有 note: " + plan.notes());
    }

    /**
     * 走产品入口：同一个 id 的内嵌副本只建一个容器，且从不落回垫片那句「元数据已经声明过了」。
     *
     * <p>两份副本的 payload <b>逐字节相同</b>与<b>不同</b>都要验：JiJ 把同一个公共库打进两份内嵌 jar 时，
     * 两次打包出来的字节常因 zip 元数据不同而不同——那是正常形态，判成「重复声明」就等于把正常模组判死。
     * 所以两种形态都要求「只建一个容器 + 留一行通知」，而证伪方向由
     * {@link #differentPayloadsUnderOneIdAreRefusedWithACode} 钉住：两件<b>原件</b>撞同一个 id 仍然拒绝。
     */
    @Test
    void openModLoadersDeclaresTheContainerOnceAndNeverThrowsTheShimGuard(@TempDir Path directory) throws Exception {
        // 内嵌 jar 只序列化一次：两次打包的字节必须真的一样，否则「同 payload」那一支量的其实是时间戳。
        byte[] payload = nestedJarBytes(nestedLibraryBytes());
        Path alpha = jarWithNested(directory, "alpha.jar", payload);
        Path beta = jarWithNested(directory, "beta.jar", payload);
        Map<String, Path> jars = new LinkedHashMap<>();
        jars.put("alpha.jar", alpha);
        jars.put("beta.jar", beta);
        String inside = "!/META-INF/jars/" + SHARED_ID + ".jar";
        List<UmIr.Mod> same = List.of(
                unit("alpha.jar" + inside, SHARED_ID, sha(alpha, inside)),
                unit("beta.jar" + inside, SHARED_ID, sha(beta, inside)));

        Map<String, ModClassLoader> loaders = HostRunner.openModLoaders(
                same, jars, HostRunnerContainerPlanTest.class.getClassLoader());
        try {
            assertEquals(List.of(SHARED_ID), List.copyOf(loaders.keySet()),
                    "同 id 同 payload：容器只建一个（第二件若走到 declareMetadata 就会撞垫片那句守卫）");
        } finally {
            for (ModClassLoader loader : loaders.values()) {
                loader.close();
            }
        }

        Map<String, byte[]> other = nestedLibraryBytes();
        other.put("marker.txt", "different payload".getBytes(StandardCharsets.UTF_8));
        Path gamma = jarWithNested(directory, "gamma.jar", nestedJarBytes(other));
        jars.put("gamma.jar", gamma);
        List<UmIr.Mod> mixed = List.of(
                unit("alpha.jar" + inside, SHARED_ID, sha(alpha, inside)),
                unit("gamma.jar" + inside, SHARED_ID, sha(gamma, inside)));

        HostRunner.ContainerPlan merged = HostRunner.containerPlan(mixed);
        assertEquals(1, merged.keep().size(), "同 id 的内嵌副本合并成一份，不许多建容器: " + merged.keep());
        assertEquals("alpha.jar" + inside, merged.keep().get(0).artifact().fileName(),
                "两份都是副本时按制品名字典序取第一份，确定性合并: " + merged.keep());
        assertEquals(1, merged.notes().size(), "合并必须留一行通知，不许静默: " + merged.notes());
        String note = merged.notes().get(0);
        assertTrue(note.contains("同 id 多份内嵌副本，已合并"), "通知要点明这是合并: " + note);
        assertTrue(note.contains("alpha.jar" + inside) && note.contains("gamma.jar" + inside),
                "通知要点名是哪几份: " + note);
        assertTrue(note.contains(sha(alpha, inside)) && note.contains(sha(gamma, inside)),
                "通知要贴出每一份自己的 payload sha256: " + note);

        Map<String, ModClassLoader> second = HostRunner.openModLoaders(
                mixed, jars, HostRunnerContainerPlanTest.class.getClassLoader());
        try {
            assertEquals(List.of(SHARED_ID), List.copyOf(second.keySet()),
                    "payload 不同的内嵌副本也只建一个容器，不许落回「元数据已经声明过了」那条 IllegalStateException");
        } finally {
            for (ModClassLoader loader : second.values()) {
                loader.close();
            }
        }
    }

    private static UmIr.Mod unit(String artifact, String modId, String sha256) {
        return new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(artifact, sha256, 256L),
                new UmIr.Identity(modId, "1.0.0", modId),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static Map<String, byte[]> nestedLibraryBytes() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("fabric.mod.json",
                ("{\"schemaVersion\":1,\"id\":\"" + SHARED_ID + "\",\"version\":\"0.4.31\"}")
                        .getBytes(StandardCharsets.UTF_8));
        return entries;
    }

    /**
     * 内层 jar 的字节序列化**一次**，两条用例共用同一份 byte[]。
     *
     * <p>否则「同 payload」那一支量的不是 payload：zip 条目时间带 2 秒粒度，两次打包跨过刻度就让两份字节
     * 差一个时间戳——本机跑得快、CI 上跑得慢，同一个用例于是时红时绿，而红的原因与它要验的判据无关。
     */
    private static byte[] nestedJarBytes(Map<String, byte[]> entries) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    private static Path jarWithNested(Path directory, String fileName, byte[] payload)
            throws IOException {
        Path jar = directory.resolve(fileName);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"schemaVersion\":1,\"id\":\"" + fileName.replace(".jar", "") + "\",\"version\":\"1.0.0\"}")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("META-INF/jars/" + SHARED_ID + ".jar"));
            zip.write(payload);
            zip.closeEntry();
        }
        return jar;
    }

    /** 内层那一层的真实字节摘要（与转换期记进 {@code UmIr.Artifact} 的是同一个值）。 */
    private static String sha(Path jar, String inside) throws IOException {
        String entryName = "META-INF/jars/" + SHARED_ID + ".jar";
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            byte[] bytes = zip.getInputStream(zip.getEntry(entryName)).readAllBytes();
            try {
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
                return java.util.HexFormat.of().formatHex(digest.digest(bytes));
            } catch (java.security.NoSuchAlgorithmException missing) {
                throw new IllegalStateException("JVM 里没有 SHA-256: " + inside, missing);
            }
        }
    }
}
